from common import *
ARG = os.environ.get('ARG') or 'cover'
def keep(n, w=400): i = shot(); emit(n, i, width=w, quality=70); return i
def pick(n):
    e = d()(text=n); e.wait(timeout=8); e[e.count - 1].click(); time.sleep(1.2)
def setlook(**k):
    kill(); p = read_prefs('looks')
    for a, v in k.items():
        if v is None: p.pop(a, None)
        else: p[a] = ('string', v)
    write_prefs('looks', p); kill()
def opens(page=None, wait=5):
    start(5); sh("am start -n %s/.SettingsActivity %s" % (P, "--es page '%s'" % page if page else '')); time.sleep(wait)
def lum(i, x, y): r, g, b = i.getpixel((int(i.width * x), int(i.height * y))); return (r + g + b) // 3
c = setup(ARG)
try:
    sh('settings put global animator_duration_scale 1'); load_state('base'); sh('cmd uimode night no'); adb('logcat', '-b', 'all', '-c')
    # premier démarrage en clair
    sh('pm clear %s' % P); time.sleep(2); sh('cmd package set-home-activity %s/.MainActivity' % P); start(2); keep('a0_arrivee'); time.sleep(8)
    a = keep('a1_bonjour'); result('demarrage clair', 'PASS' if lum(a, .05, .5) > 215 else 'FAIL', lum(a, .05, .5))
    pick('Commencer'); time.sleep(1.5); keep('a2_suite'); pick('Partir de zéro'); time.sleep(3); keep('a3_style')
    pick('Continuer'); time.sleep(4); keep('a4_accueil')
    # les reglages en clair, plusieurs variantes
    for s, k in (('glass', 'violet'), ('mat', 'jade'), ('oled', 'corail'), ('oled', 'taupe'), ('glass', 'ardoise'), ('mat', 'rouge'), ('oled', 'jade'), ('mat', 'violet'), ('glass', 'taupe')):
        setlook(markStyle=s, markColor=k); opens(); i = keep('b_%s_%s' % (s, k)); l = lum(i, .97, .3); result('reglages %s %s' % (s, k), 'PASS' if l > 205 else 'FAIL', l)
    w, h = d().window_size(); d().swipe(w // 2, int(h * .7), w // 2, int(h * .35), .3); time.sleep(1.5); keep('b8_defile')
    # la fenetre Fond et logo : apercu en direct
    setlook(markStyle=None, markColor=None); opens('Look & feel'); keep('c1_apparence'); ok = tap_text('Fond et logo', 3, exact=False); keep('c2_panneau')
    p0 = shot(); 
    if tap_text('OLED', 2, scroll=False): p1 = keep('c3_panneau_oled'); result('apercu change', 'PASS' if diff(p0, p1) > .2 else 'FAIL', diff(p0, p1))
    else: result('apercu change', 'FAIL', seen())
    back(); back(); home()
    # respiration
    def breath(n):
        opens(); ims = []
        for _ in range(6): ims.append(shot()); time.sleep(.7)
        m = max(diff(ims[0], x, top=60) for x in ims[1:]); log('RESP', n, m); return m, ims
    setlook(markStyle='oled', markColor='violet'); m, ims = breath('on'); result('respire', 'PASS' if m > .15 else 'FAIL', m)
    box = lambda i: i.crop((int(i.width * .5), 0, i.width, int(i.width * .5 if ARG == 'cover' else i.width * .3)))
    sheet('d1_respiration', [(str(k), box(x)) for k, x in enumerate(ims)], cols=6, width=230)
    p = read_prefs('looks'); p['markPulse'] = ('string', 'off'); write_prefs('looks', p); kill(); m, _ = breath('off'); result('respiration coupee', 'PASS' if m < .02 else 'FAIL', m)
    setlook(markPulse=None); sh('dumpsys battery unplug; settings put global low_power 1'); time.sleep(2); m, _ = breath('eco'); result('economie energie', 'PASS' if m < .02 else 'FAIL', m); sh('settings put global low_power 0; dumpsys battery reset')
    # automatique : le telephone passe en sombre, puis revient
    setlook(markStyle=None, markColor=None); opens(); sh('cmd uimode night yes'); time.sleep(9); i = keep('e1_auto_sombre'); result('auto sombre', 'PASS' if lum(i, .97, .3) < 60 else 'FAIL', lum(i, .97, .3))
    sh('cmd uimode night no'); time.sleep(9); i = keep('e2_auto_clair'); result('auto clair', 'PASS' if lum(i, .97, .3) > 215 else 'FAIL', lum(i, .97, .3))
    setlook(markStyle='oled', markColor='jade', nightMode='on'); opens(); keep('e3_sombre'); sh("am start -n %s/.SettingsActivity --es page 'Backup'" % P); time.sleep(3); pg = d()(text='Sauvegarde'); tap_text('Démarrage rapide', 4); keep('e4_rapide_sombre'); back(); home()
    setlook(nightMode='off'); opens('Backup'); tap_text('Démarrage rapide', 4); keep('e5_rapide_clair'); pick('Noir'); keep('e6_rapide_noir'); back(); home()
    # une couleur de fond choisie a la main garde son halo
    setlook(c_surface='#FFFFE9D0', nightMode='off'); opens(); keep('f1_fond_perso'); opens('Look & feel'); keep('f3_perso_apparence')
    # sans animations
    setlook(c_surface=None); sh('settings put global animator_duration_scale 0'); opens(); keep('f2_sans_animation'); result('images', 'OBSERVED', '')
except Exception as ex:
    traceback.print_exc(); result('clair', 'ERROR', ex); keep('z_erreur'); log(seen())
dump_logs('clair')
