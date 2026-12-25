mkdir -p resultats
P=com.n4ssd.kairolauncher
adb shell wm size 1080x2300
adb shell wm density 420
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell cmd locale set-app-locales $P --locales fr-FR
adb shell cmd package set-home-activity $P/.MainActivity
adb shell pm clear $P
adb shell cmd locale set-app-locales $P --locales fr-FR
adb shell cmd package set-home-activity $P/.MainActivity
adb logcat -c
adb logcat -s FOLD:* AndroidRuntime:E > resultats/logcat.txt &
timeout 900 adb shell am instrument -w $P.test/$P.FoldCheck > resultats/instrument.txt 2>&1
adb exec-out run-as $P tar c -C files shots > resultats/shots.tar || true
kill %1 || true
