from common import *
prepare('cover'); install(); log(adb('install', '-r', 'essais.apk', timeout=300)); start(8)
data = read_prefs('data'); data['welcome'] = ('boolean', 'false'); kill(); write_prefs('data', data); start(8)
for n in ('homestate', 'pages', 'touch', 'gestures'):
    r = sh('am instrument -w -e check %s %s.test/%s.DeviceCheck' % (n, P, P), timeout=900)
    log(n, r[-6000:]); result(n, 'FAIL' if 'FAILED' in r or 'ERROR' in r or 'TIMEOUT' in r or 'crashed' in r else 'PASS', [l for l in r.splitlines() if 'FAIL' in l or 'ERROR' in l][:12]); start(5)
dump_logs('checks')
