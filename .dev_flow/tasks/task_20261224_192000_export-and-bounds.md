# Images and prints cut the circuit

**Task ID:** task_20261224_192000_export-and-bounds
**Status:** `done`
**Started:** 2026-12-24 19:20
**Last updated:** 2026-12-24 19:41
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261224_093025_export-and-bounds
**Contracts:** [SP_IEU_02_07](../../docs/import-export-ui.sp.md#SP_IEU_02_07) · [SP_EDI_02_07](../../docs/canvas-editor.sp.md#SP_EDI_02_07)

## Goal

An exported, copied or printed image holds the whole circuit, also a very large one; a centred circuit is inside the window with its chips and labels.

## Decisions (resolved, delegated)

- The old margins stay and grow only where something comes closer to the edge than a cell: images that were whole keep their pixels (305 of the 336 examples compared are identical; the other 31 had something close to the edge, or a text whose end is found only by drawing it).
- The measure pass of the Agent API `render` is reused instead of upstream's boxes (`d79564a6`): it takes value labels too, and works before the first frame (`bbd8110b` solved that for one element only).
- Limit of 100 megapixels, below upstream's 250 (`66ecd628`): that needs 1 GB for the canvas alone. A side of at most 32767 px, not upstream's 16000: the review showed that Chromium draws longer ones, and long thin circuits would lose detail.
- The motor protection switch painted its lever outside its box; the box holds it now.

## Known limits

- The image of a circuit over the limit is less sharp: 9600 × 7300 circuit pixels give 1.2 image pixels for each.
- A print was checked as PDF of the headless browser, not on a printer.

## Progress

- [x] Reproduced on 7c6bb12: images of chips and long labels cut, an empty image of a very large circuit, a tall print on 7 to 9 pages
- [x] Code, contracts, live scenario `export_bounds`; survey of 176 element types in four directions: nothing at the edge
- [x] Review by a clean subagent: PASS; its remark (the limit of 16384 px a side was too low and its reason wrong) is fixed, the limits of the browser are measured, checked by the scenario; commit

**Next:** none

## Activity

- 2026-12-24 19:20 `main` — started
- 2026-12-24 19:41 `main` — review passed, committed
