import base64, io, os, re, subprocess, sys, time, traceback, xml.etree.ElementTree as ET
from PIL import Image, ImageChops, ImageDraw
import uiautomator2 as u2
P = 'com.n4ssd.kairolauncher'
PREFS = '/data/data/%s/shared_prefs' % P
OUT = os.environ.get('OUT', 'out'); os.makedirs(OUT, exist_ok=True)
SIZES = {'cover': ('1248x1972', 420), 'inner': ('1968x2184', 420), 'small': ('640x1280', 240)}

def sh(*a, timeout=60):
    try:
        return subprocess.run(['adb', 'shell'] + list(a), capture_output=True, text=True, timeout=timeout, errors='replace').stdout
    except subprocess.TimeoutExpired:
        return 'TIMEOUT'

def adb(*a, timeout=120):
    return subprocess.run(['adb'] + list(a), capture_output=True, text=True, timeout=timeout, errors='replace').stdout

def log(*a):
    print(*a, flush=True)

def result(ident, status, detail=''):
    log('RESULT|%s|%s|%s' % (ident, status, str(detail).replace('\n', ' ')[:600]))

def wait_boot():
    adb('wait-for-device', timeout=600)
    for _ in range(180):
        if sh('getprop', 'sys.boot_completed').strip() == '1': break
        time.sleep(2)
    time.sleep(25)

def prepare(size='cover', french=True):
    adb('root'); time.sleep(4); wait_boot()
    if french:
        sh('setprop persist.sys.locale fr-FR; setprop ctl.restart zygote'); time.sleep(15)
        for _ in range(120):
            if 'package:' in sh('pm path android'): break
            time.sleep(3)
        time.sleep(40)
    sh('settings put secure user_setup_complete 1')
    sh('settings put global stay_on_while_plugged_in 7'); sh('svc power stayon true')
    sh('wm size %s' % SIZES[size][0]); sh('wm density %d' % SIZES[size][1])
    sh('input keyevent 82'); time.sleep(3)

def install(apk='KairoLauncher.apk'):
    log(adb('install', '-r', apk, timeout=300))
    sh('cmd package set-home-activity %s/.MainActivity' % P)

_d = None
def d():
    global _d
    if _d is None:
        _d = u2.connect(); _d.settings['wait_timeout'] = 4
    return _d

def home(wait=2.5):
    sh('input keyevent HOME'); time.sleep(wait)

def start(wait=6):
    sh('am start -W -a android.intent.action.MAIN -c android.intent.category.HOME'); time.sleep(wait)

def kill():
    sh('am force-stop %s' % P); time.sleep(1.5)

def restart(wait=6):
    kill(); start(wait)

def shot():
    for _ in range(3):
        raw = subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout
        try: return Image.open(io.BytesIO(raw)).convert('RGB')
        except Exception: time.sleep(2)
    raise RuntimeError('screencap')

def changed(a, b, top=110):
    x = ImageChops.difference(a.crop((0, top, a.width, a.height)), b.crop((0, top, b.width, b.height))).convert('L')
    return x.point(lambda v: 255 if v > 18 else 0)

def diff(a, b, top=110, mask=None):
    """percentage of pixels that differ; status bar left out; [mask]: pixels that move on their own"""
    if a.size != b.size: return 100.0
    x = changed(a, b, top)
    if mask is not None and mask.size == x.size: x = ImageChops.subtract(x, mask)
    return round(100.0 * x.histogram()[255] / (x.width * x.height), 3)

