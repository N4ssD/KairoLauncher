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
    e = window(); time.sleep(1); keep('a1_parametres'); t = seen(60); log('MENU', t)
    ys = {n: d()(text=n)[0].info['bounds']['top'] for n in ('Langue', 'Sons', 'Barre des réglages') if d()(text=n).exists}
    yes('place', 'Sons' in ys and ys.get('Langue', -1) < ys['Sons'] < ys.get('Barre des réglages', 9e9), ys)
    e.click(); time.sleep(2.5); a = keep('b1_fenetre'); t = seen(60); log('FENETRE', t)
    yes('contenu', all(any(k in x for x in t) for k in ('Volume des sons', 'Casse du logo', '80', 'Toujours muets')), t)
    w, h = a.size; b = d()(textContains='VOLUME')[0].info['bounds'] if d()(textContains='VOLUME').exists else d()(text='Volume')[0].info['bounds']
    title = d()(text='Sons')[-1 if d()(text='Sons').count == 1 else d()(text='Sons').count - 1].info['bounds']
    X, Y = w // 2, (title['bottom'] + b['top']) // 2; log('LOGO', X, Y)
    crop = lambda i: i.crop((0, max(0, title['top'] - 40), w, b['top'] + 40))
    def film(label, n=10):
        sheet(label, [(str(k), crop(shot())) for k in range(n)], cols=5, width=230)
    clear(); sh('settings put global animator_duration_scale 4'); time.sleep(.5); click('Écouter : Casse du logo', wait=.1); film('b2_ecoute'); time.sleep(6)
    sh('settings put global animator_duration_scale 1'); l = lg(); yes('ecouter', len(heard(l)) == 3 and 'volume=0.8' in ' '.join(l), l, power())
    time.sleep(2); clear()
    for _ in range(3): tap(X, Y, .5)
    film('b3_trois_coups', 5); time.sleep(5); l = lg(); yes('trois coups', len(heard(l)) == 3, l); keep('b4_apres')
    clear(); click('Diminuer Volume des sons', wait=1.2) if el('Diminuer Volume des sons') else log('STEPPER', [x.info.get('contentDescription') for x in d()(clickable=True)])
    l = lg(); yes('volume baisse', 'volume=0.7' in ' '.join(l) and heard(l) and looks().get('soundVolume') == '70', l, looks().get('soundVolume'))
    for _ in range(7): click('Diminuer Volume des sons', wait=.6)
    time.sleep(1); keep('b5_coupe'); clear(); click('Écouter : Casse du logo', wait=5); l = lg(); yes('a zero muet', not heard(l) and l and looks().get('soundVolume') == '0', l, looks().get('soundVolume'), seen(60))
    shut('Annuler'); keep('c1_annule'); yes('annuler remet', looks().get('soundVolume') in (None, '80'), looks().get('soundVolume'))
    reach('Sons').click(); time.sleep(2.5); b = d()(text='Casse du logo'); clear(); b[b.count - 1].click(); time.sleep(1.2); keep('c2_eteint')
    for _ in range(3): tap(X, Y, .5)
    time.sleep(5); l = lg(); yes('interrupteur', looks().get('markSound') == 'off' and not heard(l) and l, l)
    clear(); click('Écouter : Casse du logo', wait=6); l = lg(); yes('ecouter eteint', len(heard(l)) == 3, l)
    shut('OK'); yes('valider garde', looks().get('markSound') == 'off', looks().get('markSound')); keep('c3_apres_ok')
    # le theme n'a plus le son
    kill(); start(5); settings(); keep('d0_haut'); reach('Thème').click(); time.sleep(2.5); log('THEME', seen(60))
    W, H2 = d().window_size(); m = d()(text='MODE')[0].info['bounds']; e = d()(description='Logo')
    if e.exists: e[e.count - 1].click()
    else: tap(m['left'] + int((W - 2 * m['left']) * .9), m['top'] - int(H2 * .05))
    time.sleep(3)
    keep('d1_theme_logo'); t = seen(60); yes('theme sans son', not any(x == 'MODE' for x in t) and not any('asse' in x or 'Son ' in x for x in t), t); back()
    sh('cmd uimode night no'); e = window(); keep('e0_clair_parametres'); e.click(); time.sleep(5); keep('e1_clair')
    result('plantages', 'FAIL' if crashes() else 'PASS', crashes()[:8])
except Exception as ex:
    traceback.print_exc(); result('sons', 'ERROR', ex); keep('z_erreur'); log(seen())
dump_logs('sons')
