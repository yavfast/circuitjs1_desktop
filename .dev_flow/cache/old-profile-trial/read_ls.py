#!/usr/bin/env python3
"""Trial reader of a Chromium Local Storage LevelDB: write-ahead log files only.

Usage: read_ls.py <leveldb dir>  -> JSON {origin: {key: value}} on stdout, notes on stderr.
Table files (*.ldb) are reported, not read: the full reader is the library of the second trial.
"""
import glob
import json
import os
import struct
import sys

BLOCK = 32768


def log_records(path):
    data = open(path, 'rb').read()
    recs, buf, pos = [], b'', 0
    while pos + 7 <= len(data):
        left = BLOCK - pos % BLOCK
        if left < 7:
            pos += left
            continue
        _crc, length, typ = struct.unpack('<IHB', data[pos:pos + 7])
        if typ == 0 and length == 0:
            pos += left
            continue
        payload = data[pos + 7:pos + 7 + length]
        pos += 7 + length
        if typ == 1:
            recs.append(payload)
        elif typ == 2:
            buf = payload
        elif typ == 3:
            buf += payload
        elif typ == 4:
            recs.append(buf + payload)
            buf = b''
    return recs


def varint(b, i):
    r = s = 0
    while True:
        c = b[i]
        i += 1
        r |= (c & 0x7F) << s
        s += 7
        if not c & 0x80:
            return r, i


def apply(recs, db):
    for r in recs:
        _seq, count = struct.unpack('<QI', r[:12])
        i = 12
        for _ in range(count):
            t = r[i]
            i += 1
            kl, i = varint(r, i)
            k = r[i:i + kl]
            i += kl
            if t == 1:
                vl, i = varint(r, i)
                db[k] = r[i:i + vl]
                i += vl
            else:
                db.pop(k, None)


def text(b):
    """A stored string: first byte 0 = UTF-16LE, 1 = Latin-1."""
    if not b:
        return ''
    if b[0] == 0:
        return b[1:].decode('utf-16-le')
    if b[0] == 1:
        return b[1:].decode('latin-1')
    raise ValueError('unknown string prefix %d' % b[0])


def main():
    d = sys.argv[1]
    tables = sorted(glob.glob(os.path.join(d, '*.ldb')) + glob.glob(os.path.join(d, '*.sst')))
    logs = sorted(glob.glob(os.path.join(d, '*.log')))
    print('logs: %s; tables: %s' % ([os.path.basename(p) for p in logs], [os.path.basename(p) for p in tables]), file=sys.stderr)
    db = {}
    for p in logs:
        apply(log_records(p), db)
    out, other = {}, []
    for k, v in db.items():
        if k.startswith(b'_') and b'\x00' in k:
            origin, key = k[1:].split(b'\x00', 1)
            out.setdefault(origin.decode('latin-1'), {})[text(key)] = text(v)
        else:
            other.append(k.decode('latin-1'))
    print('other keys: %s' % other, file=sys.stderr)
    json.dump(out, sys.stdout, ensure_ascii=False, sort_keys=True, indent=1)


main()
