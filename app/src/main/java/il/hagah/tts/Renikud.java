package il.hagah.tts;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Java port of renikud-onnx (CC BY 4.0): unvocalized Hebrew to IPA. */
final class Renikud {
    private final OrtEnvironment env;
    private final OrtSession session;
    private final JSONObject vocab, consonants, vowels, constraints, geresh;
    private final long cls, sep;

    Renikud(OrtEnvironment env, OrtSession session) throws OrtException, JSONException {
        this.env = env;
        this.session = session;
        Map<String, String> meta = session.getMetadata().getCustomMetadata();
        vocab = new JSONObject(meta.get("vocab"));
        consonants = new JSONObject(meta.get("consonant_vocab"));
        vowels = new JSONObject(meta.get("vowel_vocab"));
        constraints = new JSONObject(meta.get("letter_consonant_constraints"));
        String g = meta.get("geresh_map");
        geresh = new JSONObject(g == null ? "{}" : g);
        cls = Long.parseLong(meta.get("cls_token_id").trim());
        sep = Long.parseLong(meta.get("sep_token_id").trim());
    }

    private static boolean letter(char c) { return c >= 'א' && c <= 'ת'; }

    private static int argmax(float[] a) {
        int best = 0;
        for (int i = 1; i < a.length; i++) if (a[i] > a[best]) best = i;
        return best;
    }

    String phonemize(String text) throws OrtException, JSONException {
        text = text.replaceAll("[׳'`´]", "'").replaceAll("[״“”]", "\"");
        String s = Normalizer.normalize(text, Normalizer.Form.NFD);
        int n = s.length();
        long[] ids = new long[n + 2], mask = new long[n + 2];
        Arrays.fill(mask, 1);
        ids[0] = cls;
        ids[n + 1] = sep;
        int unk = vocab.optInt("[UNK]", 0);
        for (int i = 0; i < n; i++) ids[i + 1] = vocab.optInt(String.valueOf(s.charAt(i)), unk);

        try (OnnxTensor in = OnnxTensor.createTensor(env, new long[][]{ids});
             OnnxTensor am = OnnxTensor.createTensor(env, new long[][]{mask})) {
            Map<String, OnnxTensor> inputs = new HashMap<>();
            inputs.put("input_ids", in);
            inputs.put("attention_mask", am);
            try (OrtSession.Result r = session.run(inputs)) {
                float[][] cons = ((float[][][]) r.get("consonant_logits").get().getValue())[0];
                float[][] vow = ((float[][][]) r.get("vowel_logits").get().getValue())[0];
                float[][] stress = ((float[][][]) r.get("stress_logits").get().getValue())[0];

                Set<Integer> stressed = new HashSet<>();
                Matcher words = Pattern.compile("\\S+").matcher(s);
                while (words.find()) {
                    int best = words.start() + 1;
                    for (int t = best; t <= words.end(); t++) if (stress[t][1] > stress[best][1]) best = t;
                    stressed.add(best);
                }

                StringBuilder out = new StringBuilder();
                for (int i = 0; i < n; i++) {
                    char ch = s.charAt(i);
                    int t = i + 1;
                    if (!letter(ch)) {
                        if (ch != '\'' && ch != '"') out.append(ch);
                        continue;
                    }
                    String key = String.valueOf(ch);
                    int cid = argmax(cons[t]);
                    JSONArray allowed = constraints.optJSONArray(key);
                    if (allowed != null) {
                        boolean ok = false;
                        int best = allowed.getInt(0);
                        for (int k = 0; k < allowed.length(); k++) {
                            int a = allowed.getInt(k);
                            if (a == cid) ok = true;
                            if (cons[t][a] > cons[t][best]) best = a;
                        }
                        if (!ok) cid = best;
                    }
                    String c = consonants.optString(String.valueOf(cid), "∅");
                    if (geresh.has(key) && i + 1 < n && s.charAt(i + 1) == '\'') c = geresh.getString(key);
                    String v = vowels.optString(String.valueOf(argmax(vow[t])), "∅");
                    String mark = stressed.contains(t) ? "ˈ" : "";
                    boolean wordFinal = i + 1 >= n || !Character.isLetter(s.charAt(i + 1));
                    if (ch == 'ח' && wordFinal && v.equals("a")) {
                        out.append(mark).append("aχ");
                    } else {
                        if (!c.equals("∅")) out.append(c);
                        out.append(mark);
                        if (!v.equals("∅")) out.append(v);
                    }
                }
                return out.toString();
            }
        }
    }
}
