# A real circuit as a check of the app: a LED from 0.1 V

**Task ID:** task_20261227_085000_led-converter
**Status:** `done`
**Started:** 2026-12-27 08:50
**Last updated:** 2026-12-27 11:56
**Autonomy:** no stop at the design of what is missing — «Якщо не вистачає якогось функціоналу, то можеш його одразу і додавати»; a commit needs a yes
**Source:** developer, `/dev-flow verify` with three sketches of blocking oscillators
**Contracts:** [SP_AGA](../../docs/agent-api.sp.md) §02_10, [SP_EMG](../../docs/elements-magnetics-transmission.sp.md) §01_03, [SP_ETR](../../docs/elements-transistors.sp.md) §02_03, [SP_MCP](../../docs/mcp-server.sp.md)

## Intent

Design a circuit by the sketches in the app, choose the best values, add a LED (it is the rectifier as well): it works from 0.1 V, the LED at full brightness (10 mA mean, the `max_brightness_current` of the app) at the least power taken. What the app lacks for it is added at once. Checks run on a virtual desktop.

## Decisions

- Topology: blocking oscillator, transformer 2 : 44 turns with the LED at a tap of 32, RC in the gate of a low-threshold MOSFET (two SiA436DJ), a depletion MOSFET (BSP149) in parallel starts it. Without the starter nothing happens on a slowly rising supply.
- The mean of a run was off by up to 4 % (energy balance): a window cut a cycle. → `cycles` of a run, toolsVersion 1.7.
- One resistance for all windings of a custom transformer: 3 mOhm and 0.3 Ohm cannot be given, while SP_EMG_02_01 already spoke of one for each. → `winding_resistances`.
- The light of the LED in a running circuit is right: the screen shows about 120 us of the circuit in a second, so the LED goes dark between two pulses. Nothing changed.

- Second request, «Адаптуй цю схему при умові низької потужності джерела струму, наприклад, 1uW»: source 0.1 V behind 2.5 kOhm. A burst of the oscillator itself was tried and dropped: it needs gigaohms at the gate of a switch and falls back to continuous running. Instead a continuous converter into a capacitor and a flasher of two transistors.
- A JFET gate leaked 0.17 uA, a 2N4117A 1 pA → `gate_saturation_current`.

## Progress

- [x] Circuit: topology, values, step convergence, supply sweep, spread of the thresholds
- [x] Spec, code, MCP schema and texts, skill, translations
- [x] Live scenario `agent_cycles`, unit tests
- [x] Clean drawing with the new features, final measurement: `.dev_flow/cache/led-converter/`
- [x] Review by a clean subagent: 13 findings, a confirm round passed, its two edge cases fixed as prescribed
- [x] Circuit for 1 uW; `gate_saturation_current` of the JFET, live scenario `jfet_gate`, reviewed, findings fixed
- [x] Commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-27 09:20 `main` — code and documents written, build running
- 2026-12-27 09:32 `main` — review closed; waits for the yes to the commit. Follow-up filed: TD_20261227_092700_tapped-saturation
- 2026-12-27 11:09 `main` — circuit for 1 uW done, waits for the yes to the commit
- 2026-12-27 11:56 `main` — the developer said yes to the commit; task closed
