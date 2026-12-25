#!/usr/bin/env bash
# Pasang Android Emulator + system image dan buat satu AVD untuk tes Gydust Reader.
# Unduhan SDK/AVD tidak masuk repo. Jalankan sekali saja.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] && [ -f "$ROOT/android/local.properties" ]; then
  SDK="$(sed -n 's/^sdk\.dir=//p' "$ROOT/android/local.properties" | tr -d '\r')"
fi
if [ -z "$SDK" ]; then
  echo "Set ANDROID_HOME atau isi android/local.properties (sdk.dir=...)." >&2
  exit 1
fi

BIN="$SDK/cmdline-tools/latest/bin"
SDKM="${BIN}/sdkmanager"
AVDM="${BIN}/avdmanager"
[ -x "$SDKM" ] || SDKM="$(command -v sdkmanager)"
[ -x "$AVDM" ] || AVDM="$(command -v avdmanager)"

IMAGE="${EMULATOR_IMAGE:-system-images;android-28;default;x86_64}"
AVD_NAME="${EMULATOR_AVD:-gydust_reader_api28}"
export ANDROID_HOME="$SDK"
export ANDROID_SDK_ROOT="$SDK"

IMG_DIR="$SDK/system-images/$(echo "$IMAGE" | cut -d';' -f2)/$(echo "$IMAGE" | cut -d';' -f3)/$(echo "$IMAGE" | cut -d';' -f4)"
if [ ! -x "$SDK/emulator/emulator" ] || [ ! -d "$IMG_DIR" ]; then
  echo "Memasang emulator, platform-tools, dan $IMAGE ..."
  (yes || true) | "$SDKM" --licenses >/dev/null 2>&1 || true
  "$SDKM" "emulator" "platform-tools" "$IMAGE"
fi

if [ ! -f "${HOME}/.android/avd/${AVD_NAME}.avd/config.ini" ]; then
  echo "Membuat AVD $AVD_NAME ..."
  echo no | "$AVDM" create avd -n "$AVD_NAME" -k "$IMAGE" --force --device "pixel_2"
  CFG="${HOME}/.android/avd/${AVD_NAME}.avd/config.ini"
  sed -i -E '/^(hw\.(cpu\.ncore|lcd\.width|lcd\.height|lcd\.density|ramSize)|vm\.heapSize)[[:space:]]*=/d' "$CFG"
  {
    echo "hw.lcd.width=720"
    echo "hw.lcd.height=1280"
    echo "hw.lcd.density=320"
    echo "hw.ramSize=2048"
    echo "vm.heapSize=256"
    echo "hw.cpu.ncore=3"
  } >> "$CFG"
fi

echo "Selesai. AVD: $AVD_NAME. Jalankan: scripts/emulator-run.sh"
