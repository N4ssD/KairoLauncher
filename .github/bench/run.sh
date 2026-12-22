#!/usr/bin/env bash
# Lance Kairo sur le téléphone virtuel, joue le scénario donné et imprime les images en texte dans le journal.
set -u
mkdir -p out
. .github/bench/lib.sh
case "${SCREEN:-cover}" in
  inner) SIZE=2176x1812; DPI=420 ;;
  *)     SIZE=1080x2640; DPI=420 ;;
esac
adb shell wm size "$SIZE"
adb shell wm density "$DPI"
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell cmd package set-home-activity com.n4ssd.kairolauncher/.MainActivity
adb shell input keyevent KEYCODE_HOME
sleep 4
adb logcat -c
printf '%s\n' "$SCENARIO" > scenario.sh
echo "=== scénario ==="; cat scenario.sh; echo "=== sortie ==="
bash -c '. .github/bench/lib.sh; set -x; . ./scenario.sh' 2>&1
echo "=== erreurs ==="
adb logcat -d -s AndroidRuntime:E Kairo:W DEBUG:F | tail -40
echo "=== images ==="
for f in out/*.png; do [ -f "$f" ] || continue
  n=$(basename "$f" .png); ffmpeg -v error -y -i "$f" -vf scale=300:-1 -q:v 7 "out/$n.jpg"
  echo "@@IMG $n"; base64 -w0 "out/$n.jpg"; echo; echo "@@END"; done
for f in out/*.mp4; do [ -f "$f" ] || continue
  n=$(basename "$f" .mp4); mkdir -p "out/f_$n"
  ffmpeg -v error -y -i "$f" -vf "fps=${FPS:-10},scale=240:-1" -q:v 8 "out/f_$n/%03d.jpg"
  for j in out/f_$n/*.jpg; do echo "@@IMG ${n}_$(basename "$j" .jpg)"; base64 -w0 "$j"; echo; echo "@@END"; done; done
