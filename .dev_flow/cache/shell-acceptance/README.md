# Acceptance runs of the Tauri shell on the packaged program (2026-12-30)

The part of the acceptance list A1–A8 ([SP_DSH_05_03](../../../docs/desktop-shell.sp.md#SP_DSH_05_03)) that runs without the developer, on the program unpacked from `out/linux-x64-core/circuitjs1-desktop-1.3.2-linux-x64.tar.gz` (the same bytes as the release build), on a virtual display. The results are in the plan, [Phase 11](../../../docs/desktop-shell.plan.md#PL_DSH_P11).

| File | What it is |
|------|------------|
| `a6.mjs` | A6: starts the packaged NW.js application (`out/linux-x64/`) on a scratch home, opens circuits through its MCP endpoint, ends it; starts the packaged core on the same home and compares every key of the old store (read by `../old-profile-trial/read_ls.py`) and the open circuits; digests the old profile before and after; starts the NW.js application again |
| `result-a6.json` | its checks, the keys of the old store, the outcome of the move, the keys of the new store (`newKeys`), the old keys whose value differs in it (`differs`: none), the processes left (`left`), the circuits before and after |
| `result-a3-core.txt`, `result-a3-nwjs.txt` | A3: the rows of `tests/mcp/e2e.mjs` against the packaged core and against NW.js, same day |
| `result-hidden.json` | A8: the checks of the scenario `hidden` of that run with its measured times (three agent runs shown, three hidden) and timer ticks |
| `result-layer.txt` | A2, A4, A8: `tests/shell/harness.mjs engine window hidden close question starts files links profile` against the packaged core |
| `result-offline.txt` | A7: `harness.mjs engine window files starts` in a namespace with no network |

## How they were run

    B=<unpacked archive>/bin/circuitjs1-desktop
    MCP_SHELL=core CORE_BIN=$B node tests/mcp/e2e.mjs            # A3, then the same without the two variables
    CORE_BIN=$B node tests/shell/harness.mjs engine window hidden close question starts files links profile
    CORE_BIN=$B node a6.mjs <project> "<project>/out/linux-x64/CircuitJS1 Desktop Mod" <scratch>/a6
    CORE_BIN=$B unshare -rn sh -c 'ip link set lo up && exec unshare -U --map-user=<uid> --map-group=<gid> node tests/shell/harness.mjs engine window files starts'

- A7, sizes of the packages measured: `circuitjs1-desktop-1.3.2-1.x86_64.rpm` 6365281 bytes, `circuitjs1-desktop-1.3.2-linux-x64.tar.gz` 6127552 bytes, `circuitjs1-desktop_1.3.2_amd64.deb` 6359912 bytes.
- A3: the NW.js run used the SDK flavour of `node_modules/nw` (the suite needs its debugging port), not the package of `out/linux-x64/`. Of the 8 rows not selected, 3 are bridge rows (the slow CLI row and two rows of Claude Code over stdio).
- A3, the one row whose measured note differs by shell beyond timings: `circuit_get` on `alu74181` returns 59362 characters from the core and 59341 from NW.js, the same in every run since Phase 8. The two texts were compared element by element: 35 of 250 elements differ, all of type `Text`, each only in the `end` point — the width of a text as the page engine measures it with its font.
- `a6.mjs` deletes its third argument (the work directory) before it starts; it refuses a directory that exists and was not made by it.
- The scenario `program` is not run against a release program: it needs the engine-version variable only a debug build reads.
- The packaged NW.js application is the "normal" flavour, with no debugging port: `a6.mjs` drives it through its MCP endpoint, so the profile holds what the application writes by itself and the circuits an agent opened — no setting changed by hand and no stored model.
- `unshare -rn` gives a network namespace with loopback only (no route); the second `unshare` maps the user back, since a page engine does not run as root.
