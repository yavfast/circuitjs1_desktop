import re,sys,os,collections
src=sys.argv[1]
fac=open(sys.argv[2]).read()
types=collections.OrderedDict()
for n,c in re.findall(r'register\("([^"]+)",\s*(\w+)::new',fac): types.setdefault(c,[]).append(n)
txt={}
for f in os.listdir(src):
    if f.endswith('.java'): txt[f[:-5]]=re.sub(r'//[^\n]*','',re.sub(r'/\*.*?\*/','',open(os.path.join(src,f)).read(),flags=re.S))
def parent(c):
    m=re.search(r'class\s+'+c+r'\s+extends\s+([\w.]+)',txt.get(c,'')); return m.group(1) if m else None
def chain(c):
    r=[]
    while c and c in txt and c!='CircuitElm' and c!='BaseCircuitElm': r.append(c); c=parent(c)
    return r
print(len(types),'classes registered')
missing=[c for c in txt if re.search(r'class\s+'+c+r'\b',txt[c]) and c not in types]
print('unregistered:',' '.join(sorted(missing)))
rows=[]
for c in types:
    ch=chain(c); t='\n'.join(txt[x] for x in ch)
    g=[]
    if 'CompositeElm' in ch: g.append('COMP')
    if 'ChipElm' in ch: g.append('chip')
    if 'GateElm' in ch: g.append('gate')
    if 'GraphicElm' in ch: g.append('gfx')
    if re.search(r'boolean nonLinear\(\)\s*\{\s*return true',t): g.append('NL')
    elif 'boolean nonLinear' in t: g.append('nl?')
    if 'timeStep' in t: g.append('dt')
    if re.search(r'Diode\b',t) and 'new Diode(' in t: g.append('D')
    if 'new Inductor(' in t: g.append('L')
    if 'Expr' in t: g.append('expr')
    if re.search(r'\bnative\b|JavaScriptObject|AudioContext|JsArray|FileUpload|LoadFile',t): g.append('BROWSER')
    if re.search(r'onMouse|mouseUp|toggle\(',t): g.append('mouse')
    if 'andom' in t: g.append('rnd')
    if re.search(r'getInternalNodeCount',t): g.append('int')
    if 'void execute' in t: g.append('exec')
    if 'HasBuiltInSlider' in t or 'HasControlWidget' in t: g.append('widget')
    rows.append((c,'<'.join(ch[1:]),' '.join(g)))
for r in rows: print('%-24s %-22s %s'%r)
