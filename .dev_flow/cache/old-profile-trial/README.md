# Trial read of the old NW.js profile (2026-12-29)

The trial behind [SP_DSH DEC_01](../../../docs/desktop-shell.sp.md#SP_DSH_DEC_01), which closes C_DSH DEC_08: can the new shell read the page storage of the NW.js application directly?

## What is here

| File | What it does |
|------|--------------|
| `gt.mjs` | starts the NW.js application on a **copy** of a profile under a virtual display and records what its page sees in `localStorage`; with `fill` or `fill2` it first writes trial keys so that the store grows a large log, then a table file |
| `read_ls.py` | a reader written for the trial: the write-ahead log files of the store only |
| `lsread/` | a reader that uses a library for the store's format (`rusty-leveldb` 4.0.2); it opens a copy, never the source |
| `cmp.py` | compares a direct read with the page's own report |

## How it was run

    cp -a ~/.config/CircuitSimulator <scratch>/gt            # and remove its Singleton* links
    xvfb-run -a node gt.mjs <nw binary> <project>/target/site <scratch>/gt <scratch> fill
    xvfb-run -a node gt.mjs <nw binary> <project>/target/site <scratch>/gt <scratch> fill2
    cargo build --release --manifest-path lsread/Cargo.toml  # 30 s on the development machine
    lsread <a copy of gt/Default/Local Storage/leveldb> > lib.json

## Result

- Store: `<profile>/Default/Local Storage/leveldb`; an entry of the page is `_<origin>` + NUL + key, with key and value as a prefix byte (0 = UTF-16LE, 1 = Latin-1) and the string. Origin of the application: `chrome-extension://pgijdldanopkibmbacmkoonnhnemghoi` (NW.js 0.123.0, engine 160.0.8195.45).
- Three states, each equal to what the page reported: the profile as found (2 keys, a log only); 28 keys in a 3.3 MB log; 37 keys with a table file of 2.7 MB and a log of 1.5 MB, one key rewritten and one removed.
- The library reader took 0.03 s on the largest store; the digest of the source directory did not change.
- Not exercised: a profile of the packaged application, a store read while NW.js runs, an older NW.js.

The stores themselves are not kept: they hold the developer's open circuits and are several megabytes. `gt.mjs` makes them again from any profile copy.
