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
    def power():
        # l'historique de puissance du melangeur : -inf = silence
        t = sh('dumpsys media.audio_flinger'); out = []
        for m in re.finditer(r'Signal power history.*?(?=\n\s*\n|\Z)', t, re.S): out += [float(v) for v in re.findall(r'-\d+\.\d+', m.group(0))]
        return out, t
    def case(name, prep, want, undo=''):
        for q in prep: sh(q)
        time.sleep(2); kill(); opens(6); adb('logcat', '-c')
        for _ in range(2): sh('input tap %d %d' % (X, Y)); time.sleep(1.2)
        time.sleep(1); pw, raw = power(); lg = [l.split('VERRE')[-1].strip() for l in adb('logcat', '-d', '-s', 'VERRE:I').splitlines() if 'VERRE' in l and ('blow' in l or 'stream' in l)]
        tracks = [l.strip()[:150] for l in raw.splitlines() if re.search('underruns|Tracks of which|Total writes|Standby', l, re.I)][:6]
        log('SON', name, lg, 'puissance', sorted(pw)[-4:], tracks)
        played = any(re.search(r'stream=[1-9]', l) for l in lg); result('son ' + name, 'PASS' if played == want else 'FAIL', (lg, sorted(pw)[-2:]))
        time.sleep(9)
        for q in undo.split(';'):
            if q: sh(q)
    def media(n): return 'cmd media_session volume --stream 3 --set %d' % n
    log('MODES', sh('cmd audio get-ringer-mode'), sh('settings get global mode_ringer'), sh('cmd media_session volume --stream 3 --get'))
    log('FLINGER', [l for l in power()[1].splitlines() if 'ignal' in l][:6])
    case('normal', ['cmd notification set_dnd off', 'cmd audio set-ringer-mode NORMAL', media(8)], True)
    case('ne pas deranger', ['cmd notification set_dnd priority'], True, 'cmd notification set_dnd off')
    case('multimedia a zero', ['cmd audio set-ringer-mode NORMAL', media(0)], True, media(8))
    case('vibreur', ['cmd audio set-ringer-mode VIBRATE'], False)
    case('silencieux', ['cmd audio set-ringer-mode SILENT'], False, 'cmd notification set_dnd off;cmd audio set-ringer-mode NORMAL')
except Exception as ex:
    traceback.print_exc(); result('casse', 'ERROR', ex); keep('z_erreur'); log(seen())
dump_logs('casse')
