set -e
test=app/src/androidTest/java/com/n4ssd/kairolauncher/DropCheck.kt
# "click": press the views from inside the app (no touch ripple on screen).
if [ "$1" = click ]; then
  sed -i 's/sh("input tap ${p.first} ${p.second}")/ui { all().lastOrNull { it.isClickable \&\& it.isShown \&\& at(it) == p }?.performClick() }/' $test
fi
git diff --stat
