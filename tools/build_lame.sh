#!/usr/bin/env bash
# Build libzyrolame.so (LAME 3.100, LGPL v2) for arm64-v8a and
# armeabi-v7a with the Android NDK, 16 KB page aligned.
# LAME source: official release tarball from
# https://downloads.sourceforge.net/project/lame/lame/3.100/lame-3.100.tar.gz
# SHA-256 ddfe36cab873794038ae2c1210557ad34857a4b6bdc515785d1da9e175b1da1e
# Usage: NDK=/path/to/android-ndk-r28c LAME_SRC=/path/to/lame-3.100 \
#          tools/build_lame.sh
# Optional LAME_ABIS (space-separated) overrides the ABI list, e.g.
# CI debug builds add x86_64 so the debug APK installs on x86_64
# emulators (Android 7.0 min-SDK smoke). Release builds keep the
# default arm64-v8a + armeabi-v7a only.
#   LAME_ABIS="arm64-v8a armeabi-v7a x86_64" tools/build_lame.sh
set -euo pipefail
cd "$(dirname "$0")/.."
NDK="${NDK:?set NDK to the Android NDK r28+ directory}"
LAME_SRC="${LAME_SRC:?set LAME_SRC to the extracted lame-3.100 directory}"
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
[ -x "$TOOLCHAIN/clang" ] || { echo "NDK clang missing"; exit 1; }
[ -f "$LAME_SRC/include/lame.h" ] || { echo "LAME source missing"; exit 1; }

# libmp3lame sources (no mpglib decoder, no frontend).
SOURCES="bitstream.c encoder.c fft.c gain_analysis.c id3tag.c \
lame.c newmdct.c presets.c psymodel.c quantize.c quantize_pvt.c \
reservoir.c set_get.c tables.c takehiro.c util.c vbrquantize.c \
VbrTag.c version.c"

build_abi() {
  local abi="$1" target="$2"
  local out="app/src/main/jniLibs/$abi/libzyrolame.so"
  mkdir -p "app/src/main/jniLibs/$abi"
  local objs=()
  local tmp
  tmp="$(mktemp -d)"
  for src in $SOURCES; do
    "$TOOLCHAIN/clang" --target="$target" -O2 -fPIC \
      -DHAVE_CONFIG_H -I"$LAME_SRC" -I"$LAME_SRC/include" \
      -I"$LAME_SRC/libmp3lame" -DSTDC_HEADERS=1 \
      -c "$LAME_SRC/libmp3lame/$src" -o "$tmp/${src%.c}.o"
    objs+=("$tmp/${src%.c}.o")
  done
  "$TOOLCHAIN/clang" --target="$target" -O2 -fPIC \
    -I"$LAME_SRC/include" \
    -c native/zyro_lame_jni.c -o "$tmp/zyro_lame_jni.o"
  objs+=("$tmp/zyro_lame_jni.o")
  # 16 KB ELF alignment (NDK r28 defaults to it; flags explicit
  # so older NDKs also produce compliant libraries).
  "$TOOLCHAIN/clang" --target="$target" -shared \
    -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384 \
    -Wl,-soname,libzyrolame.so \
    "${objs[@]}" -lm -o "$out"
  "$TOOLCHAIN/llvm-strip" "$out"
  rm -rf "$tmp"
  echo "built $out"
  "$TOOLCHAIN/llvm-readelf" -Wl "$out" | grep -E "LOAD|RELRO" || true
}

# Minimal config.h so HAVE_CONFIG_H builds without autotools.
if [ ! -f "$LAME_SRC/config.h" ]; then
  cat > "$LAME_SRC/config.h" <<'EOF'
#define STDC_HEADERS 1
#define HAVE_STRING_H 1
#define HAVE_STDINT_H 1
#define HAVE_INTTYPES_H 1
#define HAVE_ERRNO_H 1
#define HAVE_LIMITS_H 1
#define HAVE_MATH_H 1
#define SIZEOF_DOUBLE 8
#define SIZEOF_FLOAT 4
#define SIZEOF_INT 4
#define SIZEOF_LONG 8
#define SIZEOF_LONG_LONG 8
#define SIZEOF_SHORT 2
#define SIZEOF_UNSIGNED_INT 4
#define SIZEOF_UNSIGNED_LONG 8
#define SIZEOF_UNSIGNED_LONG_LONG 8
#define SIZEOF_UNSIGNED_SHORT 2
#define HAVE_LRINTF 1
#define HAVE_STRCHR 1
#define HAVE_MEMCPY 1
#define HAVE_INDEX 1
typedef float ieee754_float32_t;
typedef double ieee754_float64_t;
EOF
fi

for abi in ${LAME_ABIS:-arm64-v8a armeabi-v7a}; do
  case "$abi" in
    arm64-v8a)   build_abi arm64-v8a aarch64-linux-android24 ;;
    armeabi-v7a) build_abi armeabi-v7a armv7a-linux-androideabi24 ;;
    x86_64)      build_abi x86_64 x86_64-linux-android24 ;;
    x86)         build_abi x86 i686-linux-android24 ;;
    *) echo "unknown LAME_ABIS entry: $abi" >&2; exit 1 ;;
  esac
done
echo "LAME build done"
