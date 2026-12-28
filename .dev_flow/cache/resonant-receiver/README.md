# A "fuel-free flashlight": a resonant receiver with two transistors

`resonant-receiver.txt` (as on the sketch, load 1 kOhm), `resonant-receiver-led.txt` (transformer and blue LED in place of the load, as in the video) and `resonant-receiver-schottky.txt` (our own variant with a higher efficiency) open in the app (File → Open); the `.png` files are their drawings. `scan.py` with `rx.c` is an independent calculation for the tables. Built on 2026-12-28 from a sketch and the video https://www.youtube.com/watch?v=67JRnCEL8ks.

**Result.** The circuit has no source of energy and makes none. It is a receiver: a resonant circuit and a rectifier of the two emitter junctions. It needs an alternating field from outside at the frequency of the coil, and a strong one: most likely from a transmitter close by. The voltage between the collectors cannot pass about 1.2 to 1.4 V.

## Where the values come from

- **On the sketch:** the connections. No supply, no values.
- **Seen in the video:** BD140 and BD139; capacitors marked 103 (10 nF); a coil of one layer, about 75 turns, length 1.9 of the diameter, on a metal bolt; plates of about 45 mm as the variable capacitor; a ferrite ring with about 11 and 40 turns; a blue LED. No wire to a supply. The LED is dark while the device is held in the hands; the plates are far apart then, so this does not show where the field comes from.
- **Said by the author:** the LED glows only through the transformer; the tuning is very sharp; a metal lid on the coil puts the LED out and less capacitance of the plates brings it back.
- **Calculated from that:** coil 75 uH for a pipe of 32 mm (59 to 94 uH for 25 to 40 mm); ratio of the transformer 3.6.
- **Assumed:** plates 10 pF, coil and antenna to earth 4 pF, so 4.92 MHz (3 to 10 MHz is possible, for 30 to 4 pF in all); primary 114 uH (11 turns on a ring of AL 0.94 uH); 22 Ohm in the coil (Q about 100); the LED (2.65 V at 0.1 mA, 3.1 V at 20 mA); the outside field, drawn as a source in series with the coil. The transistor sets are the Fairchild ones as posted on forums; the transit times and the BD140 emitter capacitance are estimates.

## How it works

- The coil with the plates resonates; the current of the resonance flows into the emitters. The positive half-wave goes through the PNP transistor to the upper capacitor, the negative one through the NPN to the lower.
- **Limit of the voltage.** A collector that reaches 0.6 V opens its own junction to the base. So each half gives 0.6 to 0.7 V whatever the field. A blue LED straight between the collectors gets nothing.
- **Threshold.** The emitter capacitances (about 500 pF) must swing by 0.6 V first: about 9 to 10 mA rms in the coil.
- **The transformer** passes no direct current. With a constant field of up to 10 V the LED gets nothing (at 20 V under 0.1 uA). It glows when the strength of the field changes at the frequency where the primary resonates with the two capacitors in series (5 nF): 211 kHz for 114 uH. Then the transformer steps the voltage up over the 2.7 V of the LED. The 200 kHz of the model are chosen to meet this resonance; they are not a finding about the video.

## Measured in the app

Step 2 ns, field 1 V (amplitude in the coil), last 40 us of 100 us, from the saved files. With modulation 1 V is the mean amplitude and the peak is 2 V, the value set in the source of the LED file.

| | Load 1 kOhm | Transformer and LED |
|---|---|---|
| Field | constant, 4.92 MHz | the same, modulated 100 % at 200 kHz |
| Output | 1.18 V, 1.18 mA, 1.39 mW | LED 0.18 mA mean, 2.0 mA peak, 0.5 mW |
| Current of the coil | 22 mA rms | 22 mA rms |
| Top of the coil | 74 V peak | 83 V peak |
| Taken from the field | 15.6 mW | 15.3 mW (calculated) |
| Transistors | 3.2 mW | 4.4 mW |

- **No field:** the source at 0 V and 300 V on the 4 pF as a kick: the oscillation dies out, after 30 us the outputs are at 0.01 V. The circuit does not oscillate without a field.
- **Checks:** a step of 1 ns changes the load power by 0.2 % and the LED current by under 3 %; a run twice as long, the LED current by 4 %. The calculation agrees with the app within 0.5 % for 30, 300 and 1000 Ohm and for 10.4 pF, and within 5 % for the LED current.

## Calculated (`scan.py`)

| Load, field 1 V | Voltage | Power | Of the power taken |
|---|---|---|---|
| 30 Ohm | 0.11 V | 0.42 mW | 3 % |
| 100 Ohm | 0.38 V | 1.4 mW | 9 % |
| 200 Ohm | 0.75 V | 2.8 mW | 19 % |
| 300 Ohm | 1.05 V | 3.7 mW | 24 % |
| 500 Ohm | 1.15 V | 2.7 mW | 17 % |
| 1 kOhm | 1.18 V | 1.4 mW | 9 % |
| 10 kOhm | 1.20 V | 0.14 mW | 1 % |

At this field it is a source of 3.75 mA below 200 Ohm and a source of 1.2 V above 500 Ohm. Best load about 300 Ohm.

