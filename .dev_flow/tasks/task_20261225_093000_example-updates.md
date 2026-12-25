# Examples that Falstad's program has changed

**Task ID:** task_20261225_093000_example-updates
**Status:** `done`
**Started:** 2026-12-25 08:36
**Last updated:** 2026-12-25 08:42
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"; "Ok. Продовжуй" (the answer to: start with the update of the old examples?)
**Source:** TD_20261225_081500_upstream-example-updates
**Contracts:** [SP_MEN_02_05](../../docs/menus-actions.sp.md#SP_MEN_02_05)

## Goal

The examples both programs have carry the changes of Falstad's program (`943b76fa` → `origin/dev-ts`) that make them better here.

## Decisions (resolved, delegated)

All 38 files were equal to our base before this task, so nothing of ours is overwritten.

**Taken, 24 files:**

| Files | Change | Seen here |
|-------|--------|-----------|
| relay, relayand, relayor, relayxor, relayff, relaymux, relaytff, relayosc, relayctr | real relays (5 V, 167 Ω; 12 V, 720 Ω), pull-down of open contacts, 1 kΩ loads | truth tables of all switch positions are right; the unselected outputs of `relaymux` were 1.6–2.5 V and are 0 now; the counter divides by 2, 4, 8; the LEDs take 10 mA instead of 41 |
| actbutterband, actbutterhi, actbutterlo, butter10hiaud, butter10loaud, comb | audio sampled at 22050 or 11025 Hz where the filter passes more than 4 kHz, higher speed | run without a warning; the sound itself was not listened to |
| triodeamp | plate resistor 100 kΩ, settled capacitor voltages | gain 6.5 → 26 |
| zeneriv | model `zener-r` with 0.5 Ω | peak current 3635 A → 0.86 A |
| deltasigma | the integrator starts at 14.5 V after Reset | converts at once |
| ujtosc | the 1 Ω resistor is the series resistance of the capacitor | 1379 → 1391 Hz |
| ota-vca, ota-ringmod, ota-vcf-single | speed, scopes, the range of the slider of `ota-vca` | gain of `ota-vca` 1.9 at the start |
| ledarray | current-limiting resistors in the rows, a clock ten times slower | equal brightness of the rows |
| r2rladder | shows the voltages of the ladder | 8, 4, 2 V |

**Not taken, 14 files:**

| Files | Reason |
|-------|--------|
| conv-boost, conv-buck, conv-buckboost, conv-cuk, conv-sepic | only the number of the edit field of the slider (5 → 6); here "Duty Cycle" is field 5 |
| pll2, pll2a, freqdouble | saved again as XML, the slider is the same (field 3); `pll2a` and `freqdouble` also have a small redraw |
| crystalosc, crystalosc2 | a label of the crystal this program has no option for; 0.1 Ω in series with one capacitor of `crystalosc`, no visible effect; the saved oscillation is lost. After Reset both versions behave the same in the first 1.5 µs |
| sram | saved again as XML, nothing else |
| brentkung | subcircuits in place of a logic table, the same function |
| cmosinvertercap | needs the gate capacitance of a MOSFET (TD_20261224_093025_device-models) |
| alu74181 | needs a bus splitter and an instruction display |

- `relayctr`: the leads of four supplies are shorter than upstream, so "+12V" crosses no wire.
- XML versions: only the lines with a change in meaning go into our file; the rest keeps our saved state. `zeneriv`, `r2rladder` and `relayctr` are taken whole from the translation.

## Progress

- [x] Three-way comparison, the choice, the files
- [x] Behaviour before and after (relay truth tables, frequencies, gains, currents), pictures
- [x] `solver_corpus.json` recorded again for 17 examples (6 noise sources and `ujtosc` were never in it); LAYOUT_CALIBRATION of `ledarray` and `relayctr`
- [x] Scenarios: solver_corpus (strict, 17), agent_connect_all (24), saved_pins, json_models, verify_defects pass; text_fidelity and json_roundtrip fail on the same points as with the old files
- [x] Review by a clean subagent: PASS; two reasons in "Not taken" corrected; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 08:36 `main` — 24 examples updated, 14 left as they are
- 2026-12-25 08:42 `main` — review passed, committed
