# Gestes pour les scénarios du téléphone virtuel. Les sorties vont dans out/.
tap()   { adb shell input tap "$1" "$2"; }
swipe() { adb shell input swipe "$@"; }            # x1 y1 x2 y2 durée_ms
hold()  { adb shell input swipe "$1" "$2" "$1" "$2" "${3:-900}"; }   # appui long : x y durée_ms
key()   { adb shell input keyevent "$1"; }
type_() { adb shell input text "$1"; }
pause() { sleep "$1"; }
shot()  { adb exec-out screencap -p > "out/$1.png"; }
ui()    { adb exec-out uiautomator dump /dev/tty 2>/dev/null | sed 's/></>\n</g' | grep -E 'text="[^"]+"|content-desc="[^"]+"' | sed -E 's/.*(text="[^"]*").*(content-desc="[^"]*").*(bounds="[^"]*").*/\1 \2 \3/' | head -${1:-80}; }
# rec NOM SECONDES lance l'enregistrement ; rec_end NOM le récupère une fois la durée écoulée.
rec()     { adb shell "screenrecord --size 540x1320 --bit-rate 6000000 --time-limit $2 /sdcard/$1.mp4" & REC_PID=$!; sleep 1; }
rec_end() { wait "$REC_PID" 2>/dev/null; sleep 1; adb pull "/sdcard/$1.mp4" "out/$1.mp4" >/dev/null; }
