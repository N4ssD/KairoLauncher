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
timeout 900 adb shell am instrument -w $P.test/$P.DropCheck > resultats/instrument.txt 2>&1
adb exec-out run-as $P tar c -C files shots > resultats/last.tar && [ -s resultats/last.tar ] && cp resultats/last.tar resultats/shots.tar || true
kill $LOOP || true
kill %1 || true
rm -f resultats/part.tar resultats/last.tar; tail -c 3000000 resultats/logcat.txt > resultats/l && mv resultats/l resultats/logcat.txt
