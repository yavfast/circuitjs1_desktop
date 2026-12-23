# Implementation Plan: Browser File Bridge  {#PL_FBR}

> **Code:** PL_FBR
> **Status:** completed
> **Created:** 2026-04-19
> **Updated:** 2026-12-23
>
> **Concept:** [C_FBR](./browser-file-bridge.concept.md)
> **Specification:** [SP_FBR](./browser-file-bridge.sp.md)
> **Depends on plans:** PL_IOF, PL_PLT, PL_DOC, PL_DIM
> **Used by plans:** PL_MEN, PL_EDI

## Goal

Adapt browser file-picker events into Java strings so "File → Open" and SRAM "Load Contents From File" flow into the io framework / element shuttles with minimal friction.

## Technology Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| Acquisition API | GWT `FileUpload` + JSNI `FileReader` | native browser path |
| Text encoding | `readAsText` UTF-8 | matches circuit dump format |
| Binary encoding | `readAsArrayBuffer` → ASCII decimal | reuses existing SRAM parser |
| DOM re-arm | `createNewLoadFile()` after each load | works around `<input type=file>` same-file ChangeEvent quirk |
| Error surfacing | `alert()` (LoadFile) / `Locale.LS` (SRAM) | pragmatic, inconsistent |

## Progress

- [x] Phase 1 — LoadFile class + DOM wiring
- [x] Phase 2 — LoadFile JSNI (doLoad + isSupported + doLoadCallback)
- [x] Phase 3 — LoadFile orchestrator (tab policy + undo reseed + focus + rebuild)
- [x] Phase 4 — SRAMLoadFile subclass + readAsArrayBuffer encoding
- [x] Phase 5 — Electron bridge hookup (electronOpenFileCallback → doLoadCallback)
- [x] Phase 6 — ImportFromDropbox cross-reference (owned by dialog-import concept)
- [x] Phase 7 — Save and Save As write to the file ([SP_FBR_02_05](./browser-file-bridge.sp.md#SP_FBR_02_05)); **Verify:** `tests/mcp/e2e.mjs` scenario `user_save` (passes 2026-12-23; the real native dialog, Windows and macOS are unverified)

## Backlog

- **Session restore does not notice skipped lines** (a session written by a newer version): the document stays linked — return when: a format change makes an older version skip lines.
- **The Save menu item** is enabled per session, not per document (`allowSave`): opening an example disables it for every tab; the toolbar button and Ctrl+S work — return when: the next change to the File menu.
- **Open refuses files of 128 000 bytes or more,** which Save can write — return when: a user meets it, or with the size caps below.
- **Opening an export dialog marks the document as saved** (`ActionManager`, `exportasurl` / `exportastext` / `exportasjson`), whether or not anything is copied or stored — return when: the next change to export or to the modified state.

From `.dev_flow/onboard/analysis/layer3__file-io-glue.md` §Issues:

- **Hard-coded size caps** duplicated and inconsistent (128 KB vs 100 KB).
- **`LoadFile.doLoad` error message not localised** — raw English `alert`.
- **`sLoadFile` single global** — latent race on async FileReader vs widget rebuild.
- **`SRAMElm.contentsOverride` cross-instance static shuttle** — relies on single-modal policy.
- **`LoadFile.doLoad` mixes five concerns** — candidate for move to ActionManager.
- **Duplicate text-acquisition code across paths** (LoadFile, Dropbox XHR).
- **SRAM encoding duplicated** (JSNI producer vs `SRAMElm.setChipEditValue` parser).
- **Dropbox callback divergence** — `allowSave(false)` and undo reseed inconsistent across channels (see dialog-import).
- **No progress feedback / abort path** on any channel.

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-12-23 | Phase 7: data-loss fix, Save did not write to the opened file (TD_20261223_153334_save-to-open-file). |
