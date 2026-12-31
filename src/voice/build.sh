set -euo pipefail
export PATH="$HOME/.cargo/bin:$PATH"
rev=c2e03f26442ab2e4b9e14c3919a85eede2f86d84
src=".gradle/tinyasr-$rev"
bin="${ANDROID_HOME:?}/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin"
if [[ ! -f "$src/ready" ]]; then
    git init -q "$src"
    git -C "$src" remote remove origin 2>/dev/null || true
    git -C "$src" remote add origin https://github.com/dkaraush/tinyasr.git
    git -C "$src" sparse-checkout set --no-cone /src/ /include/ /Cargo.toml /LICENSE /models/en-ru-uk.tzf.gz /models/silero_vad.onnx.gz
    git -C "$src" fetch --depth=1 --filter=blob:none origin "$rev"
    git -C "$src" checkout -q --detach "$rev"
    touch "$src/ready"
fi
out=build/voice
mkdir -p "$out/assets"
for model in en-ru-uk.tzf silero_vad.onnx; do
    gzip -dc "$src/models/$model.gz" > "$out/assets/$model"
done
cp "$src/LICENSE" "$out/assets/LICENSE-TinyASR"
cp src/voice/LICENSE-Silero "$out/assets/"
build() {
    local target=$1 abi=$2 clang=${3:-$1}
    cargo build --manifest-path "$src/Cargo.toml" --release --features c-api --target "$target"
    mkdir -p "$out/lib/$abi"
    "$bin/${clang}29-clang" -O2 -shared -fPIC -I"$src/include" src/voice/voice.c \
        "$src/target/$target/release/libtinyasr.a" -landroid -llog -lm -ldl \
        -Wl,--exclude-libs,ALL,-z,defs,-z,max-page-size=16384 -o "$out/lib/$abi/libvoice.so"
}
build aarch64-linux-android arm64-v8a
build x86_64-linux-android x86_64
build thumbv7neon-linux-androideabi armeabi-v7a armv7a-linux-androideabi
build i686-linux-android x86
