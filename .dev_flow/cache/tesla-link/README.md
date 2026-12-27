# Wireless power transfer with two Tesla coils

`tesla-link.txt` opens in the app (File → Open); `tesla-link.png` is its drawing; `coil.py` computes the coils and their coupling, `link.py [distance|height|tuning]` the link with an ideal gate drive (Python 3, numpy). Built on 2026-12-27 from a sketch: blocking oscillator, MOSFET, primary of 4 turns, two coils of 1200 turns 472 mm apart, tank of 3 turns with 10 nF, lamp on a current transformer.

## What the model takes from the sketch

- Coil of 1200 turns, dia 29 x 118 mm: calculated 1215 kHz (bottom 5 cm above the earth plane), 1218.5 kHz on the sketch. Tank of 3 turns, dia 82 mm, with 10 nF: 1221 kHz without the lamp transformer.
- The wire of 0.15 mm does not fit: 118 mm / 1200 turns = 0.098 mm. The model has 0.08 mm. 0.15 mm gives 700 turns and 2.1 MHz.
- One coil in the model: 6.6 mH, 2.6 pF, 296 Ohm, Q 170. k = 0.23 to the primary, 0.146 to the tank. The real voltage of a top is 1.12 times that of the model.

## What is assumed

Not on the sketch: types of the transistors (BD139, IRF530N), core of the oscillator (AL 10 nH), core of the lamp transformer (AL 5 uH, 3 turns), lamp 12 V 1 W, direction of the gate winding, height over the earth. Added parts: 1N4148 at the base, 2.2 nF across the collector winding, 1 nF at the drain. Radiation and the resistance of the earth are not in the model.

## Measured (Rb 675 Ohm, step 4 ns, 117 us after the start)

- 1223 kHz; 9.73 W from 15 V: oscillator 5.89 W (4.0 W of it in its 15 Ohm), power stage 3.84 W; lamp 0.68 W at 9.9 V.
- Efficiency: 17.7 % of the power stage, 7.0 % of all. Coil 1 loses about 2.4 W.
- Drain 58 V, 4.3 A at the peak; gate -12.2 to 10.8 V; tops 6.4 kV and 2.0 kV (7.1 and 2.3 kV with the factor).
- A step of 2 ns gives the same frequency within 0.4 kHz and the same powers within 3.5 % (at 39 us).
- The ideal drive agrees with an independent calculation within 1.5 %.
- Tuning: 668 Ohm 1220.5 kHz, 0.50 W; 675 Ohm 0.68 W; 682 Ohm 1233 kHz, 0.19 W, not settled at 104 us: the oscillator leaves the resonance.
- Coupling 0.0236 (coils 40 cm above the earth) in place of 0.0072: lamp 2.1 W, 53 % of the power stage, 21 % of all.
- As on the sketch, without the three added parts: the gate reaches -31 V (limit 20 V; run with 600 Ohm and a core of AL 15 nH, 1261 kHz), the base -14 V (limit 5 V; the oscillator alone with the same values).

## Calculated with an ideal gate drive (`link.py`)

Each row at the frequency with the most power in the lamp. A little higher than the full model: 0.87 W in place of 0.68 W at 472 mm. The coils themselves are held at 1218.5 kHz.

| Distance, coils 5 cm above the earth | Coupling | Frequency | Lamp | Efficiency of the power stage |
|---|---|---|---|---|
| 150 mm | 0.082 | 1178 kHz | 2.5 W | 57 % |
| 236 mm | 0.036 | 1206 kHz | 2.3 W | 58 % |
| 354 mm | 0.0147 | 1226 kHz | 2.1 W | 43 % |
| 472 mm | 0.0072 | 1224 kHz | 0.87 W | 19 % |
| 708 mm | 0.0024 | 1224 kHz | 0.12 W | 3 % |
| 944 mm | 0.0011 | 1224 kHz | 0.02 W | 0.6 % |

Close coils have two resonances, one on each side of 1218.5 kHz: nearer than about 300 mm the oscillator has to be tuned again. Left at 1220 to 1232 kHz the lamp gets 0.5 W at 150 mm and 1.5 W at 236 mm.

| Height over the earth, 472 mm | Coupling | Frequency | Lamp | Efficiency of the power stage |
|---|---|---|---|---|
| 2 cm | 0.0051 | 1224 kHz | 0.49 W | 11 % |
| 5 cm | 0.0072 | 1224 kHz | 0.87 W | 19 % |
| 10 cm | 0.0106 | 1226 kHz | 1.5 W | 31 % |
| 20 cm | 0.0164 | 1226 kHz | 2.3 W | 47 % |
| 40 cm | 0.0236 | 1232 kHz | 2.4 W | 54 % |
| 80 cm | 0.0300 | 1238 kHz | 2.3 W | 55 % |

The capacitor of the tank hardly matters: from 8 to 20 nF the lamp changes by 0.2 W at 472 mm (more with 20 nF) and by 0.3 W at a coupling of 0.0236 (more with 8 nF).
