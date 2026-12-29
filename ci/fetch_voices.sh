#!/usr/bin/env bash
# Downloads the engine and voices at build time so that the APK needs no network.
set -euo pipefail
SHERPA=1.13.6
V=app/src/main/assets/voices
mkdir -p "$V/he" "$V/en" app/libs build-tmp
get() { curl -fsSL --retry 5 -o "$2" "$1"; }
HF=https://huggingface.co

# Stop the build if the Hebrew voice stops being openly licensed.
get $HF/thewh1teagle/piper-he-noa/raw/main/README.md build-tmp/noa.md
grep -i '^license:' build-tmp/noa.md
if grep -iE '^license:.*nc' build-tmp/noa.md; then echo "Hebrew voice license is non-commercial"; exit 1; fi

get $HF/thewh1teagle/piper-he-noa/resolve/main/he_IL-noa-medium.onnx "$V/he/voice.onnx"
get $HF/thewh1teagle/piper-he-noa/resolve/main/he_IL-noa-medium.onnx.json "$V/he/voice.onnx.json"
get $HF/renikud/renikud/resolve/main/model.onnx "$V/he/renikud.onnx"

get https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-ljspeech-medium.tar.bz2 build-tmp/en.tar.bz2
tar xjf build-tmp/en.tar.bz2 -C build-tmp
E=build-tmp/vits-piper-en_US-ljspeech-medium
cp $E/en_US-ljspeech-medium.onnx "$V/en/voice.onnx"
cp $E/tokens.txt "$V/en/tokens.txt"
cp -r $E/espeak-ng-data "$V/en/"
cp $E/MODEL_CARD build-tmp/en-MODEL_CARD && cat $E/MODEL_CARD

gh release download "v$SHERPA" -R k2-fsa/sherpa-onnx -p "sherpa-onnx-static-link-onnxruntime-$SHERPA.aar" -O app/libs/sherpa-onnx.aar \
  || get $HF/csukuangfj/sherpa-onnx-libs/resolve/main/android/aar/$SHERPA/sherpa-onnx-static-link-onnxruntime-$SHERPA.aar app/libs/sherpa-onnx.aar

(cd "$V" && find he en -type f | sort > files.txt)
du -sh "$V"

# show what the engine library needs (helps explain native library clashes)
unzip -l app/libs/sherpa-onnx.aar | grep '\.so' | grep -E 'arm64|x86/'
unzip -o -q app/libs/sherpa-onnx.aar jni/arm64-v8a/libsherpa-onnx-jni.so -d build-tmp/aar
readelf -d build-tmp/aar/jni/arm64-v8a/libsherpa-onnx-jni.so | grep NEEDED
