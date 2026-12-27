# Two transistors and a choke of three windings on 1.5 V

`three-winding.txt` is the circuit of the sketch, `three-winding-swapped.txt` the same with the two free ends of the windings changed over (and the lamp at its hotter filament, 20 in place of 15 Ohm); `three-winding-demo.txt` the one corrected to behave as in the video; all open in the app (File → Open), the `.png` files are their drawings. `osc.c` computes the first two about 50 times faster than the app and was used for their scans; `net.c` with `variants.py` does it for any wiring, with the parasitics and a filament that heats up. Built on 2026-12-27 from a sketch and the video https://www.youtube.com/watch?v=1xfQPW-JPYQ, which asks whether the device gives out more than it takes.

## Where the values come from

- **Sketch:** both resistors of 1 kOhm and of 0.5 MOhm, 10 nF, the connections and the winding dots. The load capacitor "1 mf" is 1 uF: the part in the video is marked 105K 450V.
- **Video:** 1.5 V battery; lamp of 10 W with a car base; choke on a flat ferrite rod, measured 0.04 mH for one winding, 0.17 mH for two in series, 0.05 mH for all three. This gives 44 uH a winding and a coupling of 0.93.
- **Transistors:** the marking reads BD13x and the author speaks of the other polarity and a negative supply, so BD136. The model is the Fairchild set found on the web with transit times of 0.8 ns forward and 100 ns reverse, which are estimates; it is drawn as NPN, the mirror image, as on the sketch.
- **Assumed for the first two circuits** (the third has its own values below): gain 200, winding resistance 0.2 Ohm, battery resistance 0.2 Ohm, lamp for 28 V (its voltage is not named; a 12 V one would glow straight from the battery, and in the video it does not). The filament is a resistor at the temperature it reaches: P ~ T^5, R ~ T^1.2, cold resistance 1/11 of the hot one.

## How it works

- Q2 has its base on the supply through 1 kOhm: it conducts all the time, never switches, and stands beside the lamp as a heater.
- With the dots of the sketch the feedback to Q1 is negative. The circuit oscillates only because the leakage inductance and the 10 nF turn the phase; with a coupling of 0.98 it stops.

## Measured in the app (gain 200, whole cycles, step 20 ns)

| | As on the sketch | Ends swapped |
|---|---|---|
| Frequency | 760 kHz | 75 kHz |
| Taken from the battery | 0.374 W, 0.26 A | 0.321 W, 0.22 A |
| Lamp | 10.3 mW (2.8 %) | 40 mW (12.5 %) |
| Q1, Q2 | 0.164 W, 0.172 W | 0.070 W, 0.175 W |
| Collector of Q1 | -0.5 to 6.5 V | -3.9 to 15.8 V |
| Collector of Q2 | 0.65 to 2.3 V | 0.1 to 5.3 V |
| Base of Q1 | -1.1 to 0.74 V | -13 to 0.72 V, limit 5 V |

A step of 10 ns gives the same powers within 1 % (sketch); 40 ns against 20 ns within 0.1 % (swapped). These two circuits have no breakdown of the base junction. `osc.c` shows short dips below the lower limits of the sketch, to -1.2 V at the collector and -1.5 V at the base of Q1.

## Scans (`osc.c`)

- **Sketch, 12 V lamp:** no oscillation from a cold lamp at any gain from 100 to 300: 1.3 Ohm damps it. Lamp 0 mW.
- **Sketch, 28 V lamp:** starts between a gain of 130 and 160; lamp 9 to 13 mW at 1.5 V.
- **Supply, sketch, gain 200:** 0.9 V 2.2 mW, 1.2 V 5.7 mW, 1.6 V 13 mW. With 5 Ohm as load and a supply of 5 or 9 V it does not oscillate (gain 160 and 250), and each transistor takes 1.9 W and more.
- **Ends swapped:** oscillates at every gain tried from 60 to 250; between 100 and 250 the lamp gets 17 to 35 mW (12 V lamp) or 25 to 41 mW (28 V lamp).
- **Without Q2, ends swapped, 12 V lamp with its capacitor at the collector of Q1:** 34 to 37 kHz, 56 to 86 mW of 0.18 to 0.19 W (31 to 46 %), depending on the filament (5 or 4.6 Ohm). The app confirms the row of 5 Ohm: 55.7 mW, 37.2 kHz.
- **Lamp straight on the battery** (0.2 Ohm): 332 mW for a 12 V lamp, 88 mW for a 28 V one.

