# Task: A "fuel-free flashlight" with two transistors, a model by a sketch

> **Task ID:** `task_20261228_095500_resonant-receiver`
> **Created:** 2026-12-28 09:55
> **Last updated:** 2026-12-28 11:06
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `circuit` — [.dev_flow/cache/resonant-receiver/](../cache/resonant-receiver/README.md) |
| **Pipeline phase** | `verify` — the app is used to design and measure; its code does not change |
| **Traceable ID** | n/a |

## Intent

- **Goal (why):** learn what the device of the sketch can do and where its energy comes from (inferred)
- **Target state:** «Зроби симуляцію схеми із зображення та визнач її характеристики. Джерело: https://www.youtube.com/watch?v=67JRnCEL8ks»
- **Expected result:** a circuit file that opens in the app, its drawing, and the characteristics

## Description

The sketch: antenna and coil to earth, a variable capacitor to the joined emitters of a PNP and an NPN transistor, bases on the common wire, two capacitors from the collectors to the common wire, a load between the collectors. No supply is drawn.

## Subtasks

### Subtask: Model and characteristics
> Author: `main` — Created: 09:55 — Last updated: 10:09 — Status: `done`

**Goal:** the model, its check against a calculation, the characteristics, the record.

**Decisions:**
- **Source.** The sketch has none and the circuit does not oscillate by itself, so the outside field is a source in series with the coil. The video fits it: a lid on the coil needs its capacitance taken back at the plates.
- **Two circuits.** As on the sketch with a resistor; with the transformer and the LED of the video.
- **Modulated field for the LED.** With a constant carrier of up to 10 V the transformer gives the LED nothing, at 20 V under 0.1 uA.
- **Ways of the search.** Scans in `rx.c`, which agrees with the app; single points in the app.

**Progress:**
- [x] Sketch and video read
- [x] Two models in the app, checked against the calculation
- [x] Load, field, tuning, lid, modulation, transformer
- [x] Saved files measured, step of 1 ns, longer run, no field
- [x] Review by a clean subagent: 1 must, 5 should, 6 nit; all applied
- [x] Commit sign-off — the developer answered «Ок» to committing all together
- [x] Commit

**Activity:**
- 11:06 — review of the variant: the weak-field numbers held only with the field tuned again; said so in the record. Task closed
- 10:09 — review: the dark LED of the lifted device proved nothing about a transmitter, since the plates are apart in those frames
- 10:01 — record written

### Subtask: A variant with a higher efficiency
> Author: `main` — Created: 10:20 — Last updated: 11:06 — Status: `done`

**Goal:** the developer asked «Чи є ще способи підвищення ККД такого перетворення?», then for the drawings, and answered «Ок» to adding the third circuit and committing all together.

**Decisions:**
- **Diodes in place of the transistors.** The collector junction limits the output to 1.2 to 1.4 V and the emitter capacitance sets the threshold; both go away.
- **Matching by the capacitances**, the sum kept at 14 pF. The plates of 3 pF give the most power, more of them a higher efficiency.

**Progress:**
- [x] Calculation (`scan.py eff`), circuit in the app, saved file measured, step of 1 ns
- [x] Review by a clean subagent: 1 must, 2 should, 6 nit; all applied
- [x] Commit

## Relevant Context

| Type | Name / Path | Note (added by) |
|------|-------------|-----------------|
| Result | `.dev_flow/cache/resonant-receiver/README.md` | characteristics, assumptions, tables (main) |
| Circuit | `resonant-receiver.txt`, `resonant-receiver-led.txt`, `resonant-receiver-schottky.txt` in the same folder | (main) |
| Calculation | `rx.c`, `scan.py` in the same folder | (main) |
| Transistor sets | https://www.diyaudio.com/community/threads/bd-139.156080/ , https://groups.io/g/LTspice/topic/50195500 | Fairchild BD139, BD140 (main) |
