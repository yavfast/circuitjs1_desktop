# The mouse wheel acts on the wrong thing

**Task ID:** task_20261224_185500_wheel-and-zoom
**Status:** `done`
**Started:** 2026-12-24 18:55
**Last updated:** 2026-12-24 19:18
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261224_093025_wheel-and-zoom
**Contracts:** [SP_EDI_02_07](../../docs/canvas-editor.sp.md#SP_EDI_02_07) · [SP_UND_02_05](../../docs/commands-undo.sp.md#SP_UND_02_05)

## Goal

The wheel acts on what is under the cursor; a zoom does not make the view jump or creep; Ctrl+Z does not change the zoom.

## Decisions (resolved, delegated)

- Undo and redo keep the view, except for steps that changed only the view and for the replacement of the circuit. Taking upstream's change as it is would have made the undo of a pan and of Center Circuit empty.
- Zoom by a ratio and a lower limit for large circuits, as upstream `64f183b9`.
- Found on the way: GWT tells only the direction of the wheel (in the original program too), while all code counts 3 for a notch. The wheel over a slider did nothing, a scope needed six notches, a zoom was three times slower than meant. `CirSim.wheelUnits` reads the amount.
- After the first review: an edit after a pan has an entry of its own (a cancelled dialog used up the pan); a paste into an empty circuit restores the view it changed; the entry before a load has the view the user left.

## Known limits

- A paste into an empty circuit right after its pan is undone together with the pan. View commands alternating with commands that change nothing fill the history two entries a pair.
- Undo of a pan also takes back a zoom made after it.
- A touchpad and a high-resolution wheel were tried with made-up events only.
- After the undo of an edit outside the window the change is not visible at once.

## Progress

- [x] Reproduced on 2bdc89d: 12 of the 18 checks of the live scenario `wheel_zoom` fail
- [x] Code, contracts, scenario; nine neighbouring scenarios pass
- [x] Review by a clean subagent: FAIL (a cancelled dialog used up the pan, a paste into an empty circuit kept its view, an outdated view after a load), then PASS; its two low remarks are recorded above; commit

**Next:** none

## Activity

- 2026-12-24 18:55 `main` — started
- 2026-12-24 19:18 `main` — review passed, committed
