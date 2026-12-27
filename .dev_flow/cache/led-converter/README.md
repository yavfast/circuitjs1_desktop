# A LED from 0.1 V

`led-from-0v1.txt` opens in the app (File → Open); `led-from-0v1.png` is its drawing. Blocking oscillator designed on 2026-12-27 as a check of the app (task_20261227_085000_led-converter).

- Values: T1 on an RM8 core without a gap (AL 3.3 uH), 2 : 44 turns, tap at 32; M1 two SiA436DJ in parallel; M2 BSP149; Cg 10 nF, Rg 18 kOhm, Cd 100 nF; red LED.
- Measured at 0.1 V over 11 to 18 whole cycles, step 0.5 us: LED 10.4 mA mean (71 mA peak), 23.1 mW taken, efficiency 88.1 %, 4.8 kHz. Step 0.2 us: 9.9 mA, 21.8 mW, 88.5 %.
- Lights from about 0.06 V (1.7 mA). At 0.15 V the gate passes 5 V, the limit of the SiA436DJ.
- Models are square-law with values of the datasheets; core losses, tolerances of the core and the resistance of the wiring are not in it.

# A LED from 1 uW

`led-from-1uW.txt`, drawing `led-from-1uW.png`: the same oscillator for a source of 0.1 V behind 2.5 kOhm, which gives 1 uW at most (2026-12-27, needs an app with `gate_saturation_current` of the JFET).

- Converter: T1 RM8 T38 without a gap, 40 : 2400 turns; M1 NTA4001N; J1 2N4117A starts it; D1 BAS116 charges Cs 4.7 uF. Flasher: Q1 BC849C, Q2 BC859C, Rt 1 GOhm and Ct 8.2 nF set the period, Rf 4.7 kOhm the length of a flash. R0, Cw and Rc are not parts: the source, the capacitance of the winding, the losses of the core.
- Measured, step 10 us, two flashes one after the other: 9.5 and 9.4 mA peak, 0.1 ms, 1.8 uJ, every 5.25 s; Cs swings from 2.03 to 2.24 V. The converter takes 0.77 uW, 0.42 uW reach Cs, 0.34 uW the LED.
- Cold start with Cs at 0 V seen on a model with Cs of 22 nF (0.9 s until the switch takes over); in proportion 3 to 4 minutes with 4.7 uF.
- Starts with a threshold of M1 up to 1.2 V. A 2N4117A with a pinch-off of -1.8 V starts very slowly: choose one below about 1.2 V.
- Slow to watch: 5 s of the circuit are 500 000 steps.
