# An undo goes on in the time of its entry

**Task ID:** task_20261225_132100_time-after-undo
**Status:** `done`
**Started:** 2026-12-25 13:21
**Last updated:** 2026-12-25 13:42
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_123500_time-after-undo
**Contracts:** [SP_UND_02_06](../../docs/commands-undo.sp.md#SP_UND_02_06)

## Problem

- An undo or a redo set the time of the circuit to zero and kept its voltages and currents: every source with a waveform jumped to its phase at zero, and the circuit with it. Reproduced for seven sources (0.04 V to 7 V off). A refused agent edit does not touch the circuit and had no jump.
- An antenna read from a line without waveform fields was a constant source of 0 V: `amdetect.txt` was silent. A regression of this fork (the waveform classes).

## Decisions

- [SP_UND_02_06](../../docs/commands-undo.sp.md#SP_UND_02_06): the undo entry has the time, and `CircuitElm.getUnsavedState()` of each element: time origins after a change of the frequency, FM phases, positions in audio and data files, the voltage a script has set. They do not count in `sameContent`.
- The time is set before the load: scopes and sound recordings take their start from it.
- **A file and the clipboard do not get the time.** A file opens as a circuit at zero, as in the original program. A circuit saved in the middle of a period settles again.
- Not kept: the samples of a sound recording, curves of the scopes, the state of a stop trigger.
- `VoltageElm.setOnlyWaveform` for the five classes with one waveform.

## Progress

- [x] Specification, code
- [x] Live checks: `undo` (`timeRestored`, Ctrl+Z and Ctrl+Y), `state_after_load` (`undoTime`, 11 cases and noise)
- [x] `solver_corpus` strict, 328 examples: only `amdetect.txt` differs (recorded anew: its nets were 0 V), and `grid2.txt` as before
- [x] Review by a clean subagent: PASS, three optional findings (the shown speed after a redo, one step of a noise source at 0 V, a document), all fixed after it; commit
- Not checked: NW.js, the positions of audio and data inputs with a real file, unit tests (their code is not touched)

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 13:21 `main` — started; the defect reproduced
- 2026-12-25 13:42 `main` — review findings fixed, committed
