mkdir -p resultats
adb root >/dev/null 2>&1; adb wait-for-device; sleep 5
P=com.n4ssd.kairolauncher
adb shell wm size 720x1560
adb shell wm density 280
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell cmd locale set-app-locales $P --locales fr-FR
adb shell cmd package set-home-activity $P/.MainActivity
adb shell pm clear $P
adb shell cmd locale set-app-locales $P --locales fr-FR
adb shell cmd package set-home-activity $P/.MainActivity
adb shell settings put secure show_ime_with_hard_keyboard 0
adb logcat -c
adb logcat -b main,system,crash -v time '*:V' | grep --line-buffered -aE "I/FOLD|AndroidRuntime|DEBUG|Start proc|Force stopping|ANR in|nstrumentation|Fatal|FATAL|ActivityTaskManager: START|Crash|crash" > resultats/essentiel.txt &
( for i in $(seq 1 200); do sleep 8; adb exec-out run-as $P tar c -C files shots > resultats/part.tar 2>/dev/null && [ -s resultats/part.tar ] && cp resultats/part.tar resultats/shots.tar; done ) &
LOOP=$!
# A minute and a half without a word from the test: say what the phone shows, and stop there.
( sleep 100; grep -q "I/FOLD" resultats/essentiel.txt || { adb exec-out screencap -p > resultats/ecran.png; adb shell dumpsys activity processes | grep -a -B3 -A25 kairolauncher | head -150 > resultats/processus.txt; p=$(adb shell pidof $P | tr -d '\r'); [ -n "$p" ] && adb shell debuggerd -j $p > resultats/fils.txt 2>&1; adb shell ps -A | grep -aE "kairo|am|app_process" > resultats/ps.txt; pkill -f "am instrument"; } ) &
timeout 900 adb shell am instrument -w $P.test/$P.DropCheck > resultats/instrument.txt 2>&1
adb exec-out run-as $P tar c -C files shots > resultats/last.tar && [ -s resultats/last.tar ] && cp resultats/last.tar resultats/shots.tar || true
kill $LOOP || true
pkill -f "adb logcat" || true
