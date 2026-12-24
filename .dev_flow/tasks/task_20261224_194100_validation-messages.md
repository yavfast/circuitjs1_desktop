# Wiring errors do not name the cause

**Task ID:** task_20261224_194100_validation-messages
**Status:** `done`
**Started:** 2026-12-24 19:41
**Last updated:** 2026-12-24 20:15
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261224_093025_validation-messages, TD_20261005_155200_cappar-retry-limit
**Contracts:** [SP_NET_02_03](../../docs/netlist-graph.sp.md#SP_NET_02_03) · [SP_NET_02_04](../../docs/netlist-graph.sp.md#SP_NET_02_04) · [SP_ELB_02_07](../../docs/element-base.sp.md#SP_ELB_02_07)

## Goal

A wiring error names its element and cause; a circuit without an error runs without a message.

## Found

- **A capacitor across a battery, or from a rail to ground, stopped the simulation**: time stood at 0, and its resistance was changed from 0.001 to 0.1 Ω. The original asks `isIdealCapacitor()` first; our refactoring asked `instanceof CapacitorElm`, so the analysis was repeated for a capacitor already repaired until the retry limit. The same defect is the whole of `cappar-retry-limit`.
- More than 10 ideal capacitors in parallel would reach the limit too, one analysis each.
- An output on ground gave no message at all under recovery, with 5e12 A in the info box.

## Decisions (resolved, delegated)

- Contacts in a loop get 1 mΩ for the analysis instead of upstream's stored resistance (`3cf43532`): the file does not change, and no new field in the dialogs.
- The outputs are asked by one method (`isIdealOutput`), so two joined outputs are found too; upstream (`06555615`) finds only paths to ground through rails and batteries.
- A ring of wires gives no message to the user: nothing is wrong with the result. The agent still gets `wire_loop`.
- `ground_path_no_resistance` stays the code for joined outputs, with a text of its own: a new code would change the API for the same repair.

- A shorted capacitor is emptied at once only when it would discharge within a time step. The original did so for ideal capacitors only, which makes one with 0.001 Ω ring for hundreds of steps; our version did so for every resistance, which hid a slow discharge.

## Known limits

- An ideal capacitor (0 Ω) between an output and ground gets 0.1 Ω, also in the file, as it did before at rails and batteries: without it the current rings and never settles.
- A capacitor with 0.001 Ω across a source rings for some hundred steps after the start, as in the original.
- On a sheet without a ground symbol the program takes one end of a battery as ground; a battery wired to a gate output is then told as a path to ground, though none is drawn.
- Contacts in parallel inside a subcircuit are not checked: the unnamed matrix message stays there.

## Progress

- [x] Reproduced on f269f37 (22 cases)
- [x] Code, contracts, live scenario `wiring_faults` (28 checks; 22 of the first 26 fail on f269f37); messages of all 342 examples: only `cappar.txt` changed, it runs now; 327 recorded examples unchanged, `cappar.txt` added to the fixture
- [x] Review by a clean subagent: FAIL (a false message for two pins of a subcircuit on one inner output, a slow search from ground, ringing of a shorted capacitor, two smaller ones), then PASS; commit

**Next:** none

## Activity

- 2026-12-24 19:41 `main` — started
- 2026-12-24 20:15 `main` — review passed, committed
