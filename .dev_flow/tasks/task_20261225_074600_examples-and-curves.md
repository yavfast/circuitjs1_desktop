# New examples of Falstad's program and a regression corpus of curves

**Task ID:** task_20261225_074600_examples-and-curves
**Status:** `done`
**Started:** 2026-12-25 07:46
**Last updated:** 2026-12-25 08:16
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"; "Продовжуй" (the answer to: add the new examples and the regression checks?)
**Source:** TD_20261224_093025_xml-examples
**Contracts:** [SP_MEN_02_05](../../docs/menus-actions.sp.md#SP_MEN_02_05) · [SP_SIM_05_03](../../docs/simulator-engine.sp.md#SP_SIM_05_03) · [SP_IOF_02_07](../../docs/io-framework.sp.md#SP_IOF_02_07)

## Goal

The Circuits menu holds the examples Falstad's program gained since the fork that work here in full; the curves its regression tests recorded check our solver.

## Decisions (resolved, delegated)

- An example is stored in our text format, the sliders as `38` lines: agents and the MCP server serve the file as it is.
- 53 of the 87 new examples are taken. Left out: those that need an element or option that is not here (list below). Seven keep a linear slider where the original has a logarithmic one.
- `rectifier-3phase`: the internal resistance of its sources (1 Ω) became three resistors. `multiplier4`: the gate delay (11 ns) is left out. `hamming`: its display shows 0–7, so hexadecimal is not needed.
- The menu follows the order of upstream's list; a submenu without a circuit here is dropped. "LM137000" in a title was a typing error, also in the locales.
- `BAT85` is a built-in diode, as in upstream: `am-receiver` and other files name it.
- The regression set is small (41 circuits, 75 kinds of elements, about 15 s): the fewest fast circuits that agree and cover every kind the agreeing ones have. Each sample is compared, not an average.

## Found on the way

- The XML reader dropped the axes of a 2-D plot (`xy2x`, `xy2y`: X and Y were swapped in `foldback`) and did not name the lost brightness and colour. Fixed.
- Review, round 1: the 43 sliders of 25 examples were missing in the files (the translator alone does not write sliders, the importer binds them); taken from the export of the program. The scales of a 2-D plot did not follow its axes. Both fixed.

## Comparison with the recordings

259 recorded circuits without switch clicks, noise, lost elements or a very long run were run, 52 of them only in part (2.5 s each): 213 agree within 1 % (RMS over the span). The other 46:

- MOSFET of P type: sign of the drain-source values, a convention of this program; JFETs: gate leakage doubled, both junctions are modelled here.
- An edge one step apart: 555, converters, PLLs, class D, `delaybuffer`, `counter8`.
- Chaotic or marginal: `vilnius`, `chua`, `abs-vccs` (a jump to 1e9 V at the start), `circuit-324`, `tl431` (nanoamperes).
- `ujtosc`: the time step is shortened when the transistor fires, so the samples are not of the same times.
- `ldr-thermistor`: 2.6 %, the slider position is rounded.
- No error of the solver was found.

## Known limits

- Not taken, by what they need: controlled sources of the new kind (9), buses and ROM (9: TD4, FIFO, 7-segment multiplex, I2C), Norton amplifier (3), saturable cores (3), 2-D plot with brightness (3), UART (2, synchronous load), battery, gyrator, IGBT, XNOR (`lfsr`), wattmeter.
- 156 recorded circuits with switch clicks were not compared.
- Not run in NW.js.

## Progress

- [x] Facts: translation, run and pictures of the 55 candidates
- [x] Specification, examples, menu, Ukrainian titles, `BAT85`, axes of the 2-D plot
- [x] Live scenario `falstad_curves`; `xml_import`, `agent_connect_all` and the round trip over the new examples; unit tests
- [x] Review by a clean subagent: round 1 FAIL (sliders missing in the example files, scales of a 2-D plot), fixed; round 2 PASS, one low finding fixed after it; commit

**Next:** none

## Activity

- 2026-12-25 07:46 `main` — started
- 2026-12-25 08:16 `main` — review passed, committed
