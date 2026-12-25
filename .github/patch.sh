set -e
ui=app/src/main/java/com/n4ssd/kairolauncher
drop=$ui/ui/SearchDrop.kt
page=$(grep -rl "fun openSearch\|var openSearch" $ui)
case $1 in
  nodraw) sed -i 's/override fun onDraw(canvas: Canvas) {$/override fun onDraw(canvas: Canvas) { if (true) return/' $drop ;;
  nokbd) sed -i -e '/ime.showSoftInput(field, 0)/d' -e '/field.requestFocus()/d' $page ;;
esac
git diff --stat
