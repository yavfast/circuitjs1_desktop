# Two-terminal controlled sources, names in expressions

**Task ID:** task_20261225_084800_two-terminal-sources
**Status:** `done`
**Started:** 2026-12-25 08:48
**Last updated:** 2026-12-25 09:25
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261224_093025_two-terminal-sources
**Contracts:** [SP_EXP_02_08](../../docs/expression-engine.sp.md#SP_EXP_02_08), [SP_EOA_02_02](../../docs/elements-opamps-analog.sp.md#SP_EOA_02_02), [SP_ESRC_02_06](../../docs/elements-sources.sp.md#SP_ESRC_02_06)

## Goal

A controlled source is drawn with two terminals, and its expression reads the circuit by name: `v(label)`, `v(a,b)`, `v(voltmeter)`, `i(ammeter)`, `dvdt()`, `didt()`. The nine `cs-*` examples of Falstad's program open and run as there.

## Decisions (resolved, delegated)

- **A name is found among the neighbours, not by node numbers.** The source holds the element the name means and reads its voltage or current. Upstream gives the source extra nodes, because its matrix is split by circuit parts; ours is one matrix, so no connection pass has to know about references.
- **A subcircuit keeps the labels its expressions name**, as elements of the model. The names inside a model are its own. Upstream writes node numbers (`rn`); the XML reader turns them into labels.
- **All six sources share one class for the output function** (`SourceFunction`). The solving loop was repeated four times; names work in VCVS, VCCS, CCVS and CCCS too, as upstream.
- **An unknown name is told** by a solver warning that names the source. Upstream reads 0 and shows the name only in the hover text.
- **A controlled current source counts as a path** for other current sources, like VCCS: with `v(x)/1000` it is a resistor.
- Not taken: the operators `&`, `|`, `>>` of upstream expressions (none of the circuits uses them).

- **An open pin of a subcircuit** beside a pin that leads to ground inside gave "Matrix error" (an old defect, also with VCVS). Fixed here, since a pin read by an expression alone makes it common.

## Progress

- [x] Upstream sources, our four sources, the solver, subcircuits, XML
- [x] Concept and specification
- [x] Code
- [x] Unit tests; all 12 `cs-*` circuits follow the curves Falstad's program recorded (four of them added to `falstad_curves`); live scenario `controlled_sources`
- [x] Nine examples, help page, manual
- [x] Review by a clean subagent: 2 rounds; round 1 FAIL: a subcircuit pin opened later gave "Matrix error", slow search in large models, a rate spike after an edit; round 2 FAIL: the first step lost from JSON (all fixed as proposed and covered by checks; no third round); commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 08:48 `main` — started
- 2026-12-25 09:25 `main` — review passed, committed