A model of resistors, windings and transistors conserves energy, so it cannot give out more than it takes: it shows only that the glow needs no other source. The video does not measure the power taken. With the wiring of the sketch, or with only its free winding ends swapped, the lamp gets less than the battery gives it directly.

## Corrected to match the video: `three-winding-demo.txt`

**What has to match.** On the frames at about 8:10 to 8:30 the filament glows orange in a lit room, which is about 1350 to 1600 K or 0.3 to 0.7 W in a lamp of 10 W. The same lamp by hand on the battery stays dark. For a 24 V lamp the calculation gives 112 mW and 1099 K on the battery, for a 12 V one 328 mW and 1363 K, so 24 V is the likelier.

**Corrections to the sketch.** Both are inferred from the behaviour: no frame shows them, and the colour rings cannot be read.

1. The battery sits on the other leg of the 10 nF, at the third winding and the left base resistor. The right transistor, the one with the lamp, is then driven by the windings, and the left one has its base on the supply. This contradicts the author, who says that the supply goes to the second (inner) winding and to the base of the transistor with the lamp. A slip is easy, since his meter cannot tell the two free ends of the chain apart. With equal windings the same circuit also comes out when the free ends are changed over and the lamp sits at the other transistor; the model cannot tell the two readings apart.
2. The base resistor of the right transistor is 100 Ohm in place of 1 kOhm (one ring of the colour code: brown in place of red). From 100 to 220 Ohm the result is much the same.

The 10 nF between the outer ends of the two base resistors is right: the frames show it there.

**Parasitics added, all estimates:** 620 pF between the layers of the coil, 1 kOhm for the losses of the core, 0.5 uH in the leads of the battery and 0.3 uH in those of the lamp, 0.25 Ohm in the cell, breakdown of the base at 8 V (in the app file at the right transistor only, the one that reaches it). In the corrected circuit they hardly matter: without them the lamp gets 0.52 W. In the circuit of the sketch they take the lamp from 10 to 1 mW.

| In the app, step 10 or 20 ns | Cell gives, at its terminals | Lamp | Filament |
|---|---|---|---|
| Sketch with the parasitics | 0.34 W | 1 mW | dark |
| Plus moved | 0.37 W | 129 mW | 1130 K |
| Plus moved, 220 Ohm | 0.66 W | 359 mW | 1390 K |
| Plus moved, 100 Ohm (the file) | 0.86 W, 0.65 A | 469 mW | 1460 K |
| Lamp straight on the cell (calculated) | | 112 mW | 1099 K |

The file, opened again, gives 26.7 kHz, 55 % of the power at the terminals, collectors up to 20 V (right) and 8.9 V (left), 0.13 W and 0.10 W in the transistors. A step of 10 ns gives the same. The base of the right transistor breaks down in each cycle (limit 5 V), which wears it.

**Scans (`python3 variants.py`, with `joints` or `values` for the wide ones).** The filament starts cold; it follows its power in 150 us in place of tenths of a second, which does not change where it settles. The calculation gives 451 mW and 27.0 kHz where the app gives 469 mW and 26.7 kHz.

- **All 24 ways to join the chain of windings**, lamp at either transistor, both resistors 1 kOhm, five random sets of gains and parasitics: 143 mW at most. The base current of 0.8 mA is the limit.
- **Lamp and supply as the author tells it**, 220 random sets of values, base resistors from 80 Ohm: 126 mW at most with the 10 nF where the frames show it.
- **The rival.** The free ends changed over and the 10 nF at the right base itself, behind the resistor: 222 mW and 1261 K with the values of the sketch, up to about 290 mW in the scan (350 mW in another draw). It keeps the words of the author and needs no other resistor, but the frames show the capacitor at the outer ends of the resistors, and it lives on the capacitance between the layers: without that 59 mW.
- **The corrected circuit with 220 Ohm** keeps 0.25 to 0.39 W for a gain of 100 to 250, a coupling of 0.90 to 0.96, a cell of 0.5 Ohm or 1.4 V, and lamps of 12, 24 and 28 V.

In the corrected model the lamp glows because the choke raises 1.5 V to pulses of up to 20 V, which a 24 V filament can use. It gets four times what the cell gives it directly (a 12 V lamp only 1.2 times), and the cell pays for it: about 0.96 W in all, its inner resistance included.

**To settle it on the real device:** measure the resistor at the base of the right transistor, and see which leg of the 10 nF has the supply and whether that capacitor sits before or behind the resistor.