def emit(name, img, width=300, quality=60):
    if img.width > width: img = img.resize((width, img.height * width // img.width))
    b = io.BytesIO(); img.save(b, 'JPEG', quality=quality); t = base64.b64encode(b.getvalue()).decode()
    for i in range(0, len(t), 3500): log('IMG|%s|%s' % (name, t[i:i + 3500]))

def sheet(name, pairs, cols=4, width=270):
    if not pairs: return
    ims = [(n, i.resize((width, i.height * width // i.width))) for n, i in pairs]
    h = max(i.height for _, i in ims)
    out = Image.new('RGB', ((width + 8) * cols, (h + 18) * ((len(ims) + cols - 1) // cols)), 'white'); dr = ImageDraw.Draw(out)
    for k, (n, i) in enumerate(ims):
        x, y = (k % cols) * (width + 8), (k // cols) * (h + 18)
        dr.text((x + 3, y + 3), n[:44], fill='black'); out.paste(i, (x, y + 18))
    emit(name, out, width=out.width, quality=58)

def snap(name):
    i = shot(); emit(name, i); return i

# ---- preferences (the launcher's own test data in the emulator) ----
def prefs_names():
    return [n for n in sh('ls %s' % PREFS).split() if n.endswith('.xml')]

def read_prefs(name):
    s = sh('cat %s/%s.xml' % (PREFS, name))
    out = {}
    if not s.strip().startswith('<?xml'): return out
    for e in ET.fromstring(s.encode()):
        k = e.get('name')
        if e.tag == 'string': out[k] = ('string', e.text or '')
        elif e.tag == 'set': out[k] = ('set', [c.text or '' for c in e])
        else: out[k] = (e.tag, e.get('value'))
    return out

def write_prefs(name, values):
    root = ET.Element('map')
    for k, (t, v) in values.items():
        e = ET.SubElement(root, t, name=k)
        if t == 'string': e.text = v
        elif t == 'set':
            for x in v: ET.SubElement(e, 'string').text = x
        else: e.set('value', str(v))
    with open('/tmp/p.xml', 'wb') as f: f.write(ET.tostring(root, encoding='utf-8', xml_declaration=True))
    uid = sh('stat -c %%u /data/data/%s' % P).strip()
    adb('push', '/tmp/p.xml', '%s/%s.xml' % (PREFS, name))
    sh('chown %s:%s %s/%s.xml; chmod 660 %s/%s.xml; restorecon %s/%s.xml' % (uid, uid, PREFS, name, PREFS, name, PREFS, name))

def save_state(tag):
    sh('rm -rf /data/local/tmp/st_%s; cp -a /data/data/%s /data/local/tmp/st_%s' % (tag, P, tag))

def load_state(tag):
    kill()
    sh('rm -rf /data/data/%s/shared_prefs /data/data/%s/files; cp -a /data/local/tmp/st_%s/. /data/data/%s/' % (P, P, tag, P))
    sh('restorecon -R /data/data/%s' % P)

def texts():
    x = ET.fromstring(d().dump_hierarchy().encode())
    out = []
    for n in x.iter('node'):
        t = n.get('text') or n.get('content-desc')
        if t: out.append(t)
    return out

def tap_text(t, wait=1.5, scroll=True, exact=True):
    q = dict(text=t) if exact else dict(textContains=t)
    el = d()(**q)
    if not el.exists and not exact: el = d()(descriptionContains=t)
    if not el.exists and exact: el = d()(description=t)
    if not el.exists and scroll:
        w, h = d().window_size()
        for _ in range(9):
            d().swipe(w // 2, int(h * .72), w // 2, int(h * .35), 0.25); time.sleep(.6)
            el = d()(**q)
            if el.exists: break
    if not el.exists: return False
    el.click(); time.sleep(wait); return True

def crashes():
    s = adb('logcat', '-d', '-b', 'crash', timeout=60)
    s += adb('logcat', '-d', '-s', 'AndroidRuntime:E', 'ActivityManager:E', timeout=60)
    ls = s.splitlines(); out = []
    for i, l in enumerate(ls):
        if ('ANR in ' + P) in l: out.append(l)
        elif 'FATAL EXCEPTION' in l and any(('Process: ' + P) in x for x in ls[i:i + 3]): out += ls[i:i + 14]
    return out

def dump_logs(tag):
    s = adb('logcat', '-d', '-v', 'brief', timeout=120)
    pid = re.compile(r'kairo|FATAL|ANR in|AndroidRuntime|StrictMode', re.I)
    keep = [l for l in s.splitlines() if pid.search(l) and l[:1] in 'EWF']
    seen = {}
    for l in keep:
        key = re.sub(r'\(\s*\d+\)|\d+', '', l)
        seen.setdefault(key, [0, l]); seen[key][0] += 1
    for c, l in list(seen.values())[:150]: log('LOG|%s|x%d|%s' % (tag, c, l[:300]))
    cr = crashes()
    result('crash-' + tag, 'FAIL' if cr else 'PASS', cr[:12])

def guard(ident, fn):
    try: fn()
    except Exception as e:
        result(ident, 'ERROR', '%s %s' % (type(e).__name__, str(e)[:300])); traceback.print_exc()
        try: snap('err_' + ident)
        except Exception: pass

# ---- common baseline ----
def components():
    out = {}
    for l in sh('cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER').split():
        if '/' in l:
            p, c = l.split('/', 1)
            out.setdefault(p, p + c if c.startswith('.') else c)
    return out

def item(page, x, y, pkg='', cls='', w=1, h=1, action='', folder=False, label='', children=None):
    return {"page": page, "x": x, "y": y, "w": w, "h": h, "pkg": pkg, "cls": cls, "widgetId": -1, "user": 0, "shortcutId": "", "action": action,
            "folder": folder, "label": label, "icon": "", "swipe": "", "swipeDown": "", "nightIcon": "", "pad": -1, "tint": "", "children": children or []}

def build_apps():
    subprocess.run(['bash', '.audit/apps/build.sh'], check=True, timeout=600)
    for a in ['banc', 'icons']:
        log(adb('install', '-r', '-g', '.audit/apps/w/%s.apk' % a, timeout=300).strip())

CLOCK = '122310102026.00'

def baseline(sub=1):
    """A home worth testing: two pages, apps, a folder, the clock, a dock of five."""
    import json
    start(8); kill()
    c = components()
    def app(page, x, y, p, w=None):
        return item(page, x * sub, y * sub, p, c.get(p, ''), w=sub, h=sub)
    dock = [app(-1, i, 0, p) for i, p in enumerate(['com.google.android.dialer', 'com.google.android.apps.messaging', 'com.android.chrome', 'com.android.camera2', 'com.android.settings']) if p in c]
    kids = [item(0, 0, 0, p, c[p]) for p in ['com.google.android.apps.maps', 'com.google.android.apps.docs', 'com.google.android.calendar', 'com.google.android.documentsui', 'com.google.android.deskclock', 'com.google.android.contacts'] if p in c]
    items = dock + [item(0, 0, 0, action='clock', w=4 * sub, h=sub),
                    app(0, 0, 2, 'com.google.android.gm'), app(0, 1, 2, 'com.google.android.apps.photos'),
                    item(0, 2 * sub, 2 * sub, folder=True, label='Travail', children=kids, w=sub, h=sub),
                    app(0, 3, 2, 'test.kairo.banc') if 'test.kairo.banc' in c else app(0, 3, 2, 'com.google.android.youtube'),
                    app(1, 0, 0, 'com.google.android.youtube'), app(1, 1, 1, 'com.google.android.apps.youtube.music')]
    for n in ['layout', 'layout_inner']:
        write_prefs(n, {'sub': ('string', str(sub)), 'defaultPage': ('string', '0'), 'pages': ('string', '2'), 'version': ('string', '3'), 'items': ('string', json.dumps(items))})
    data = read_prefs('data'); data['welcome'] = ('boolean', 'false'); write_prefs('data', data)
    save_state('base')
    return c
