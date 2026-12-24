# Task: flipping and dragging draw some elements wrong

**ID:** task_20261224_175200_flip-geometry
**Status:** `done`
**Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
**Source:** [TD_20261224_093025_flip-geometry](../todos/upstream-fixes.md)
**Specs:** [SP_EDI_02_06](../../docs/canvas-editor.sp.md#SP_EDI_02_06), [SP_ESW_02_01](../../docs/elements-switches.sp.md#SP_ESW_02_01), [SP_EMG_03_01](../../docs/elements-magnetics-transmission.sp.md#SP_EMG_03_01)
**Last updated:** 2026-12-24 18:31

## Goal

A mirrored circuit keeps its connections; files made before keep their look.

## Decisions (resolved, delegated)

- Every element type was mirrored in four directions and compared with the mirror image. Beside the rows of the record this found: cross switch, DPDT with more than two poles, SPDT with an even number of throws above two or a centre position, MBB switch, Darlington pair, real op-amp, custom transformer. All are the same defect, so all are taken.
- The JFET gets a flag of its own (128): older versions set 8 in files and ignored it.
- The positions of the pins were compared with a build of the version this project was forked from (943b76fa), 232 kinds of lines in five directions: only the custom transformer differed (drawn on the other side since 2025-12-18, narrower gaps since then). Its lines are recognised by their missing last fields.
- `agent_axis`: the optocoupler joins the list of axis-bound types; it works since task_20261224_161000_element-defects.

- After the first review: JSON keeps a throw position above 1 (`position`); it was lost before for every switch with more than two positions, and a mirrored MBB switch would have come back shorted. A custom transformer keeps its sides when it is resized after a flip.

## Seen, not changed

- Flip XY of a DPDT or cross switch alone, repeated: it moves by 3 cells each time (6 with three poles); connections in a circuit are right.
- The agent's warning for `position` set on a closed switch names 1 as the present value; the key counts for the state `open` only.
- An SCR of an old file (without `FLAG_GATE_FIX`) whose drawn length is not a multiple of the grid: its gate may land one grid cell off after a flip.
- An SRAM text line with fields missing (a damaged file) can hang the load.

## Progress

- [x] Reproduced: 14 kinds of elements lose or swap connections after a flip
- [x] Contract, code, scenario `mirrored_parts`
- [x] Review by a clean subagent: FAIL (the position of a mirrored MBB switch in JSON, names over the label of a subcircuit, a lone switch walks), then PASS; its two last remarks are recorded below; commit

**Next:** none

## Activity

- 2026-12-24 17:52 `main` — started
- 2026-12-24 18:31 `main` — review passed, committed
