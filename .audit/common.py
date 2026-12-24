import json, os, re, time
from lib import *

def items(name=None):
    name = name or ('layout_inner' if os.environ.get('ARG') == 'inner' else 'layout')
    p = read_prefs(name)
    try: return json.loads(p['items'][1])
    except Exception: return []

def dock(): return [i for i in items() if i['page'] == -1]
def on_page(n): return [i for i in items() if i['page'] == n]
def short(i): return '%s@%d(%d,%d %dx%d)%s' % (i.get('label') or i['pkg'].split('.')[-1] or i['action'], i['page'], i['x'], i['y'], i['w'], i['h'], '[%s]' % ','.join(c['pkg'].split('.')[-1] for c in i['children']) if i['children'] else '')
def layout(): return ' '.join(short(i) for i in items())

def el(name, last=False):
    for q in (dict(text=name), dict(description=name), dict(textContains=name), dict(descriptionContains=name)):
        e = d()(**q)
        if e.exists:
            n = e.count
            if os.environ.get('ARG') == 'inner':  # leave out the system taskbar, which repeats app names
                h = d().window_size()[1]; ok = [i for i in range(n) if e[i].info['bounds']['top'] < h - 140]
                if ok: return e[ok[-1] if last else ok[0]]
                continue
            return e[n - 1] if last else e[0]
    return None

def pos(name, last=False, icon=True):
    e = el(name, last)
    if e is None: raise RuntimeError('not on screen: %s | %s' % (name, texts()[:25]))
    b = e.info['bounds']; return ((b['left'] + b['right']) // 2, (b['top'] + b['bottom']) // 2)

def tap(x, y, wait=1.8): sh('input tap %d %d' % (x, y)); time.sleep(wait)
def press(x, y, wait=1.8): sh('input swipe %d %d %d %d 900' % (x, y, x, y)); time.sleep(wait)
def lp(name, **kw): press(*pos(name, **kw))
def click(name, wait=1.8, **kw): tap(*pos(name, **kw), wait=wait)
def back(wait=1.2): sh('input keyevent BACK'); time.sleep(wait)
def drag(a, b, ms=1800, wait=3): sh('input draganddrop %d %d %d %d %d' % (a + b + (ms,))); time.sleep(wait)

def top():
    s = sh('dumpsys activity activities'); n = re.findall(r'(?:topResumedActivity|mResumedActivity)[:=] ?ActivityRecord\{\S+ \S+ (\S+)', s)
    return n[0] if n else '?'

def drawer():
    w, h = d().window_size(); d().swipe(w // 2, int(h * .6), w // 2, int(h * .2), .15); time.sleep(2.5)

def seen(n=40): return [t for t in texts() if len(t) < 70][:n]

SHOTS = []
def see(label):
    SHOTS.append((label, shot())); log('TEXTS', label, seen())

def scenario(ident, fn, state='base', boot=True):
    """fn returns (ok: bool|None, detail); None = observed, to judge on the pictures"""
    del SHOTS[:]
    try:
        load_state(state); adb('logcat', '-b', 'all', '-c')
        if boot:
            sh('cmd package set-home-activity %s/.MainActivity' % P); restart(6)
        ok, detail = fn()
        cr = crashes()
        result(ident, 'CRASH' if cr else ('OBSERVED' if ok is None else 'PASS' if ok else 'FAIL'), '%s %s' % (detail, cr[:10]))
    except Exception as e:
        result(ident, 'ERROR', '%s %s' % (type(e).__name__, str(e)[:400])); traceback.print_exc()
        try: see('error')
        except Exception: pass
    if SHOTS: sheet(ident, list(SHOTS), cols=6, width=240)
    sh('input keyevent WAKEUP; input keyevent 82; cmd statusbar collapse; input keyevent HOME')

def setup(size='cover'):
    prepare(size); build_apps(); install(); c = baseline()
    sh('settings put global auto_time 0')
    return c
