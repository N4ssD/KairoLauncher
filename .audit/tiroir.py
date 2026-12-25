from common import *
ARG = os.environ.get('ARG') or 'cover'
def keep(n, w=440): i = shot(); emit(n, i, width=w, quality=78); return i
def setlook(**k):
    kill(); p = read_prefs('looks')
    for a, v in k.items():
        if v is None: p.pop(a, None)
        else: p[a] = ('string', v)
    write_prefs('looks', p); kill()
c = setup(ARG)
def scrolls(name):
    w, h = d().window_size(); pairs = []
    for k in range(4):
        # lent, sans élan : la liste s'arrête à mi-rangée
        sh('input swipe %d %d %d %d 1500' % (w // 2, int(h * .62), w // 2, int(h * .62) - int(h * (.05 + .035 * k)))); time.sleep(1.6)
        pairs.append((str(k), shot()))
    sheet(name, pairs, cols=4, width=330); return pairs[-1][1]
try:
    load_state('base'); sh('settings put global animator_duration_scale 1'); adb('logcat', '-b', 'all', '-c')
    for mode in ('no', 'yes'):
        for bar in ('top', 'bottom'):
            sh('cmd uimode night %s' % mode); setlook(drawerSearch=bar, drawerRows='3', drawerCols='3'); start(6); h0 = shot(); drawer(); n = '%s_%s' % ('clair' if mode == 'no' else 'sombre', bar)
            a = scrolls(n); emit(n + '_grand', a, width=900, quality=82)
            log('ETAT', n, {k: v[1] for k, v in read_prefs('looks').items() if k.startswith('drawer')}, seen(30))
            # fermeture : rien ne reste sur l'accueil
            sh('settings put global animator_duration_scale 5'); sh('input keyevent BACK'); k = [(str(j), shot()) for j in range(6)]; sheet(n + '_ferme', k, cols=6, width=200); sh('settings put global animator_duration_scale 1'); time.sleep(5)
            z = shot(); x = diff(h0, z); result('accueil net ' + n, 'PASS' if x < 1.5 else 'FAIL', x)
            if x >= 1.5: emit(n + '_apres', z, width=440)
    sh("am start -n %s/.SettingsActivity" % P); time.sleep(5); scrolls('parametres')
    result('plantages', 'FAIL' if crashes() else 'PASS', crashes()[:8])
except Exception as ex:
    traceback.print_exc(); result('tiroir', 'ERROR', ex); keep('z_erreur'); log(seen())
dump_logs('tiroir')
