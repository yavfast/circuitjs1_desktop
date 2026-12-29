import json, sys
direct = json.load(open(sys.argv[1])); gt = json.load(open(sys.argv[2]))
d = direct.get(gt['origin'], {}); g = gt['items']
missing = sorted(set(g) - set(d)); extra = sorted(set(d) - set(g)); diff = sorted(k for k in g if k in d and g[k] != d[k])
print('%s vs %s: page %d keys, direct %d keys, missing %d, extra %d, different %d -> %s' % (sys.argv[1], sys.argv[2], len(g), len(d), len(missing), len(extra), len(diff), 'EQUAL' if not (missing or extra or diff) else 'NOT EQUAL'))
for k in (missing + extra + diff)[:10]: print('   ', repr(k))
