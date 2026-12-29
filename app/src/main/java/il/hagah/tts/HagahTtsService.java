package il.hagah.tts;

import android.media.AudioFormat;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.util.Log;

public class HagahTtsService extends TextToSpeechService {
    private volatile boolean stopped;
    private volatile String[] current = {"heb", "ISR", ""};

    @Override
    public void onCreate() {
        super.onCreate();
        new Thread(() -> {
            try {
                Engine.get(this);
            } catch (Throwable t) {
                Log.e("Hagah", "voice preload failed", t);
            }
        }).start();
    }

    private static boolean isHebrew(String lang) { return "heb".equals(lang) || "he".equals(lang) || "iw".equals(lang); }

    @Override
    protected int onIsLanguageAvailable(String lang, String country, String variant) {
        if (isHebrew(lang)) return "ISR".equals(country) ? TextToSpeech.LANG_COUNTRY_AVAILABLE : TextToSpeech.LANG_AVAILABLE;
        if ("eng".equals(lang)) return "USA".equals(country) ? TextToSpeech.LANG_COUNTRY_AVAILABLE : TextToSpeech.LANG_AVAILABLE;
        return TextToSpeech.LANG_NOT_SUPPORTED;
    }

    @Override
    protected int onLoadLanguage(String lang, String country, String variant) {
        int r = onIsLanguageAvailable(lang, country, variant);
        if (r != TextToSpeech.LANG_NOT_SUPPORTED) current = new String[]{lang, country, variant};
        return r;
    }

    @Override
    protected String[] onGetLanguage() { return current; }

    /** Android calls this when a newer request flushes the current one. */
    @Override
    protected void onStop() { stopped = true; }

    @Override
    protected synchronized void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        stopped = false;
        CharSequence cs = request.getCharSequenceText();
        String text = cs == null ? "" : cs.toString();
        if (callback.start(Engine.SAMPLE_RATE, AudioFormat.ENCODING_PCM_16BIT, 1) != TextToSpeech.SUCCESS) return;
        try {
            Engine.get(this).speak(this, text, request.getSpeechRate() / 100f, isHebrew(request.getLanguage()),
                    () -> stopped, pcm -> {
                        int max = callback.getMaxBufferSize();
                        for (int off = 0; off < pcm.length && !stopped; off += max) {
                            if (callback.audioAvailable(pcm, off, Math.min(max, pcm.length - off)) != TextToSpeech.SUCCESS) return false;
                        }
                        return !stopped;
                    });
            callback.done();
        } catch (Throwable t) {
            Log.e("Hagah", "synthesis failed", t);
            callback.error();
        }
    }
}
