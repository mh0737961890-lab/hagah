package il.hagah.tts;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads long text in the background with notification and lock-screen controls. */
public class ReadingService extends Service {
    static final String PLAY = "il.hagah.PLAY", PAUSE = "il.hagah.PAUSE", STOP = "il.hagah.STOP";
    private static final String CHANNEL = "reading";
    /** Held in memory only: long documents do not fit in an Intent, and nothing is saved. */
    static volatile String pendingText;
    static volatile String status = "מוכן";

    private final Handler main = new Handler(Looper.getMainLooper());
    private List<String> parts = new ArrayList<>();
    private int index, generation;
    private boolean playing, ready;
    private TextToSpeech tts;
    private MediaSession session;
    private AudioManager audio;
    private AudioFocusRequest focusRequest;
    private PowerManager.WakeLock wake;
    private final AudioManager.OnAudioFocusChangeListener focus = change -> {
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause();
    };

    static void send(Context c, String action) {
        Intent i = new Intent(c, ReadingService.class).setAction(action);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    private static int flags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hagah:read");
        if (Build.VERSION.SDK_INT >= 26) {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
                    new NotificationChannel(CHANNEL, "הקראה", NotificationManager.IMPORTANCE_LOW));
        }
        session = new MediaSession(this, "hagah");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { resume(); }
            @Override public void onPause() { pause(); }
            @Override public void onStop() { finish(); }
        });
        session.setActive(true);
        tts = new TextToSpeech(this, result -> main.post(() -> {
            if (result != TextToSpeech.SUCCESS) {
                fail("ההקראה אינה זמינה");
                return;
            }
            tts.setLanguage(new Locale("he", "IL"));
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { main.post(() -> advance(id)); }
                @Override public void onError(String id) { main.post(() -> fail("שגיאה בהקראה")); }
            });
            ready = true;
            if (playing) speakCurrent();
        }), getPackageName());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        foreground();
        String a = intent == null ? null : intent.getAction();
        if (PLAY.equals(a)) {
            String t = pendingText;
            pendingText = null;
            if (t != null) {
                parts = TextSplitter.sentences(t, 300);
                index = 0;
                if (ready) tts.stop();
            }
            resume();
        } else if (PAUSE.equals(a)) pause();
        else finish();
        return START_NOT_STICKY;
    }

    private void resume() {
        if (index >= parts.size()) {
            finish();
            return;
        }
        int granted;
        if (Build.VERSION.SDK_INT >= 26) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setOnAudioFocusChangeListener(focus).build();
            granted = audio.requestAudioFocus(focusRequest);
        } else {
            granted = audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
        }
        if (granted != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            status = "השמע תפוס כרגע";
            return;
        }
        playing = true;
        status = "מקריא";
        if (!wake.isHeld()) wake.acquire(60 * 60 * 1000L);
        foreground();
        if (ready) speakCurrent();
    }

    private void speakCurrent() {
        String id = (++generation) + "";
        tts.speak(parts.get(index), TextToSpeech.QUEUE_FLUSH, null, id);
    }

    private void advance(String id) {
        if (!playing || !id.equals(generation + "")) return;
        index++;
        if (index >= parts.size()) finish();
        else speakCurrent();
    }

    private void pause() {
        if (!playing) return;
        playing = false;
        generation++;
        if (ready) tts.stop();
        release();
        status = "מושהה";
        foreground();
    }

    private void release() {
        if (Build.VERSION.SDK_INT >= 26) {
            if (focusRequest != null) audio.abandonAudioFocusRequest(focusRequest);
        } else audio.abandonAudioFocus(focus);
        if (wake.isHeld()) wake.release();
    }

    private void fail(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        finish();
    }

    private void finish() {
        playing = false;
        generation++;
        if (ready) tts.stop();
        release();
        status = "מוכן";
        stopForeground(true);
        stopSelf();
    }

    private Notification.Action action(int icon, String title, String action) {
        PendingIntent p = PendingIntent.getService(this, action.hashCode(),
                new Intent(this, ReadingService.class).setAction(action), flags());
        return new Notification.Action.Builder(icon, title, p).build();
    }

    @SuppressWarnings("deprecation")
    private void foreground() {
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_STOP)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, 0, 1f).build());
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), flags());
        b.setSmallIcon(R.drawable.ic_stat).setContentTitle("הַגָּה").setContentText(playing ? "מקריא" : "מושהה")
                .setContentIntent(open).setOngoing(playing).setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(playing ? action(android.R.drawable.ic_media_pause, "השהה", PAUSE)
                        : action(android.R.drawable.ic_media_play, "המשך", PLAY))
                .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "עצור", STOP))
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1));
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(1, b.build());
    }

    @Override
    public void onDestroy() {
        release();
        session.release();
        tts.shutdown();
        super.onDestroy();
    }
}
