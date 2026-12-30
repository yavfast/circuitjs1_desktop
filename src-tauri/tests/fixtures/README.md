# Old stores of the NW.js application

Fixtures of the reader of the old profile (`src/profile/old_store.rs`, [SP_DSH_02_08](../../../docs/desktop-shell.sp.md#SP_DSH_02_08)). Each directory is the page store (`<profile>/Default/Local Storage/leveldb`) as the NW.js application wrote it on a new scratch profile; the `.json` file beside it is what the application's page saw in `localStorage` at that moment. The test `the_stores_the_old_application_wrote_read_as_its_page_saw_them` reads each store through a copy and compares.

| Store | What it holds |
|-------|---------------|
| `old-store-log` | a log only: strings of each stored form — Latin-1, UTF-16, a character outside the first plane, an empty value, a key outside ASCII |
| `old-store-rewritten` | the log after a second run: larger values, a rewritten key, a removed key |
| `old-store-table` | table files: more text than the store's write buffer went from the log into a table, then the filler was removed, one key of the table rewritten and one removed |

The keys are synthetic, and those the page writes by itself at its start come from a new profile: no data of a user is here. The store's lock file and text logs are not kept; the reader does not need them. The `<number>.log` files are the store's write-ahead logs — data of the store, in two of the three all of it — and are tracked on purpose, by an exception in `.gitignore`.

To make them again an NW.js runtime and a folder of the application as NW.js ran it are needed (a release of the project up to 1.3.2); the repository holds neither:

    NW_BIN=<the nw program> NW_SITE=<its application folder> env -u WAYLAND_DISPLAY xvfb-run -a node src-tauri/tests/fixtures/make-old-stores.mjs <scratch dir>

The script fails when the third store has no table file or the three pass 500 000 bytes together. The old profile that does not fit the new store is no fixture: the shell layer (`tests/shell/harness.mjs`, scenario `profile`) writes it at its start with `examples/write_old_store.rs`.
