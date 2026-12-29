package il.hagah.tts;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.FloatBuffer;
import java.text.Normalizer;
import java.util.*;

/** Runs a Piper voice whose phoneme_type is "text" (IPA characters). */
final class PiperVoice {
    private final OrtEnvironment env;
    private final OrtSession session;
    private final JSONObject idMap;
    private final float noise, length, noiseW;
    private final boolean multiSpeaker;
    final int sampleRate;

    PiperVoice(OrtEnvironment env, OrtSession session, String configJson) throws JSONException {
        this.env = env;
        this.session = session;
        JSONObject c = new JSONObject(configJson);
        idMap = c.getJSONObject("phoneme_id_map");
        JSONObject inf = c.getJSONObject("inference");
        noise = (float) inf.optDouble("noise_scale", 0.667);
        length = (float) inf.optDouble("length_scale", 1.0);
        noiseW = (float) inf.optDouble("noise_w", 0.8);
        sampleRate = c.getJSONObject("audio").getInt("sample_rate");
        multiSpeaker = c.optInt("num_speakers", 1) > 1;
    }

    private void add(List<Long> ids, String key) throws JSONException {
        JSONArray a = idMap.optJSONArray(key);
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) ids.add(a.getLong(i));
    }

    float[] synthesize(String ipa, float speed) throws OrtException, JSONException {
        String s = Normalizer.normalize(ipa, Normalizer.Form.NFD);
        List<Long> ids = new ArrayList<>();
        add(ids, "^");
        add(ids, "_");
        for (int i = 0; i < s.length(); i++) {
            String key = String.valueOf(s.charAt(i));
            if (!idMap.has(key)) continue;
            add(ids, key);
            add(ids, "_");
        }
        add(ids, "$");
        long[] a = new long[ids.size()];
        for (int i = 0; i < a.length; i++) a[i] = ids.get(i);

        Map<String, OnnxTensor> in = new HashMap<>();
        try {
            in.put("input", OnnxTensor.createTensor(env, new long[][]{a}));
            in.put("input_lengths", OnnxTensor.createTensor(env, new long[]{a.length}));
            in.put("scales", OnnxTensor.createTensor(env,
                    FloatBuffer.wrap(new float[]{noise, length / speed, noiseW}), new long[]{3}));
            if (multiSpeaker) in.put("sid", OnnxTensor.createTensor(env, new long[]{0}));
            try (OrtSession.Result r = session.run(in)) {
                FloatBuffer fb = ((OnnxTensor) r.get(0)).getFloatBuffer();
                float[] out = new float[fb.remaining()];
                fb.get(out);
                return out;
            }
        } finally {
            for (OnnxTensor t : in.values()) t.close();
        }
    }
}
