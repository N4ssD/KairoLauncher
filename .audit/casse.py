from common import *
ARG = os.environ.get('ARG') or 'cover'
def keep(n, w=400): i = shot(); emit(n, i, width=w, quality=70); return i
def setlook(**k):
    kill(); p = read_prefs('looks')
    for a, v in k.items():
        if v is None: p.pop(a, None)
        else: p[a] = ('string', v)
    write_prefs('looks', p); kill()
def opens(wait=5): start(5); sh("am start -n %s/.SettingsActivity" % P); time.sleep(wait)
c = setup(ARG)
try:
    load_state('base'); sh('cmd uimode night yes'); sh('cmd notification set_dnd off; cmd audio set-ringer-mode NORMAL'); adb('logcat', '-b', 'all', '-c')
    def anim(x): sh('settings put global animator_duration_scale %s' % x)
    # le logo : en haut a droite
    def gem():
        den = int(re.findall(r'(\d+)\s*$', sh('wm density').strip())[-1]) / 160; w = d().window_size()[0]
        return w - (24 + 35 + 42) * den, None, den
    anim(1); opens(); a = keep('a0_repos'); w, h = a.size
    # centre du logo : la zone la plus violette en haut a droite
    box = a.crop((int(w * .72), int(h * .03), w, int(h * .22))); px = box.load(); xs = []; ys = []
    for y in range(0, box.height, 3):
        for x in range(0, box.width, 3):
            r, g, b = px[x, y]
            if b > 120 and b - g > 70: xs.append(x); ys.append(y)
    X, Y = int(w * .72) + (min(xs) + max(xs)) // 2, int(h * .03) + (min(ys) + max(ys)) // 2; log('LOGO', X, Y, w, h)
    den = gem()[2]; R = int(75 * den)
    crop = lambda i: i.crop((max(0, X - R), max(0, Y - R), min(w, X + R), Y + R))
    def frames(label, n):
        k = []
        for _ in range(n): k.append((str(len(k)), crop(shot())))
        sheet(label, k, cols=8, width=220); return k
    def series(label, night, style, color):
        sh('cmd uimode night %s' % night); setlook(markStyle=style, markColor=color); anim(1); opens()
        for turn in (1, 2):
            anim(10); time.sleep(.6); k = []
            # trois coups rapproches, puis au ralenti
            sh('input tap %d %d' % (X + 8, Y - 8)); k += [('c1', crop(shot()))]
            sh('input tap %d %d' % (X + 8, Y - 8)); k += [('c2', crop(shot())), ('c2b', crop(shot()))]
            sh('input tap %d %d' % (X + 8, Y - 8))
            for i in range(14): k.append((str(i), crop(shot())))
            sheet('%s_%d' % (label, turn), k, cols=10, width=190)
            if turn == 1: keep('%s_apres' % label, 300)
            anim(1); sh('input keyevent VOLUME_DOWN'); time.sleep(5)  # fin du jeu cache
    series('sombre', 'yes', 'glass', 'violet')
    result('images', 'OBSERVED', '')
    # la fenetre Theme, onglet Logo : l'interrupteur
    anim(1); setlook(markSound=None, markStyle=None, markColor=None); opens(); ok = tap_text('Thème', 3); keep('f0_theme'); ok = tap_text('Logo', 3, scroll=False) and ok; keep('f1_logo')
    ok = tap_text('Son de la casse', 2) and ok; keep('f2_son'); result('interrupteur', 'PASS' if ok else 'FAIL', seen())
    # les autres pages s'ouvrent
    opens(); w, h = d().window_size()
    for n in range(3): d().swipe(w // 2, int(h * .75), w // 2, int(h * .3), .3); time.sleep(1.5)
    keep('g_bas_de_page')
except Exception as ex:
    traceback.print_exc(); result('casse', 'ERROR', ex); keep('z_erreur'); log(seen())
dump_logs('casse')
