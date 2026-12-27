"""The agent tools of the app from Python (standard library only): from app import *; connect(open("W/run/url").read().strip())
put() builds a circuit, measure() runs it over whole cycles, keep() saves it and measures the saved file."""
import base64, json, urllib.request
_s = {'url': None, 'id': None, 'n': 0}

def rpc(method, params=None):
    _s['n'] += 1; h = {'Content-Type': 'application/json', 'Accept': 'application/json, text/event-stream'}
    if _s['id']: h['Mcp-Session-Id'] = _s['id']
    body = json.dumps({'jsonrpc': '2.0', 'id': _s['n'], 'method': method, 'params': params or {}}).encode()
    r = urllib.request.urlopen(urllib.request.Request(_s['url'], body, h), timeout=150); _s['id'] = r.headers.get('Mcp-Session-Id') or _s['id']; t = r.read().decode()
    if t.startswith(('event', 'data')): t = [x[5:] for x in t.splitlines() if x.startswith('data:')][-1]
    a = json.loads(t)
    if 'error' in a: raise RuntimeError(a['error'])
    return a['result']

def connect(url):
    """url: the one app.sh start wrote. There is no default: port 7311 may be the app the developer works in."""
    _s.update(url=url, id=None); rpc('initialize', {'protocolVersion': '2025-03-26', 'capabilities': {}, 'clientInfo': {'name': 'local', 'version': '1'}})

def call(tool, **a):
    """The data of a tool's answer; an error names what the app found wrong."""
    r = rpc('tools/call', {'name': tool, 'arguments': a}); s = r.get('structuredContent')
    if s is None: return r
    if not s.get('ok'): raise RuntimeError(f"{tool}: {json.dumps(s.get('issues'), ensure_ascii=False)[:1500]}")
    return {**(s.get('data') or {}), 'issues': s.get('issues', [])}

def _doc(d): return d.get('doc') or d['document']['doc']

def put(title, circuit, wires=()):
    """circuit: AgentCircuit; wires: pairs ("R1.pin1", "C1.pin2") or ((x, y), "Q1.base"). Refuses a circuit with connection errors.
    The step is given to measure(), not here: the app ignores a wrong key of `simulation` in silence."""
    if set(circuit.get('simulation') or {}) - {'time_step', 'dc_on_reset'}: raise ValueError('simulation takes time_step and dc_on_reset; the step belongs to measure()')
    p = lambda e: e if isinstance(e, str) else {'x': e[0], 'y': e[1]}
    d = _doc(call('circuit_documents', action='create', title=title)); call('circuit_import', doc=d, circuit=circuit)
    if wires: call('circuit_edit', doc=d, edits=[{'op': 'wire', 'from': p(a), 'to': p(b)} for a, b in wires])
    check(d); return d

def check(d):
    bad = [i for i in call('circuit_connectivity', doc=d)['issues'] + call('circuit_layout', doc=d)['issues'] if i['severity'] != 'info']
    for i in bad: print(i['severity'], i['code'], i.get('elements'), i.get('message', '')[:120])
    if any(i['severity'] == 'error' for i in bad): raise RuntimeError('connections')

def nets(d): return {n['name']: n['posts'] for n in call('circuit_connectivity', doc=d)['nets']}

def measure(d, step, span, start, cycle, level, watch):
    """step, span, start: "20 ns" or seconds. watch: nets ("lamp"), posts ("Q1.base") or (element, quantity). Statistics over whole cycles of the net `cycle` through `level`."""
    call('circuit_sim', doc=d, action='configure', settings={'maxTimeStep': step})
    pr = [{'element': w[0], 'quantity': w[1], 'name': '.'.join(w)} if isinstance(w, tuple) else {'post' if '.' in w else 'net': w, 'name': w} for w in watch]
    if cycle not in [p['name'] for p in pr]: pr.append({'net': cycle, 'name': cycle})
    r = call('circuit_run', doc=d, span=span, recordFrom=start, reset=True, budgetMs=110000, maxPoints=0, probes=pr, cycles={'probe': cycle, 'level': level})
    dt = call('circuit_get', doc=d, limit=1)['simulation'].get('time_step')
    c = r.get('cycles') or {}; s = {p['name']: p['stats'] for p in r['probes']}
    print(f"{r['reason']}, {c.get('count', 0)} cycles, {1e-3 / c['period']:.4g} kHz" if c.get('period') else f"{r['reason']}, NO whole cycles", [i['code'] for i in r['issues']], 'step', dt)
    if c.get('period') and r.get('steps') and r['steps'] * c['period'] / (r['tEnd'] - r['tStart']) < 100: print('  WARNING: under 100 steps in a cycle')
    for n, v in s.items(): print(f"  {n:12} {v['min']:.4g} .. {v['max']:.4g}  mean {v['mean']:.4g}  rms {v['rms']:.4g}")
    return c, s

def picture(d, path):
    for c in rpc('tools/call', {'name': 'circuit_render', 'arguments': {'doc': d, 'scale': 2}})['content']:
        if c['type'] == 'image': open(path, 'wb').write(base64.b64decode(c['data'])); return
    raise RuntimeError('no picture')

def open_file(path): return _doc(call('circuit_file', action='open', path=path))

def parts(d):
    """All elements but wires, page by page, with pins, nets and properties."""
    o, n = [], 0
    while n is not None:
        r = call('circuit_get', doc=d, detail='full', offset=n, limit=200); o += r['elements']; n = r.get('nextOffset')
    return [e for e in o if e['type'] != 'Wire']

def find(d, kind, net=None, **props):
    """Ids by type, property and net: a text file does not keep the ids. find(k, 'Resistor', resistance='27 Ohm'), find(k, 'Diode', net='out')"""
    same = lambda have, want: want in (str(have), str(have).split()[0] if ' ' not in want and str(have) else None)
    return [e['id'] for e in parts(d) if e['type'] == kind and (net is None or net in [p.get('net') for p in e['posts']]) and all(same(e['properties'].get(k, ''), v) for k, v in props.items())]

def keep(d, base):
    """Saves base.txt and base.png (absolute path) and opens the saved file: measure that one."""
    call('circuit_file', doc=d, action='save', path=base + '.txt'); picture(d, base + '.png'); return open_file(base + '.txt')
