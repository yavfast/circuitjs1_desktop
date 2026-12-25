# An element whose subcircuit definition is missing is lost on opening

**Task ID:** task_20261225_101200_missing-subcircuit
**Status:** `done`
**Started:** 2026-12-25 10:12
**Last updated:** 2026-12-25 10:29
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261224_101500_missing-subcircuit-model (upstream `10df8473`)
**Contracts:** [SP_ELB_02_06](../../docs/element-base.sp.md#SP_ELB_02_06) "Missing definition", [SP_NET_02_04](../../docs/netlist-graph.sp.md#SP_NET_02_04), [SP_AGA_03_03](../../docs/agent-api.sp.md#SP_AGA_03_03)

## Goal

Opening a circuit never drops an element because the definition of its subcircuit is not there, and saving it loses nothing.

## Cause

`CustomCompositeElm.updateModels` returned without a model and `setPoints` read `model.sizeX`: the line failed. The same happened to a whole outer subcircuit when an inner definition was missing, and to a complete file whose definition line follows the element. From JSON the element silently became the "default" subcircuit.

## Decisions (resolved, delegated)

- **Kept without pins**, as upstream does: the line does not say where the pins are.
- **The settings of the parts are kept as text** and used when the definition appears; upstream drops them.
- **JSON keeps no settings of the parts** of such an instance: they are not known as properties. Accepted limit.
- **Inside another subcircuit** it gets the pins the outer definition connects, so the rest of that subcircuit works.
- **XML of Falstad 4.0+** is unchanged: an instance without its definition is left out and named ([SP_IOF_02_07](../../docs/io-framework.sp.md#SP_IOF_02_07)).
- **Save still asks** for such a file ([SP_FBR_02_05](../../docs/browser-file-bridge.sp.md#SP_FBR_02_05)).

## Progress

- [x] Specification
- [x] Code
- [x] Live: `subcircuit_inner` (missing*), neighbours
- [x] Review by a clean subagent: round 1 FAIL (3 must-fix: a second choice in the dialog, lines without the escape flag, an inner definition that comes last), round 2 FAIL (1 must-fix: a nested instance under another name through JSON; 2 optional), all fixed as proposed and covered by checks or by the reviewer's probes; no third round; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 10:12 `main` — started; the loss reproduced
- 2026-12-25 10:29 `main` — review findings fixed, committed
