#!/usr/bin/env bash
# Jalankan emulator Gydust Reader tanpa jendela lalu tunggu boot selesai.
# Di lingkungan tanpa /dev/kvm, emulator memakai emulasi software (-accel off).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] && [ -f "$ROOT/android/local.properties" ]; then
  SDK="$(sed -n 's/^sdk\.dir=//p' "$ROOT/android/local.properties" | tr -d '\r')"
fi
: "${SDK:?Set ANDROID_HOME atau isi android/local.properties}"
AVD_NAME="${EMULATOR_AVD:-gydust_reader_api28}"
EMULATOR="$SDK/emulator/emulator"
ADB="$SDK/platform-tools/adb"
# Pustaka sistem tambahan (X11, pulse, NSS) bila tidak tersedia di host.
LIBS="${EMULATOR_LIBS:-$(dirname "$SDK")/emulator-libs}"
if [ -d "$LIBS/usr/lib/x86_64-linux-gnu" ]; then
  export LD_LIBRARY_PATH="$LIBS/usr/lib/x86_64-linux-gnu:$LIBS/usr/lib/x86_64-linux-gnu/pulseaudio:$LIBS/usr/lib/x86_64-linux-gnu/nss:${LD_LIBRARY_PATH:-}"
fi
LOG="${EMULATOR_LOG:-/tmp/gydust-emulator.log}"
TIMEOUT="${EMULATOR_TIMEOUT:-900}"

if "$ADB" devices 2>/dev/null | grep -q "emulator-.*device"; then
  echo "Emulator sudah berjalan."
  exit 0
fi

if [ ! -x "$EMULATOR" ]; then
  echo "Emulator belum terpasang. Jalankan scripts/emulator-setup.sh dulu." >&2
  exit 1
fi

# Bersihkan lock sisa proses emulator yang sudah mati.
rm -f "$HOME/.android/avd/${AVD_NAME}.avd/"*.lock

ARGS=(-avd "$AVD_NAME" -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 2048 -cores 3)
if [ -e /dev/kvm ]; then
  echo "KVM tersedia: memakai akselerasi KVM."
  ARGS+=(-accel auto)
else
  echo "KVM tidak tersedia: memakai emulasi software (-accel off). Boot bisa lambat."
  export ANDROID_I_WANT_MY_TCG=yes
  ARGS+=(-accel off)
fi

nohup "$EMULATOR" "${ARGS[@]}" > "$LOG" 2>&1 &
echo $! > /tmp/gydust-emulator.pid
"$ADB" start-server >/dev/null 2>&1 || true
echo "Menunggu emulator boot (log: $LOG) ..."
START=$(date +%s)
while true; do
  BOOT="$("$ADB" -e shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  if [ "$BOOT" = "1" ]; then
    echo "Emulator siap dalam $(( $(date +%s) - START )) detik."
    "$ADB" -e shell input keyevent 82 >/dev/null 2>&1 || true
    exit 0
  fi
  if [ $(( $(date +%s) - START )) -ge "$TIMEOUT" ]; then
    echo "Emulator belum selesai boot setelah ${TIMEOUT} detik. Cek $LOG." >&2
    exit 1
  fi
  sleep 5
done