| Field | 1 kOhm | LED, modulated field | Taken from the field, 1 kOhm |
|---|---|---|---|
| 0.3 V | 0 V | 0 | 1.0 mW |
| 0.5 V | 0.39 V | 0.2 uA | 3.1 mW |
| 0.7 V | 1.09 V | 89 uA | 6.8 mW |
| 1 V | 1.18 V | 176 uA | 15.7 mW |
| 2 V | 1.26 V | 390 uA | 70 mW |
| 5 V | 1.33 V | 889 uA | 460 mW |
| 10 V | 1.38 V | 1.2 mA | 1.9 W |

| Plates, field 1 V | 9.6 pF | 9.8 | 10 | 10.2 | 10.4 | 10.6 |
|---|---|---|---|---|---|---|
| 1 kOhm | 0 V | 0.79 V | 1.18 V | 1.15 V | 0.96 V | 0.06 V |

- **Tuning:** a window of about 0.8 pF. With the modulated field the LED has two more narrow places, near 9 and 11.5 pF, where a side frequency of the field meets the resonance.
- **Lid**, 1 V: 1 pF more at the top of the coil puts the LED out; 1 pF less at the plates brings it back (154 of 176 uA). So with 2 and 3 pF. The video shows the same, which fits a frequency set from outside.
- **Modulation**, 1 V: LED 176 uA at 200 kHz, 121 uA at 220 kHz, under 1 uA at 180 and 250 kHz; at a depth of 50 % 43 uA, at 30 % nothing.
- **Transformer**, 1 V: ratio 3 to 5 gives 192 to 136 uA, ratio 2 gives 0.1 uA; no transformer, nothing. Another primary needs another modulation: 60 uH 106 uA at 280 kHz, 90 uH 151 uA at 230 kHz, 150 uH 197 uA at 180 kHz.

## A variant with a higher efficiency

Not from the sketch or the video. `resonant-receiver-schottky.txt`: two Schottky diodes HSMS-2820 in place of the transistors, the LED straight between the outputs, no transformer, a field without modulation.

- **Where the energy goes in the first two circuits:** at 1 V the wire of the coil takes about 70 % of the power, with any load. The transistors take 7 % with 300 Ohm and 29 % with the LED.
- **Diodes** have no collector to open, so the output reaches the 2.9 V of the LED.
- **Capacitances** match the load to the coil: less at the plates, more from the top of the coil to earth, 14 pF in all.
- **Coil:** 11 Ohm in place of 22 (assumed: thicker or stranded wire, no metal bolt inside).

Measured in the app from the saved file (field 1 V at 4.917 MHz, 11 Ohm, plates 3 pF): LED 2.98 mA and 8.6 mW, 22.0 mW taken from the field, 39 %. A step of 1 ns changes the current by 1.2 %. The calculation gives the same 2.98 mA.

Each row at the frequency with the most power in the LED, 4.92 to 4.98 MHz:

| Calculated, 1 V | Plates | LED | Power | Of the power taken |
|---|---|---|---|---|
| Coil 22 Ohm | 2 pF | 1.36 mA | 3.8 mW | 25 % |
| | 3 pF | 1.58 mA | 4.5 mW | 37 % |
| | 4 pF | 1.50 mA | 4.3 mW | 49 % |
| | 6 pF | 0.79 mA | 2.2 mW | 69 % |
| Coil 11 Ohm | 3 pF | 2.98 mA | 8.6 mW | 39 % |
| | 4 pF | 2.79 mA | 8.0 mW | 51 % |
| | 6 pF | 1.16 mA | 3.3 mW | 72 % |

- **Weak field**, 22 Ohm, 3 pF, the field tuned again to the best frequency: 82 uA at 0.3 V (5.08 MHz), 38 uA at 0.2 V (5.18 MHz). At 4.917 MHz only 2 uA and nothing. The circuit of the video, tuned again too, gives 40 uA at 0.5 V and nothing at 0.3 V.
- **Limit:** a coil of 22 Ohm gives at most 5.7 mW at 1 V, and then half of the power taken stays in the coil. With the same coil, a higher efficiency than that means less power.
- These are efficiencies of the receiver alone; the losses of a transmitter are not in them.
- The diodes have the SPICE values of the [data sheet](https://datasheet.octopart.com/HSMS-2820-TR1G-Avago-datasheet-10429945.pdf). The app gives a diode no capacitance, so a capacitor of 1.4 pF stands for the two. Without the LED the voltage on a diode can pass its 15 V.

## How strong the field has to be

Picked up by the coil alone, 1 V in 75 turns of 32 mm at 4.92 MHz needs 0.54 uT (peak). In a radio wave that is 160 V/m. An antenna helps: if the 4 pF belong to it and its effective height is 0.25 m, about 14 V/m are enough (an estimate). Both are far more than a distant station gives. A transmitter coil of 10 turns, 20 cm across, with 1 A gives 22 uT at 10 cm.

## Not known

- What feeds the device in the video. That it is fed from outside follows from the circuit: no supply, and no oscillation without a field. A transmitter near the table is a guess; the video does not show one.
- The real frequency, the modulation and the strength of that field; the core and the exact turns of the transformer.
- Coupling of the field straight into the transformer, the LED or the wires is not in the model.
