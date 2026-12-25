from common import *
import subprocess, glob
ARG = os.environ.get('ARG') or 'cover'
def keep(n, w=440): i = shot(); emit(n, i, width=w, quality=78); return i
def setlook(**k):
    kill(); p = read_prefs('looks')
    for a, v in k.items(): p[a] = ('string', v)
    write_prefs('looks', p); kill()
def speed(x): sh('settings put global animator_duration_scale %s' % x)
def panel(target, focus=None): sh("am start -n %s/.settings.PanelActivity --es target %s %s" % (P, target, '--es focus ' + focus if focus else '')); time.sleep(4)
def film(name, x, y, act=None, secs=7):
    sh('rm -f /sdcard/f.mp4'); p = subprocess.Popen(['adb', 'shell', 'screenrecord --time-limit %d --size %s --bit-rate 8000000 /sdcard/f.mp4' % (secs, SIZE)]); time.sleep(2)
    sh(act or 'input tap %d %d' % (x, y)); p.wait(); time.sleep(1); subprocess.run(['adb', 'pull', '/sdcard/f.mp4', '/tmp/f.mp4'], capture_output=True); subprocess.run('rm -rf /tmp/fr; mkdir /tmp/fr; ffmpeg -v error -i /tmp/f.mp4 -vsync 0 /tmp/fr/%04d.png', shell=True)
    fs = [Image.open(f).convert('RGB') for f in sorted(glob.glob('/tmp/fr/*.png'))]; W, H = fs[0].size; cy = int(y * H / h); b = int(H * .14)
    fs = [f.crop((0, max(0, cy - b), W, min(H, cy + b))) for f in fs]; dd = [0] + [diff(fs[i - 1], fs[i], top=0) for i in range(1, len(fs))]
    log('ECARTS', name, dd); first = next((i for i, v in enumerate(dd) if v > 1), 1); pick = [i for i in range(max(0, first - 1), len(fs)) if i == first - 1 or dd[i] > .05][:20]
    sheet(name, [('%d %.1f' % (i, dd[i]), fs[i]) for i in pick], cols=5, width=270); return max(dd)
c = setup(ARG)
try:
    subprocess.run('which ffmpeg || sudo apt-get install -y -qq ffmpeg', shell=True)
    load_state('base'); sh('cmd uimode night yes'); adb('logcat', '-b', 'all', '-c'); w, h = d().window_size(); SIZE = '%dx%d' % (w // 2 // 8 * 8, h // 2 // 8 * 8)
    setlook(markStyle='oled', markColor='rouge'); start(6); speed(5)
    settings = lambda: (sh("am start -n %s/.SettingsActivity" % P), time.sleep(4))
    settings(); panel('theme', 'markStyle'); x, y = pos('Glass', last=True); film('a1_carte', x, y); film('a2_couleur', *pos('Corail', last=True)); time.sleep(2); a3 = keep('a3_repos')
    x, y = pos('Mat', last=True); film('a4_tenu', x, y, 'input swipe %d %d %d %d 900' % (x, y, x, y))
    # faire défiler ne doit rien écraser
    x, y = pos('Violet', last=True); film('a5_defile', x, y, 'input swipe %d %d %d %d 700' % (x, y, x, y - 160)); keep('a6_apres')
    kill(); start(5); settings(); panel('homePages'); tap_text('Indicateur de page', 4); film('b1_ligne', *pos('Point signal')); film('b2_ligne', *pos('Ligne')); time.sleep(2); keep('b3_repos')
    speed(1); r = lambda: shot(); click('Points simples', wait=5) ; u = r(); time.sleep(1); result('repos stable', 'PASS' if diff(u, r()) < 1.5 else 'FAIL', diff(u, r()))
    kill(); setlook(controlMotion='off'); start(5); settings(); panel('homePages'); tap_text('Indicateur de page', 4); film('c1_aucun', *pos('Points'))
    kill(); setlook(controlMotion='stretch'); start(6); home(); keep('d1_accueil')
    result('plantages', 'FAIL' if crashes() else 'PASS', crashes()[:8])
except Exception as ex:
    traceback.print_exc(); result('goutte', 'ERROR', ex); keep('z_erreur'); log(seen())
dump_logs('goutte')
