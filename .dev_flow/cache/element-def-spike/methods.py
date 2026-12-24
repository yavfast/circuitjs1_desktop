"""Split element classes into methods and count lines per concern."""
import re, sys, os, json, collections
root = sys.argv[1]
SIM = {'stamp','doStep','startIteration','stepFinished','calculateCurrent','reset','setNodeVoltage','setNodeVoltageDirect','execute','nonLinear','getVoltageSourceCount','getInternalNodeCount','getConnection','hasGroundConnection','getCurrentIntoNode','setCurrent','setVoltageSource','getVoltageDiff','getPower','getPostCount','setNode','isWireEquivalent','isRemovableWire','getConnectedPost','setCurrentSource','limitStep','allocNodes','isDigitalChip','getConvergeLimit','stampNonLinear','getConnectionNodeCount','getConnectionNode','getBits','updateResistance','setupResistance'}
IO = {'dump','getDumpType','getDumpClass','undump','dumpModel','getIdPrefix','finalizeJsonImport','needsBits','defaultBitCount'}
def cat(name, cls):
    if name == cls: return 'ctor'
    if name in SIM or name.startswith(('stamp','calc','limit')): return 'sim'
    if name in IO or 'Json' in name or name.startswith(('dump','undump')): return 'io'
    if 'EditInfo' in name or 'EditValue' in name or name.startswith(('createEdit','getSlider','slider')): return 'edit'
    if name.startswith(('draw','layout','paint','setPoints','setBbox','drag','interp','getPost','setupPins','flip','get2ndPost','textLayout','setSize','getChipName','initShape','curvePts','adjust','move','isHoriz','isVert')): return 'draw'
    if name in ('getInfo','getScopeValue','getScopeUnits','getScopeText','canViewInScope','getScopeTextForScope','canShowValueInScope','canShowVceVsIc'): return 'info'
    return 'other'
sig = re.compile(r'^\s{4}(?:@\w+(?:\([^)]*\))?\s*)*(?:(?:public|protected|private|static|final|synchronized|abstract|native)\s+)*(?:<[^>]+>\s*)?(?:[\w.<>\[\], ?]+\s+)?(\w+)\s*\(([^;{}]*)\)\s*(?:throws [\w, .]+)?\s*\{', re.M)
res = {}
for f in sorted(os.listdir(root)):
    if not f.endswith('.java'): continue
    src = open(os.path.join(root, f), encoding='utf-8').read()
    cls = f[:-5]
    # strip comments, keep newlines
    s = re.sub(r'/\*.*?\*/', lambda m: '\n' * m.group(0).count('\n'), src, flags=re.S)
    s = re.sub(r'//[^\n]*', '', s)
    m = re.search(r'(?:class|interface)\s+' + cls + r'(?:<[^>]*>)?(?:\s+extends\s+([\w.]+))?(?:\s+implements\s+([\w., ]+))?', s)
    parent = m.group(1) if m else None
    impl = m.group(2) if m else None
    methods = []
    pos = 0
    for mm in sig.finditer(s):
        if mm.start() < pos: continue
        if mm.group(1) in ('if','for','while','switch','catch'): continue
        i = mm.end(); d = 1
        while i < len(s) and d:
            c = s[i]
            if c == '"':
                i += 1
                while s[i] != '"':
                    i += 2 if s[i] == '\\' else 1
            elif c == "'":
                i += 1
                while s[i] != "'":
                    i += 2 if s[i] == '\\' else 1
            elif c == '{': d += 1
            elif c == '}': d -= 1
            i += 1
        body = s[mm.start():i]
        n = sum(1 for l in body.split('\n') if l.strip())
        methods.append((mm.group(1), n, body))
        pos = i
    code = sum(1 for l in s.split('\n') if l.strip())
    res[cls] = dict(parent=parent, impl=impl, code=code, methods=methods, abstract=bool(re.search(r'abstract\s+class\s+' + cls, s)), src=s)
if __name__ == '__main__':
    tot = collections.Counter()
    for c, r in res.items():
        k = collections.Counter()
        for n, l, _ in r['methods']: k[cat(n, c)] += l
        k['fields'] = r['code'] - sum(k.values())
        r['k'] = k
        tot += k
    base = {'CircuitElm','BaseCircuitElm','ElmGeometry','ChipElm','CompositeElm','GraphicElm','GateElm','CircuitElm'}
    print('classes', len(res), 'code lines', sum(r['code'] for r in res.values()))
    print('all', dict(tot))
    t2 = collections.Counter()
    for c, r in res.items():
        if c not in base: t2 += r['k']
    s2 = sum(t2.values())
    print('without base', {k: (v, round(100 * v / s2)) for k, v in t2.most_common()})
    json.dump({c: dict(parent=r['parent'], impl=r['impl'], code=r['code'], abstract=r['abstract'], k=dict(r['k']), sim={n: l for n, l, _ in r['methods'] if cat(n, c) == 'sim'}) for c, r in res.items()}, open(sys.argv[2], 'w'), indent=1)
