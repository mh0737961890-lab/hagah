"""Speaks test sentences with the same models, so they can be heard before installing."""
import json, unicodedata, wave
import numpy as np, onnxruntime as ort, sherpa_onnx
from renikud_onnx import G2P

V = "app/src/main/assets/voices/"

def save(name, samples, rate):
    with wave.open(name, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate)
        w.writeframes((np.clip(samples, -1, 1) * 32767).astype("<i2").tobytes())

cfg = json.load(open(V + "he/voice.onnx.json", encoding="utf-8"))
ids_of, inf = cfg["phoneme_id_map"], cfg["inference"]
g2p = G2P(V + "he/renikud.onnx")
voice = ort.InferenceSession(V + "he/voice.onnx")
for i, text in enumerate([
        "בעוד מאתיים מטר פנה ימינה",
        "בעוד קילומטר וחצי צא ביציאה שלוש",
        "פנה שמאלה לרחוב רבי עקיבא ואז המשך ישר"]):
    ids = ids_of["^"] + ids_of["_"]
    for ch in unicodedata.normalize("NFD", g2p.phonemize(text)):
        if ch in ids_of:
            ids += ids_of[ch] + ids_of["_"]
    ids += ids_of["$"]
    feed = {"input": np.array([ids], np.int64), "input_lengths": np.array([len(ids)], np.int64),
            "scales": np.array([inf["noise_scale"], inf["length_scale"], inf["noise_w"]], np.float32)}
    if cfg.get("num_speakers", 1) > 1:
        feed["sid"] = np.array([0], np.int64)
    save(f"hebrew-{i + 1}.wav", voice.run(None, feed)[0].squeeze(), cfg["audio"]["sample_rate"])

tts = sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
    vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=V + "en/voice.onnx", tokens=V + "en/tokens.txt",
                                               data_dir=V + "en/espeak-ng-data"))))
a = tts.generate("In two hundred meters, turn right onto Main Street.")
save("english-1.wav", np.array(a.samples), a.sample_rate)
