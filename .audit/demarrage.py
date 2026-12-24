from common import *
import subprocess, glob
ARG = os.environ.get('ARG') or 'cover'
def keep(n): i = shot(); emit(n, i, width=400 if n[:1] in 'cs' else 300, quality=66); return i
def looks(): return {k: v[1] for k, v in read_prefs('looks').items()}
def first():
    sh('pm clear %s' % P); time.sleep(2); sh('cmd package set-home-activity %s/.MainActivity' % P); start(9)
def pick(n): 
    e = d()(text=n); e.wait(timeout=6); e[e.count - 1].click(); time.sleep(1.2)
def top_px(a, b, y0, y1):
    return diff(a.crop((0, y0, a.width, y1)), b.crop((0, y0, b.width, y1)), top=0)
def film(label, names):
    sh('settings put global animator_duration_scale 10'); time.sleep(1); k = []
    for n in names:
        d()(text=n)[0].click()
        for _ in range(8 // len(names)): k.append(shot().resize((208, 208 * c1.height // c1.width)))
    sh('settings put global animator_duration_scale 1'); im = Image.new('RGB', (212 * len(k), k[0].height), 'white')
    for i, f in enumerate(k): im.paste(f, (212 * i, 0))
    emit(label, im, width=im.width, quality=60)
c = setup(ARG)
try:
    for k in ('animator_duration_scale', 'transition_animation_scale', 'window_animation_scale'): sh('settings put global %s 1' % k)
    load_state('base'); sh('cmd package set-home-activity %s/.MainActivity' % P); sh('cmd uimode night no'); adb('logcat', '-b', 'all', '-c')
    # premier démarrage, étape par étape
    first(); time.sleep(3); keep('a1_bonjour'); pick('Commencer'); time.sleep(1.5); c1 = keep('a2_suite')
    film('a3_passage', ['Partir de zéro']); time.sleep(6); s0 = keep('c1_style'); H = s0.height
    result('style', 'PASS' if all(el(t) for t in ('Personnalisez-le', 'Continuer', 'Kairo', 'Noir', 'Grille')) else 'FAIL', seen())
    pick('Noir'); s1 = keep('c2_noir'); result('noir change', 'PASS' if top_px(s0, s1, int(H * .1), int(H * .4)) > 1 else 'FAIL', top_px(s0, s1, int(H * .1), int(H * .4)))
    result('grise', 'PASS' if el('Toujours sombre') and not d()(text='Clair').info['enabled'] else 'FAIL', seen())
    pick('Fond d’écran'); s2 = keep('c3_fond'); result('fond change', 'PASS' if top_px(s1, s2, int(H * .1), int(H * .4)) > 1 and el('Toujours sombre') is None else 'FAIL', '')
    pick('Sombre'); s3 = keep('c4_fond_sombre'); result('sombre change', 'PASS' if top_px(s2, s3, int(H * .1), int(H * .4)) > 1 else 'FAIL', '')
    pick('Liste'); keep('c5_liste'); pick('Pages'); keep('c6_pages'); pick('Kairo'); pick('Clair'); keep('c7_kairo_clair'); film('c8_glisse', ['Sombre', 'Noir']); time.sleep(3)
    before = looks(); result('rien avant continuer', 'PASS' if before.get('accent') in (None, 'appliance') else 'FAIL', before.get('accent'))
    pick('Fond d’écran'); pick('Liste'); pick('Continuer'); time.sleep(6); keep('d1_accueil'); l = looks()
    result('applique', 'PASS' if (l.get('accent'), l.get('nightMode'), l.get('drawerStyle')) == ('wallpaper', 'on', 'list') and el('Personnalisez-le') is None else 'FAIL', [l.get(k) for k in ('accent', 'nightMode', 'drawerStyle')])
    drawer(); keep('d2_tiroir'); back(); home()
    # le même menu, ensuite, depuis les paramètres
    sh("am start -n %s/.SettingsActivity --es page 'Backup'" % P); time.sleep(3); ok = tap_text('Démarrage rapide', 4); keep('s1_depuis_parametres'); result('depuis parametres', 'PASS' if ok and el('Personnalisez-le') and el('Continuer') else 'FAIL', seen())
    pick('Noir'); pick('Grille'); sh('settings put system accelerometer_rotation 0'); keep('s2_noir'); pick('Continuer'); time.sleep(6); l = looks(); result('noir applique', 'PASS' if l.get('accent') == 'amoled' and l.get('nightMode') == 'on' else 'FAIL', [l.get('accent'), l.get('nightMode')])
    drawer(); keep('d3_tiroir_noir'); back(); home()
    sh("am start -n %s/.SettingsActivity --es page 'Look & feel'" % P); time.sleep(3); ok = tap_text('Mode nuit', 0); keep('s3_apparence'); time.sleep(2); keep('s4_mode_nuit'); result('note mode nuit', 'PASS' if any('toujours sombre' in t.lower() for t in texts()) else 'FAIL', texts()[-14:]); back(); home()
    # avec le fond copié par Kairo, retour, rafale
    sh("am start -n %s/.SettingsActivity --es page 'Backup'" % P); time.sleep(3); tap_text('Démarrage rapide', 3); p = sh('pidof', P)
    for _ in range(4):
        for n in ('Kairo', 'Noir', 'Fond d’écran', 'Liste', 'Grille', 'Pages'): d()(text=n)[0].click()
    time.sleep(1); keep('s5_rafale'); back(3); keep('d4_retour'); result('rafale et retour', 'PASS' if sh('pidof', P) == p and el('Personnalisez-le') is None else 'FAIL', seen())
    if ARG == 'cover':
        sh('wm size 640x1280; wm density 240'); time.sleep(4); first(); time.sleep(3); pick('Commencer'); time.sleep(1.5); pick('Partir de zéro'); time.sleep(3); keep('c9_petit_ecran'); result('petit ecran', 'PASS' if el('Continuer') else 'FAIL', seen())
except Exception as ex:
    traceback.print_exc(); result('demarrage', 'ERROR', ex); keep('z_erreur'); log(seen())
dump_logs('demarrage')
