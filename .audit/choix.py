from common import *
ARG = os.environ.get('ARG') or 'cover'
def keep(n, w=440): i = shot(); emit(n, i, width=w, quality=78); return i
def looks(): return {k: v[1] for k, v in read_prefs('looks').items()}
def setlook(**k):
    kill(); p = read_prefs('looks')
    for a, v in k.items(): p[a] = ('string', v)
    write_prefs('looks', p); kill()
def yes(name, ok, *more): result(name, 'PASS' if ok else 'FAIL', more)
def speed(x): sh('settings put global animator_duration_scale %s' % x)
def panel(target, focus=None): sh("am start -n %s/.settings.PanelActivity --es target %s %s" % (P, target, '--es focus ' + focus if focus else '')); time.sleep(4)
def film(name, x, y, secs=7):
    # toutes les images, sur le téléphone lui-même
    sh('rm -f /sdcard/f.mp4'); p = subprocess.Popen(['adb', 'shell', 'screenrecord --time-limit %d --size %s --bit-rate 8000000 /sdcard/f.mp4' % (secs, SIZE)]); time.sleep(2)
    sh('input tap %d %d' % (x, y)); p.wait(); time.sleep(1)
    subprocess.run(['adb', 'pull', '/sdcard/f.mp4', '/tmp/f.mp4'], capture_output=True); sh('rm -rf /tmp/fr'); subprocess.run('rm -rf /tmp/fr; mkdir /tmp/fr; ffmpeg -v error -i /tmp/f.mp4 -vsync 0 /tmp/fr/%04d.png', shell=True)
    fs = [Image.open(f).convert('RGB') for f in sorted(__import__('glob').glob('/tmp/fr/*.png'))]; log('FILM', name, len(fs))
    if not fs: return
    # les images qui changent le plus, dans l'ordre
    d = [0] + [diff(fs[i - 1], fs[i], top=0) for i in range(1, len(fs))]; log('ECARTS', name, d)
    first = next((i for i, v in enumerate(d) if v > .4), 0); pick = sorted(set(range(max(0, first - 1), min(len(fs), first + 17))))
    sheet(name, [('%d %.1f' % (i, d[i]), fs[i]) for i in pick], cols=6, width=230)
import subprocess
c = setup(ARG)
try:
    sh('which ffmpeg || true'); subprocess.run('which ffmpeg || sudo apt-get install -y -qq ffmpeg', shell=True)
    load_state('base'); sh('cmd uimode night yes'); adb('logcat', '-b', 'all', '-c'); w, h = d().window_size(); SIZE = '%dx%d' % (w // 2 // 8 * 8, h // 2 // 8 * 8)
    setlook(markStyle='oled', markColor='rouge'); start(6); speed(3)
    settings = lambda: (sh("am start -n %s/.SettingsActivity" % P), time.sleep(4))
    settings(); panel('theme', 'markStyle'); keep('a0_logo'); log('VU', seen(40))
    film('a1_style', *pos('Glass', last=True)); film('a2_retour', *pos('OLED', last=True)); keep('a3_apres')
    d().swipe(w // 2, int(h * .7), w // 2, int(h * .55), .6); time.sleep(2); keep('a4_defile')
    film('a5_couleur', *pos('Corail', last=True)); film('a6_couleur', *pos('Jade', last=True)); keep('a7_apres')
    l = looks(); yes('choix gardes', (l.get('markStyle'), l.get('markColor')) == ('oled', 'jade'), l.get('markStyle'), l.get('markColor'))
    kill(); start(5); settings(); panel('homePages'); log('PAGES', seen(40)); keep('b0_pages')
    ok = tap_text('Indicateur de page', 3); keep('b1_indicateur'); yes('indicateur', ok and el('Point signal'), seen(30))
    if el('Point signal'):
        film('b2_signal', *pos('Point signal')); film('b3_ligne', *pos('Ligne')); emit('b4_contour', shot().crop((0, int(h * .3), w, int(h * .75))), width=900, quality=85)
    kill(); setlook(drawerSearch='bottom', drawerRows='3', drawerCols='3'); speed(1); start(6); drawer()
    for k in range(3): sh('input swipe %d %d %d %d 1500' % (w // 2, int(h * .6), w // 2, int(h * (.55 - .03 * k)))); time.sleep(1.5)
    keep('c1_barre_bas', 700)
    sh('cmd uimode night no'); setlook(drawerSearch='top'); start(6); drawer(); sh('input swipe %d %d %d %d 1500' % (w // 2, int(h * .6), w // 2, int(h * .45))); time.sleep(2); keep('c2_barre_haut', 700)
    result('plantages', 'FAIL' if crashes() else 'PASS', crashes()[:8])
except Exception as ex:
    traceback.print_exc(); result('choix', 'ERROR', ex); keep('z_erreur'); log(seen())
dump_logs('choix')
