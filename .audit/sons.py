from common import *
ARG = os.environ.get('ARG') or 'cover'
def keep(n, w=420): i = shot(); emit(n, i, width=w, quality=74); return i
def looks(): return {k: v[1] for k, v in read_prefs('looks').items()}
def lg(): return [l.split('VERRE')[-1].strip(' :') for l in adb('logcat', '-d', '-s', 'VERRE:I').splitlines() if 'blow' in l or 'stream' in l]
def clear(): adb('logcat', '-c')
def heard(l): return [x for x in l if re.search(r'stream=[1-9]', x)]
def power():
    t = sh('dumpsys media.audio_flinger'); out = []
    for m in re.finditer(r'Signal power history.*?(?=\n\s*\n|\Z)', t, re.S): out += [float(v) for v in re.findall(r'-\d+\.\d+', m.group(0))]
    return sorted(out)[-3:]
def settings(wait=5): sh("am start -n %s/.SettingsActivity" % P); time.sleep(wait)
def reach(name):
    w, h = d().window_size()
    for _ in range(14):
        e = d()(text=name)
        if e.exists and e[e.count - 1].info['bounds']['bottom'] < h * .86: return e[e.count - 1]
        d().swipe(w // 2, int(h * .72), w // 2, int(h * .40), 0.25); time.sleep(1.2)
    keep('z_cherche'); raise RuntimeError('introuvable ' + name)
def window():
    kill(); start(5); settings(); e = reach('Sons'); return e
def shut(what): click(what, wait=3.5, last=True)
def yes(name, ok, *more): result(name, 'PASS' if ok else 'FAIL', more)
c = setup(ARG)
try:
    load_state('base'); sh('cmd uimode night yes; settings put global animator_duration_scale 1; cmd audio set-ringer-mode NORMAL; cmd media_session volume --stream 3 --set 8'); adb('logcat', '-b', 'all', '-c')
    e = window(); e.click(); time.sleep(3); b = d()(text='Casse du logo'); b = b[b.count - 1].info['bounds']; x, y = (b['left'] + b['right']) // 2, (b['top'] + b['bottom']) // 2
    for n in ('eteint', 'rallume'):
        tap(x, y, 0); k = []
        for _ in range(6): k.append((str(len(k)), shot())); time.sleep(1.5)
        sheet(n, k, cols=6, width=230); log(n, looks().get('markSound'))
except Exception as ex:
    traceback.print_exc(); result('sons', 'ERROR', ex); keep('z_erreur'); log(seen())
dump_logs('sons')
