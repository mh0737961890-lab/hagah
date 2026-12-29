package il.hagah.tts;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import android.content.Context;

import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;

import java.io.*;
import java.util.List;

/** Loads the bundled voices once and turns text into PCM. */
public final class Engine {
    public static final int SAMPLE_RATE = 22050;

    public interface Sink {
        /** Return false to stop. */
        boolean write(byte[] pcm);
    }

    public interface Cancel {
        boolean cancelled();
    }

    private static Engine instance;
    private Renikud renikud;
    private PiperVoice hebrew;
    private OfflineTts english;

    public static synchronized Engine get(Context c) throws Exception {
        if (instance == null) {
            Engine e = new Engine();
            e.load(c.getApplicationContext());
            instance = e;
        }
        return instance;
    }

    private void load(Context c) throws Exception {
        File dir = install(c);
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(2);
        renikud = new Renikud(env, env.createSession(new File(dir, "he/renikud.onnx").getPath(), o));
        hebrew = new PiperVoice(env, env.createSession(new File(dir, "he/voice.onnx").getPath(), o),
                read(new File(dir, "he/voice.onnx.json")));

        OfflineTtsVitsModelConfig vits = new OfflineTtsVitsModelConfig();
        vits.setModel(new File(dir, "en/voice.onnx").getPath());
        vits.setTokens(new File(dir, "en/tokens.txt").getPath());
        vits.setDataDir(new File(dir, "en/espeak-ng-data").getPath());
        OfflineTtsModelConfig model = new OfflineTtsModelConfig();
        model.setVits(vits);
        model.setNumThreads(2);
        OfflineTtsConfig config = new OfflineTtsConfig();
        config.setModel(model);
        english = new OfflineTts(null, config);
    }

    /** Copies the voices out of the APK on first run; no network involved. */
    private static File install(Context c) throws IOException {
        int version;
        try {
            version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            throw new IOException(e);
        }
        File dir = new File(c.getFilesDir(), "voices-" + version);
        File done = new File(dir, ".complete");
        if (done.exists()) return dir;
        File[] old = c.getFilesDir().listFiles();
        if (old != null) for (File f : old) if (f.getName().startsWith("voices-")) delete(f);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("voices/files.txt"), "UTF-8"))) {
            String line;
            byte[] buf = new byte[1 << 16];
            while ((line = r.readLine()) != null) {
                if (line.isEmpty()) continue;
                File out = new File(dir, line);
                out.getParentFile().mkdirs();
                try (InputStream in = c.getAssets().open("voices/" + line);
                     OutputStream os = new FileOutputStream(out)) {
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
            }
        }
        if (!done.createNewFile()) throw new IOException("cannot mark voices as installed");
        return dir;
    }

    private static void delete(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) delete(k);
        f.delete();
    }

    private static String read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        }
    }

    public synchronized void speak(Context c, String text, float rate, boolean defaultHebrew,
                                   Cancel cancel, Sink sink) throws Exception {
        int pref = Prefs.language(c);
        if (pref != 0) defaultHebrew = pref == 1;
        for (TextSplitter.Run run : TextSplitter.runs(text, defaultHebrew)) {
            float speed = Math.max(0.3f, Math.min(4f, rate * Prefs.speed(c, run.hebrew)));
            String body = run.hebrew ? HebrewNumbers.normalize(run.text) : run.text;
            List<String> parts = TextSplitter.sentences(body, 160);
            for (String part : parts) {
                if (cancel.cancelled()) return;
                float[] samples;
                if (run.hebrew) {
                    samples = hebrew.synthesize(renikud.phonemize(part), speed);
                } else {
                    GeneratedAudio a = english.generate(part, 0, speed);
                    samples = a.getSamples();
                }
                if (cancel.cancelled() || !sink.write(pcm(samples))) return;
            }
        }
    }

    private static byte[] pcm(float[] s) {
        byte[] b = new byte[s.length * 2];
        for (int i = 0; i < s.length; i++) {
            int v = Math.round(Math.max(-1f, Math.min(1f, s[i])) * 32767);
            b[2 * i] = (byte) v;
            b[2 * i + 1] = (byte) (v >> 8);
        }
        return b;
    }
}
