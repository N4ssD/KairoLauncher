mkdir -p resultats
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
adb logcat -v time > resultats/logcat.txt &
( for i in $(seq 1 200); do sleep 8; adb exec-out run-as $P tar c -C files shots > resultats/part.tar 2>/dev/null && [ -s resultats/part.tar ] && cp resultats/part.tar resultats/shots.tar; done ) &
LOOP=$!
# What the phone is doing, seen from outside: a picture and the app's threads each minute.
adb root >/dev/null 2>&1; adb wait-for-device
( for i in $(seq 1 16); do sleep 55; adb exec-out screencap -p > resultats/ecran-$i.png 2>/dev/null; p=$(adb shell pidof $P | tr -d '\r'); [ -n "$p" ] && adb shell debuggerd -j $p > resultats/fils-$i.txt 2>&1; done ) &
timeout 900 adb shell am instrument -w $P.test/$P.DropCheck > resultats/instrument.txt 2>&1
adb exec-out run-as $P tar c -C files shots > resultats/last.tar && [ -s resultats/last.tar ] && cp resultats/last.tar resultats/shots.tar || true
kill $LOOP || true
kill %1 || true
rm -f resultats/part.tar resultats/last.tar; kill %2 %3 2>/dev/null || true
grep -aE "I/FOLD|AndroidRuntime|ActivityTaskManager|Start proc|ANR in|Instrumentation" resultats/logcat.txt > resultats/essentiel.txt || true
tail -c 3000000 resultats/logcat.txt > resultats/l && mv resultats/l resultats/logcat.txt
