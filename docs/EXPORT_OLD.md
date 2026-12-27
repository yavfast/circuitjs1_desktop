# CircuitJS1 Export Format Manual

This document describes the format used to export circuit elements (the "dump" format) in CircuitJS1. Each element in a circuit is represented by a line in the export file. The format is designed to be both human- and machine-readable.

## Simulation Settings Header

The first line of every export file contains simulation settings and starts with `$`:

```
$ <flags> <maxTimeStep> <iterCount> <currentBar> <voltageRange> <powerBar> <minTimeStep>
```

- **flags**: Bitmask for simulation options:
  - Bit 0 (1): Show dots for current flow
  - Bit 1 (2): Small grid enabled
  - Bit 2 (4): Hide voltage values (inverted - 0 means show volts)
  - Bit 3 (8): Show power values
  - Bit 4 (16): Hide component values (inverted - 0 means show values)
  - Bit 5 (32): Linear scale (used in afilter)
  - Bit 6 (64): Adjust time step automatically
  - Bit 7 (128): Find the DC operating point after every reset
- **maxTimeStep**: Maximum time step for simulation
- **iterCount**: Iteration count (speed setting)
- **currentBar**: Current bar scale setting
- **voltageRange**: Voltage range for display gradient on wires
- **powerBar**: Power bar scale setting
- **minTimeStep**: Minimum time step for simulation

Example: `$ 1 5.0E-6 15 50 5.0 26 5.0E-9`

## General Format
Each circuit element is represented as:

```
<DumpType> <x> <y> <x2> <y2> <flags> [Additional Parameters] [# Description]
```
- **DumpType**: Unique identifier for the element type (character or integer). If the type identifier is a numeric value less than 127, it is equivalent to its corresponding ASCII character. For example, a Resistor can be represented by `r` or its ASCII value `114`.
- **x, y**: Starting coordinates.
- **x2, y2**: Ending coordinates.
- **flags**: Bitmask for element-specific properties. Bits 28 (268435456, 8 px) and 29 (536870912, 16 px): the grid that places the pins of a potentiometer, SCR, triac, real op-amp, tapped transformer, analog switch or tri-state buffer, when Small Grid was changed after the element was placed or the element was pasted into a circuit with another grid; without them the grid of the options line.
- **Additional Parameters**: Element-specific data (see below).
- **Description** (Optional): Description or label for the element.

---

## Element Formats

### Antenna (AntennaElm)
```
A <x> <y> <x2> <y2> <flags>
```
- A simple antenna element.

### Box (Graphical) (BoxElm)
```
b <x> <y> <x2> <y2> <flags> [<color> <thickness> <style> <opacity> <radius>]
```
- A graphical box for annotation. No electrical properties.
- The optional fields are written only when one of them differs from the default `- 1 1 0 0`.
- `color`: `#rrggbb`, escaped (`\hff8000`), or `-` for the colour of the program; `thickness` 1-10; `style`: 0 solid, 1 dashed, 2 dotted, 3 long dash, 4 dash-dot, 5 dash-dot-dot; `opacity` of the filling, 0-100 %; `radius` of the corners.

### Capacitor (CapacitorElm)
```
c <x> <y> <x2> <y2> <flags> <capacitance> <voltageDiff> [<initialVoltage> [<seriesResistance> [<current>]]]
```
- `capacitance`: Capacitance in Farads
- `voltageDiff`: The present voltage difference across the capacitor.
- `initialVoltage`: Initial voltage to be set on simulation reset (optional).
- `seriesResistance`: Series resistance in Ohms, present with flag 4.
- `current`: The present current; written with trapezoidal integration (no flag 2) when it is not zero.

### Transistor (TransistorElm)
```
t <x> <y> <x2> <y2> <flags> <pnp> <Vbe> <Vbc> <beta> <modelName>
```
- `pnp`: 0 for NPN, 1 for PNP
- `Vbe`: Base-Emitter voltage
- `Vbc`: Base-Collector voltage
- `beta`: Current gain
- `modelName`: Model name (escaped)

### Current Source (CurrentElm)
```
i <x> <y> <x2> <y2> <flags> <currentValue> [<maxVoltage>]
```
- `currentValue`: Current in Amperes
- `maxVoltage`: The voltage at which the current stops (optional; written only with a limit)

### Ground (GroundElm)
```
g <x> <y> <x2> <y2> <flags> <symbolType>
```
- `symbolType`: Integer representing the ground symbol style

### Wire (WireElm)
```
w <x> <y> <x2> <y2> <flags>
```
- No additional parameters
- `flags` may indicate display of current/voltage

### Text Label (TextElm)
```
x <x> <y> <x2> <y2> <flags> <size> <text> [<color>]
```
- `size`: Font size.
- `text`: The text to display (escaped); the two characters `\n` in it begin a new line, so a file has `\\n`.
- `color`: the colour of its own, escaped (`\hff8000`); missing or `-` for the colour of the program.

### Zener Diode (ZenerElm)
```
z <x> <y> <x2> <y2> <flags> <breakdown> [modelName]
```
- `breakdown`: Breakdown voltage (numeric).
- `modelName`: An optional model name can be provided as a string.

### Operational Amplifier (Op-Amp) (OpAmpElm)
```
a <x> <y> <x2> <y2> <flags> <maxout> <minout> <gbw>
```
- `maxout`: Maximum output voltage.
- `minout`: Minimum output voltage.
- `gbw`: Gain-bandwidth product.

### LED (LEDElm)
```
162 <x> <y> <x2> <y2> <flags> (<colorR> <colorG> <colorB> | <modelName>) <maxBrightnessCurrent> [forwardVoltage]
```
- This element can be defined in two ways:
  - By color components: `colorR`, `colorG`, `colorB` (numeric values from 0-1).
  - By model name: `modelName` (string).
- `maxBrightnessCurrent`: Maximum brightness current.
- `forwardVoltage`: Optional forward voltage drop.

### Diode (DiodeElm)
```
d <x> <y> <x2> <y2> <flags> <modelName>
```
- `modelName`: Diode model name (escaped)

### JFET Transistor (JfetElm)
```
j <x> <y> <x2> <y2> <flags> <vt> <beta> [<lambda> <cgs> <cgd>] [<gateIs>] [<vg> <v1> <v2>]
```
- Flag 1: P-channel; flag 128: source and drain change sides; the values are those of a [MOSFET](#mosfet-mosfetelm), `vt` is negative.
- `gateIs`: saturation current of the gate junctions in A; there only with flag 512, else the junctions are default diodes

### Inductor (InductorElm)
```
l <x> <y> <x2> <y2> <flags> <inductance> <current> [<initialCurrent> [<voltage> [<isat> [<resistance>]]]]
```
- `inductance`: Inductance value in Henries
- `current`: The present current value through the inductor.
- `initialCurrent`: Initial current to be set on simulation reset (optional).
- `voltage`: The present voltage across the inductor; written with trapezoidal integration (no flag 2) when it is not zero, or 0 before the next two.
- `isat`: Saturation current: the inductance falls to a half there. 0: none
- `resistance`: Series resistance of the inductor. Written with `isat` when one of the two is not zero

### Noise Source (NoiseElm)
```
n <x> <y> <x2> <y2> <flags> <maxVoltage>
```
- `maxVoltage`: Maximum voltage level.

### Resistor (ResistorElm)
```
r <x> <y> <x2> <y2> <flags> <resistance>
```
- `resistance`: Resistance value in Ohms

### Voltage Rail (RailElm)
```
R <x> <y> <x2> <y2> <flags> <waveform> <frequency> <maxVoltage> <bias> <phaseShift> <dutyCycle> [<riseTime> <internalResistance>]
```
- This is a single-terminal voltage source. Parameters are identical to the standard Voltage Source (`v`).

### 2-Position Switch (SPDT) (Switch2Elm)
```
S <x> <y> <x2> <y2> <flags> <position>
```
- `position`: Switch position (0 or 1).

### Transistor (TransistorElm)
```
t <x> <y> <x2> <y2> <flags> <pnp> <Vbe> <Vbc> <beta> <modelName>
```
- `pnp`: 0 for NPN, 1 for PNP
- `Vbe`: Base-Emitter voltage
- `Vbc`: Base-Collector voltage
- `beta`: Current gain
- `modelName`: Model name (escaped)

### Probe (ProbeElm)
```
p <x> <y> <x2> <y2> <flags> <meter> <scale> <resistance> [label]
```
- `meter`: Meter type (0=V, 1=RMS, 2=Max, 3=Min, 4=Peak-to-peak, 5=Binary, 6=Frequency, 7=Period, 8=Pulse width, 9=Duty cycle)
- `scale`: Display scale
- `resistance`: Resistance of the voltmeter, 0 for none
- `label`: Optional name, escaped; `v(label)` in the expressions of controlled sources

### Switch (SwitchElm)
```
s <x> <y> <x2> <y2> <flags> <position> <momentary> [<label>] [<key>]
```
- `position`: 0=closed, 1=open (or 2 for multi-position)
- `momentary`: true/false
- `label`: with flag 4, escaped; switches with one label move together
- `key`: with flag 16, escaped; the key that toggles the switch. In the lines of the other switches and of the logic input too, always the last token

### Voltage-Controlled Oscillator (VCO) (VCOElm)
```
158 <x> <y> <x2> <y2> <flags> [1]
```
- `1`: only when the output is high in the next step.

### Analog Switch (SPDT) (AnalogSwitch2Elm)
```
160 <x> <y> <x2> <y2> <flags> <r_on> <r_off>
```
- `r_on`: On resistance.
- `r_off`: Off resistance.

### Ring Counter (RingCounterElm)
```
163 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### Transmission Line (TransLineElm)
```
171 <x> <y> <x2> <y2> <flags> <delay> <impedance> <width> 0
```
- `delay`: Propagation delay
- `impedance`: Characteristic impedance
- `width`: Line width
- `0`: Reserved (not used)

### Triac (TriacElm)
```
206 <x> <y> <x2> <y2> <flags> <triggerCurrent> <holdingCurrent> <cresistance> <state> [<junctionCapacitance>] [<switchState> [<junctionVoltage>]]
```
- `flags`: 2 = second model, 4 = the junction capacitance is written
- `triggerCurrent`: Trigger current
- `holdingCurrent`: Holding current
- `cresistance`: Resistance
- `state`: true/false
- `switchState`, `junctionVoltage`: second model only, state of the simulation ([SP_EDS_02_05](./elements-diodes-semis.sp.md#SP_EDS_02_05))

### SCR (Silicon Controlled Rectifier) (SCRElm)
```
177 <x> <y> <x2> <y2> <flags> <V_ac> <V_ag> <triggerCurrent> <holdingCurrent> <gateResistance> [<junctionCapacitance>] [<state> [<junctionVoltage>]]
```
- `flags`: 1 = the gate follows the drawn line, 2 = second model, 4 = the junction capacitance is written
- `V_ac`: Anode-Cathode voltage
- `V_ag`: Anode-Gate voltage
- `triggerCurrent`: Trigger current
- `holdingCurrent`: Holding current
- `gateResistance`: Gate resistance
- `state`: original model: 1 while it conducts; second model: its control state ([SP_EDS_02_05](./elements-diodes-semis.sp.md#SP_EDS_02_05))

### Relay (RelayElm)
```
178 <x> <y> <x2> <y2> <flags> <poleCount> <inductance> <coilCurrent> <r_on> <r_off> <onCurrent> <coilR> [<offCurrent> <switchingTime> <position> [<travel> <on>]]
```
- `poleCount`: Number of poles.
- `inductance`: Coil inductance.
- `coilCurrent`: The present current of the coil.
- `r_on`, `r_off`: Resistance of a closed and of an open contact.
- `onCurrent`, `offCurrent`: Currents at which the relay switches on and off.
- `coilR`: Resistance of the coil.
- `switchingTime`: Time of the travel in seconds, 0 for the old model.
- `position`: 0 off, 1 on, 2 between.
- `travel`, `on`: Written for position 2: how far the contact is (0…1), and 1 when it goes to on.

### Current Conveyor (CCII+) (CC2Elm)
```
179 <x> <y> <x2> <y2> <flags> <current>
```
- `current`: Current value.

### Logic Input (LogicInputElm)
```
L <x> <y> <x2> <y2> <flags> <hiV> <loV>
```
- `hiV`: High voltage level
- `loV`: Low voltage level

### Logic Output (LogicOutputElm)
```
M <x> <y> <x2> <y2> <flags> <threshold>
```
- `threshold`: Threshold voltage

### Variable Rail (VarRailElm)
```
172 <x> <y> <x2> <y2> <flags> <sliderText>
```
- `sliderText`: Label for the variable rail (may be URL-encoded)

### LDR (Light Dependent Resistor) (LDRElm)
```
374 <x> <y> <x2> <y2> <flags> <position> <sliderText>
```
- `position`: Slider position (0.005 to 0.995)
- `sliderText`: Label for the slider (escaped)

### Test Point (TestPointElm)
```
368 <x> <y> <x2> <y2> <flags> <meter>
```
- `meter`: Meter type (see Probe)

### Fuse (FuseElm)
```
404 <x> <y> <x2> <y2> <flags> <resistance> <i2t> <heat> <blown>
```
- `resistance`: Resistance value
- `i2t`: I²t rating
- `heat`: Current heat value
- `blown`: true/false

### PISO Shift Register (PisoShiftElm)
```
186 <x> <y> <x2> <y2> <flags> <bits> <register...> [-1]
```
- `bits`: Number of bits
- `register...`: The register, 32 bits per integer, the bit at the output first (lowest)
- `-1`: Only without flag 2 (old behavior): loaded and not clocked yet, no bit is at the output

### Seven Segment Display (SevenSegElm)
```
157 <x> <y> <x2> <y2> <flags> <baseSegmentCount> <extraSegment> <diodeDirection>
```
- `baseSegmentCount`: Number of base segments (usually 7)
- `extraSegment`: 0=None, 1=Decimal point, 2=Colon
- `diodeDirection`: 1=common cathode, -1=common anode, 0=none

### Seven Segment Decoder (SevenSegDecoderElm)
```
197 <x> <y> <x2> <y2> <flags> [outputs]
```
- `flags`: 2 blank pin, 4 blank on 1111, 32 for 14 segments, 64 for 16 segments
- `outputs`: a digit (1/0) per output

### Half Adder (HalfAdderElm)
```
195 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits.
- `pin voltages...`: Voltage for each pin that has state=true.

### Full Adder (FullAdderElm)
```
196 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### Counter (CounterElm)
```
164 <x> <y> <x2> <y2> <flags> [bits] [highVoltage] [pin voltages...] <invertreset> <modulus>
```
- `invertreset`: true/false (reset pin logic; default true when absent). Written as `true`/`false`; `1`/`0` from 2025-07..2026-09 builds is also read
- `highVoltage`: only with the custom-voltage flag (`1 << 13`)
- `modulus`: modulus value
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### Monostable Multivibrator (MonostableElm)
```
194 <x> <y> <x2> <y2> <flags> [highVoltage] <retriggerable> <delay>
```
- `flags`: 2 a falling edge starts the pulse
- `retriggerable`: true/false
- `delay`: Pulse duration
- no `bits` and no saved pin voltages (no state pins)

### AND Gate (AndGateElm)
```
150 <x> <y> <x2> <y2> <flags> <inputCount> <outputVoltage> <highVoltage> [<delay> [<remaining>]]
```
- `flags`: 1 small, 2 Schmitt inputs, 4 inverted inputs, 8 De Morgan symbol
- `inputCount`: Number of inputs
- `outputVoltage`: Current output voltage
- `highVoltage`: High voltage level
- `delay`: Propagation delay, written when it is not 0
- `remaining`: Time until the output changes, written when a change is on its way

### NAND Gate (NandGateElm)
```
151 <x> <y> <x2> <y2> <flags> <inputCount> <outputVoltage> <highVoltage>
```
- See AND Gate for parameter descriptions.

### OR Gate (OrGateElm)
```
152 <x> <y> <x2> <y2> <flags> <inputCount> <outputVoltage> <highVoltage>
```
- See AND Gate for parameter descriptions.

### NOR Gate (NorGateElm)
```
153 <x> <y> <x2> <y2> <flags> <inputCount> <outputVoltage> <highVoltage>
```
- `inputCount`: Number of inputs
- `outputVoltage`: Current output voltage
- `highVoltage`: High voltage level

### XOR Gate (XorGateElm)
```
154 <x> <y> <x2> <y2> <flags> <inputCount> <outputVoltage> <highVoltage>
```
- See AND Gate for parameter descriptions.

### XNOR Gate (XnorGateElm)
```
439 <x> <y> <x2> <y2> <flags> <inputCount> <outputVoltage> <highVoltage>
```
- See AND Gate for parameter descriptions. The number is of this program only.

### D Flip-Flop (DFlipFlopElm)
```
155 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### JK Flip-Flop (JKFlipFlopElm)
```
156 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### AM Source (AMElm)
```
200 <x> <y> <x2> <y2> <flags> <carrierfreq> <signalfreq> <maxVoltage>
```
- `carrierfreq`: Carrier frequency
- `signalfreq`: Signal frequency
- `maxVoltage`: Maximum voltage

### FM Source (FMElm)
```
201 <x> <y> <x2> <y2> <flags> <carrierfreq> <signalfreq> <maxVoltage> <deviation>
```
- `carrierfreq`: Carrier frequency
- `signalfreq`: Signal frequency
- `maxVoltage`: Maximum voltage
- `deviation`: Frequency deviation

### DIAC (DiacElm)
```
203 <x> <y> <x2> <y2> <flags> <onresistance> <offresistance> <breakdown> <holdcurrent>
```
- `onresistance`: On resistance
- `offresistance`: Off resistance
- `breakdown`: Breakdown voltage
- `holdcurrent`: Holding current

### Data Recorder (DataRecorderElm)
```
210 <x> <y> <x2> <y2> <flags> <dataCount>
```
- `dataCount`: Number of data points to record

### DAC (Digital-to-Analog Converter) (DACElm)
```
166 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### Phase Comparator (PhaseCompElm)
```
161 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### Latch (LatchElm)
```
168 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `flags`: 4 transparent, 8 reset pin, 16 set pin, 32 one or 64 two input enable and output enable pins, 128 reset active low
- `bits`: Number of bits.
- `pin voltages...`: Voltage for each pin that has state=true.

### Tapped Transformer (TappedTransformerElm)
```
169 <x> <y> <x2> <y2> <flags> <inductance> <ratio> <current0> <current1> <current2> <couplingCoef> [<spacing> <tapPos> <r0> <r1> <r2> [<voltage0> <voltage1> <voltage2>]]
```
- `inductance`: Inductance value
- `ratio`: Turns ratio
- `current0`, `current1`, `current2`: The present currents
- `couplingCoef`: Coupling coefficient
- `spacing`, `tapPos`: Distances of the drawing
- `r0`, `r1`, `r2`: Resistance of each winding
- `voltage0`, `voltage1`, `voltage2`: The present voltage across each winding; written with trapezoidal integration (no flag 2) when one is not zero

### Potentiometer (PotElm)
```
174 <x> <y> <x2> <y2> <flags> <maxResistance> <position> <resistance>
```
- `maxResistance`: Maximum resistance.
- `position`: Wiper position (0 to 1).
- `resistance`: Current resistance of the wiper.

### Tunnel Diode (TunnelDiodeElm)
```
175 <x> <y> <x2> <y2> <flags> <peakCurrent> <valleyCurrent> <peakVoltage> <valleyVoltage>
```
- `peakCurrent`: Peak current (Ip).
- `valleyCurrent`: Valley current (Iv).
- `peakVoltage`: Peak voltage (Vp).
- `valleyVoltage`: Valley voltage (Vv).

### Varactor Diode (VaractorElm)
```
176 <x> <y> <x2> <y2> <flags> <modelName> <capvoltdiff> <baseCapacitance> [<capCurrent>]
```
- `modelName`: Diode model name (escaped); a line without flag 2 has the forward voltage in its place
- `capvoltdiff`: Voltage difference for capacitance
- `baseCapacitance`: Base capacitance value
- `capCurrent`: The present current of the capacitance; written when it is not zero

### ADC (Analog-to-Digital Converter) (ADCElm)
```
167 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### Timer (555) (TimerElm)
```
165 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### Resistor (ResistorElm)
```
r <x> <y> <x2> <y2> <flags> <resistance>
```
- `resistance`: Resistance value in Ohms

### Voltage Source (VoltageElm)
```
v <x> <y> <x2> <y2> <flags> <waveform> <frequency> <maxVoltage> <bias> <phaseShift> <dutyCycle> [<riseTime> <internalResistance>]
```
- `waveform`: Waveform type (0=DC, 1=AC, 2=Square, 3=Triangle, 4=Sawtooth, 5=Pulse, 6=Noise)
- `frequency`: Frequency in Hz
- `maxVoltage`: Maximum voltage
- `bias`: DC bias voltage
- `phaseShift`: Phase shift in degrees
- `dutyCycle`: Duty cycle for pulse waves (0-1)
- `riseTime`, `internalResistance`: Duration of each edge of a square wave or a pulse in seconds, resistance in series with the source in Ohms (optional; both are written when one of them is not 0)

### Battery (BatteryElm)
```
438 <x> <y> <x2> <y2> <flags> <chemistry> <capacity> <initialCharge> <cells> <r0> <r1> <c1> <charge> <slowDrop> [<percent>=<volts> ...]
```
- `chemistry`: 0=alkaline, 1=lithium-ion, 2=NiMH, 3=NiCd, 4=lead-acid, -1=custom
- `capacity`: Capacity in Ah
- `initialCharge`, `charge`: Charge after a reset and now, as a part of the capacity (1 = full; down to -0.1 for one that is drawn empty)
- `cells`: Number of cells in series
- `r0`, `r1`, `c1`: Of one cell: ohmic resistance and polarization resistance in Ohms, polarization capacitance in Farads
- `slowDrop`: The present voltage across the polarization capacitance
- `<percent>=<volts>`: Voltage of a cell by its charge, only with chemistry -1

### Inductor (InductorElm)
```
l <x> <y> <x2> <y2> <flags> <inductance> <current> [<initialCurrent> [<voltage> [<isat> [<resistance>]]]]
```
- `inductance`: Inductance value in Henries
- `current`: The present current value through the inductor.
- `initialCurrent`: Initial current to be set on simulation reset (optional).
- `voltage`: The present voltage across the inductor; written with trapezoidal integration (no flag 2) when it is not zero, or 0 before the next two.
- `isat`: Saturation current: the inductance falls to a half there. 0: none
- `resistance`: Series resistance of the inductor. Written with `isat` when one of the two is not zero

### Transformer (TransformerElm)
```
T <x> <y> <x2> <y2> <flags> <inductance> <ratio> <current0> <current1> <couplingCoef> [<r0> <r1> [<voltage0> <voltage1> [<isat>]]]
```
- `inductance`: Primary inductance
- `ratio`: Turns ratio
- `current0`, `current1`: The present currents
- `couplingCoef`: Coupling coefficient
- `r0`, `r1`: Resistance of each winding
- `voltage0`, `voltage1`: The present voltage across each winding; written with trapezoidal integration (no flag 2) when one is not zero, or as zeros before `isat`
- `isat`: Saturation current of the core, as a magnetizing current of the primary; written when not zero

### MOSFET (MosfetElm)
```
f <x> <y> <x2> <y2> <flags> <vt> <beta> [<lambda> <cgs> <cgd>] [<vg> <v1> <v2>]
```
- `vt`: Threshold voltage
- `beta`: Transconductance parameter
- `lambda`, `cgs`, `cgd`: Channel-length modulation in 1/V, capacitances from the gate to the source and to the drain in F; there only with flag 256, which is set when one of them is not zero
- `vg`, `v1`, `v2`: Saved voltages of the gate and of posts 1 and 2 (source and drain of an n-channel device); written when one of them is not zero. A JFET line (`j`) has them too

### Memristor (MemristorElm)
```
m <x> <y> <x2> <y2> <flags> <r_on> <r_off> <dopeWidth> <totalWidth> <mobility> <current>
```
- `r_on`: On resistance
- `r_off`: Off resistance
- `dopeWidth`: Doped region width
- `totalWidth`: Total width
- `mobility`: Ion mobility
- `current`: Current state

### Inverter (Logic) (InverterElm)
```
I <x> <y> <x2> <y2> <flags> <slewRate> <highVoltage> [output voltage]
```
- `slewRate`: Slew rate in V/ns
- `highVoltage`: High voltage level
- `output voltage`: Written once the circuit has run. Other elements with a state (logic, 555 timer, motors, SCR, diac, spark gap, sweep source) have such values too: [SP_ELC_02_06](./elements-logic-combinational.sp.md#SP_ELC_02_06)

### Output (Scope) (OutputElm)
```
O <x> <y> <x2> <y2> <flags> <scale>
```
- `scale`: Display scale setting

### Ammeter (AmmeterElm)
```
370 <x> <y> <x2> <y2> <flags> <meter> <scale> [label]
```
- `meter`: 0=current, 1=RMS
- `scale`: Display scale
- `label`: Optional name, escaped; `i(label)` in the expressions of controlled sources

### Analog Switch (AnalogSwitchElm)
```
159 <x> <y> <x2> <y2> <flags> <r_on> <r_off>
```
- `r_on`: On resistance
- `r_off`: Off resistance

### Triode (TriodeElm)
```
173 <x> <y> <x2> <y2> <flags> <mu> <kg1>
```
- `mu`: Amplification factor
- `kg1`: Grid-cathode constant

### Sweep Generator (SweepElm)
```
170 <x> <y> <x2> <y2> <flags> <minF> <maxF> <maxV> <sweepTime>
```
- `minF`: Minimum frequency
- `maxF`: Maximum frequency
- `maxV`: Maximum voltage
- `sweepTime`: Sweep time duration

### TriState Buffer (TriStateElm)
```
180 <x> <y> <x2> <y2> <flags> <r_on> <r_off>
```
- `r_on`: On resistance
- `r_off`: Off resistance

### Lamp (LampElm)
```
181 <x> <y> <x2> <y2> <flags> <temp> <nom_pow> <nom_v> <warmTime> <coolTime>
```
- `temp`: Current temperature
- `nom_pow`: Nominal power
- `nom_v`: Nominal voltage
- `warmTime`: Warm-up time constant
- `coolTime`: Cool-down time constant

### Schmitt Trigger (SchmittElm)
```
182 <x> <y> <x2> <y2> <flags> <slewRate> <lowerTrigger> <upperTrigger> <logicOnLevel> <logicOffLevel> [output voltage] [state]
```
- `slewRate`: Slew rate
- `lowerTrigger`: Lower trigger voltage
- `upperTrigger`: Upper trigger voltage
- `logicOnLevel`: Logic high voltage
- `logicOffLevel`: Logic low voltage

### Inverting Schmitt Trigger (InvertingSchmittElm)
```
183 <x> <y> <x2> <y2> <flags> <slewRate> <lowerTrigger> <upperTrigger> <logicOnLevel> <logicOffLevel> [output voltage] [state]
```
- `slewRate`: Slew rate
- `lowerTrigger`: Lower trigger voltage
- `upperTrigger`: Upper trigger voltage
- `logicOnLevel`: Logic high voltage
- `logicOffLevel`: Logic low voltage

### Multiplexer (MultiplexerElm)
```
184 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits.
- `pin voltages...`: Voltage for each pin that has state=true

### Demultiplexer (DeMultiplexerElm)
```
185 <x> <y> <x2> <y2> <flags> <selectBits> [outputs]
```
- `flags`: 16 the outputs that are not selected are high
- `selectBits`: Number of select inputs
- `outputs`: a digit (1/0) per output

### Spark Gap (SparkGapElm)
```
187 <x> <y> <x2> <y2> <flags> <breakdown> <resistance>
```
- `breakdown`: Breakdown voltage.
- `resistance`: On-state resistance.

### Sequence Generator (SeqGenElm)
```
188 <x> <y> <x2> <y2> <flags> <bits> <data...> [position] [output]
```
- `bits`: Number of bits.
- `data...`: The bits, 32 per number, the first one lowest.
- `position`, `output`: Bits put out so far and the level of Q (1/0); written after the first of them.

### SIPO Shift Register (SipoShiftElm)
```
189 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### T Flip-Flop (TFlipFlopElm)
```
193 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### D Flip-Flop (DFlipFlopElm)
```
155 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### JK Flip-Flop (JKFlipFlopElm)
```
156 <x> <y> <x2> <y2> <flags> [bits] [pin voltages...]
```
- `bits`: Number of bits (if needsBits() returns true)
- `pin voltages...`: Voltage for each pin that has state=true

### AM Source (AMElm)
```
200 <x> <y> <x2> <y2> <flags> <carrierfreq> <signalfreq> <maxVoltage>
```
- `carrierfreq`: Carrier frequency
- `signalfreq`: Signal frequency
- `maxVoltage`: Maximum voltage

### FM Source (FMElm)
```
201 <x> <y> <x2> <y2> <flags> <carrierfreq> <signalfreq> <maxVoltage> <deviation>
```
- `carrierfreq`: Carrier frequency
- `signalfreq`: Signal frequency
- `maxVoltage`: Maximum voltage
- `deviation`: Frequency deviation

### DIAC (DiacElm)
```
203 <x> <y> <x2> <y2> <flags> <onresistance> <offresistance> <breakdown> <holdcurrent>
```
- `onresistance`: On resistance
- `offresistance`: Off resistance
- `breakdown`: Breakdown voltage
- `holdcurrent`: Holding current

### Data Recorder (DataRecorderElm)
```
210 <x> <y> <x2> <y2> <flags> <dataCount>
```
- `dataCount`: Number of data points to record

### Audio Output (AudioOutputElm)
```
211 <x> <y> <x2> <y2> <flags>
```
- Plays audio based on the input voltage. No parameters.

### VCVS (Voltage-Controlled Voltage Source) (VCVSElm)
```
212 <x> <y> <x2> <y2> <flags> <inputs> <expression> [<state>]
```
- `inputs`: Number of input pins.
- `expression`: The output function of the inputs `a`, `b`, …, escaped.
- `state`: Only when the expression reads the last step (`lastoutput`, `lasta`, `dadt`): the last output, then the last value of each input.

### VCCS (Voltage-Controlled Current Source) (VCCSElm)
```
213 <x> <y> <x2> <y2> <flags> <inputs> <expression> [<state>]
```
- As above.

### CCVS (Current-Controlled Voltage Source) (CCVSElm)
```
214 <x> <y> <x2> <y2> <flags> <inputs> <expression> [<state>]
```
- As above; an input is a pair of pins, `inputs` counts the pins.

### CCCS (Current-Controlled Current Source) (CCCSElm)
```
215 <x> <y> <x2> <y2> <flags> <inputs> <expression> [<state>]
```
- As above; an input is a pair of pins, `inputs` counts the pins.

### Controlled Voltage Source (ControlledVoltageElm)
```
431 <x> <y> <x2> <y2> <flags> <expression> [<state>]
```
- `expression`: The voltage from the first terminal to the second one, escaped. Reads the circuit by name: `v(label)`, `v(a,b)`, `v(voltmeter)`, `i(ammeter)`, `dvdt(name)`, `didt(name)`.
- `state`: Only when the expression reads the last step (`lastoutput`, `dvdt`, `didt`): the last output, then the last value of each name in the order of its first use, `?` for one without a last value.

### Controlled Current Source (ControlledCurrentElm)
```
432 <x> <y> <x2> <y2> <flags> <expression> [<state>]
```
- `expression`: The current from the first terminal to the second one, as above.

### Ohmmeter (OhmMeterElm)
```
216 <x> <y> <x2> <y2> <flags>
```
- Measures resistance. No parameters.

### Thermistor (NTC) (ThermistorNTCElm)
```
350 <x> <y> <x2> <y2> <flags> <r_nom> <t_nom> <beta>
```
- `r_nom`: Nominal resistance.
- `t_nom`: Nominal temperature.
- `beta`: Beta coefficient.

### Test Point (TestPointElm)
```
368 <x> <y> <x2> <y2> <flags> <meter>
```
- `meter`: Meter type (see Probe)

### Darlington Pair (DarlingtonElm)
```
400 <x> <y> <x2> <y2> <flags> <pnp> <beta>
```
- `pnp`: 1 for PNP, -1 for NPN.
- `beta`: Combined current gain.

### Comparator (ComparatorElm)
```
401 <x> <y> <x2> <y2> <flags> <slewRate> <hysteresis>
```
- `slewRate`: Slew rate.
- `hysteresis`: Hysteresis voltage.

### OTA (Operational Transconductance Amplifier) (OTAElm)
```
402 <x> <y> <x2> <y2> <flags> <gain>
```
- `gain`: Transconductance gain.

### Analog Multiplexer (AnalogMuxElm)
```
440 <x> <y> <x2> <y2> <flags> <selectBits> <r_on> <r_off> <threshold>
```
- `flags`: 2 = pulldown.
- `selectBits`: 1 to 6; there are 2^selectBits inputs.
- `r_on`, `r_off`: Resistances in ohms.
- `threshold`: Voltage above which a select pin is high.

### Gyrator (GyratorElm)
```
441 <x> <y> <x2> <y2> <flags> <width> <resistance>
```
- `width`: Distance of the second line of pins, negative above or to the left of the first one.
- `resistance`: Gyration resistance in ohms.

### Norton Amplifier (NortonAmpElm)
```
442 <x> <y> <x2> <y2> <flags> <maxOut> <minOut> <gbw> <volts0> <volts1> <gain>
```
- The fields and flags of the op-amp.

### Scope (In-Circuit) (ScopeElm)
```
403 <x> <y> <x2> <y2> <flags> <scope_data>
```
- This element embeds a scope directly into the circuit canvas.
- `scope_data`: A string representing the state of the embedded scope. It is a serialization of the scope's parameters, with spaces replaced by underscores. For example, it includes information about the trigger, time scale, and displayed waveforms.

### LED Array (LEDArrayElm)
```
405 <x> <y> <x2> <y2> <flags> <count> <led_data>
```
- `count`: Number of LEDs in the array.
- `led_data`: Data for each LED.

### Custom Transformer (CustomTransformerElm)
```
406 <x> <y> <x2> <y2> <flags> <inductance> <couplingCoef> <description> <coilCount> [coilCurrents...] [<tapCount> [<node> <offset>]... <windingResistance> [<gap> [<voltages>... [<resistances>...]]]]
```
- `inductance`: Inductance value
- `couplingCoef`: Coupling coefficient
- `description`: Description string (escaped)
- `coilCount`: Number of coils
- `coilCurrents...`: The present current of each coil
- `tapCount`, `node`, `offset`: nodes moved along the winding stack, and their distance from its start. A line without these fields is from the original program: it is drawn on the other side, with wider gaps ([SP_EMG_03_01](./elements-magnetics-transmission.sp.md#SP_EMG_03_01)).
- `windingResistance`: resistance of every winding, unless `resistances` follow
- `gap`: distance between two coils, when it is not 8 or voltages follow
- `voltages...`: the present voltage across each coil; written with trapezoidal integration (no flag 2) when one is not zero, and always when `resistances` follow
- `resistances...`: a resistance for each coil, in the order of the description ([SP_EMG_01_03](./elements-magnetics-transmission.sp.md#SP_EMG_01_03))

### Optocoupler (OptocouplerElm)
```
407 <x> <y> <x2> <y2> <flags> <ctr>
```
- `ctr`: Current Transfer Ratio.

### Stop Trigger (StopTriggerElm)
```
408 <x> <y> <x2> <y2> <flags> <level> <type> <delay> [<duration> <count>]
```
- `level`: Trigger voltage level.
- `type`: 0 stops when the voltage rises to the level, 1 when it falls to it.
- `delay`: Time from the crossing to the stop, in seconds.
- `duration`, `count`: How long the voltage must stay beyond the level, and which crossing stops; 0 and 1 when absent.

### Ideal Op-Amp (OpAmpRealElm)
```
409 <x> <y> <x2> <y2> <flags>
```
- An ideal op-amp with infinite gain. No parameters.

### Custom Composite Element (CustomCompositeElm)
```
410 <x> <y> <x2> <y2> <flags> <model_name>
```
- `model_name`: The name of the custom composite model to use.

### Audio Input (AudioInputElm)
```
411 <x> <y> <x2> <y2> <flags>
```
- Provides an audio signal from a file or microphone. No parameters.

### Crystal Oscillator (CrystalElm)
```
412 <x> <y> <x2> <y2> <flags> [CompositeElm parameters]
```
- Parameters depend on CompositeElm base class

### SRAM (SRAMElm)
```
413 <x> <y> <x2> <y2> <flags> [high_voltage] <address_bits> <data_bits> [runs...] -2
```
- `runs...`: the written cells, each run as `<address> <value> <value> ... -1`: the values from that address on.

### ROM (ROMElm)
```
443 <x> <y> <x2> <y2> <flags> [high_voltage] <address_bits> <data_bits> [runs...] -2
```
- The fields are those of the SRAM.

### Presettable Counter/Latch, 74177 (Counter74177Elm)
```
444 <x> <y> <x2> <y2> <flags> <bits> [high_voltage] <voltages of Q0...>
```
- `flags`: 2 single clock: bit 0 clocks the others, there is no CLK2.

### Up/Down Counter, 74192/74193 (Counter74193Elm)
```
445 <x> <y> <x2> <y2> <flags> <bits> [high_voltage] <voltages of Qn...Q0>
```
- `flags`: 2 decade counter (74192), always 4 bits.

### Ganged Multiplexer, 74157 (GangedMultiplexerElm)
```
446 <x> <y> <x2> <y2> <flags> [high_voltage] <count> [outputs]
```
- `flags`: 2 inverted outputs, 4 strobe pin.
- `count`: Number of multiplexers, 1 to 16.
- `outputs`: a digit (1 or 0) for each output, in the order of the pins; once they are known.

### Time Delay Relay (TimeDelayRelayElm)
```
414 <x> <y> <x2> <y2> <flags> <delay> <onCurrent> <offCurrent>
```
- `delay`: Time delay
- `onCurrent`: Turn-on current
- `offCurrent`: Turn-off current

### DC Motor (DCMotorElm)
```
415 <x> <y> <x2> <y2> <flags> <inductance> <resistance> <torqueConstant> <backEmfConstant>
```
- `inductance`: Motor inductance
- `resistance`: Motor resistance
- `torqueConstant`: Torque constant
- `backEmfConstant`: Back EMF constant

### Make-Before-Break Switch (MBBSwitchElm)
```
416 <x> <y> <x2> <y2> <flags> <position>
```
- `position`: Switch position

### Unijunction Transistor (UnijunctionElm)
```
417 <x> <y> <x2> <y2> <flags> <resistance> <ratio> <current> <gateVoltage>
```
- `resistance`: Interbase resistance (Rbb).
- `ratio`: Intrinsic standoff ratio (η).
- `current`: Emitter current.
- `gateVoltage`: Voltage at the gate.

### External Voltage Source (ExtVoltageElm)
```
418 <x> <y> <x2> <y2> <flags> <name>
```
- `name`: Name of the external voltage source.

### Decimal Display (DecimalDisplayElm)
```
419 <x> <y> <x2> <y2> <flags> [pin voltages...]
```
- `pin voltages...`: Voltage for each pin.

### Wattmeter (WattmeterElm)
```
420 <x> <y> <x2> <y2> <flags> <width> [mode]
```
Both lines pass through it.
- `width`: Distance of the second line, negative above or to the left of the first one.
- `mode`: `1` shows the average power; without the field the present power.

### Wattmeter with a Voltage Input (PowerMeterElm)
```
437 <x> <y> <x2> <y2> <flags> <width> [mode]
```
The current path lies between the two points (I+, I−), the voltage input beside it at the distance `width` (V+, V−). The fields are those of `420`.

### Counter (Alternate) (Counter2Elm)
```
421 <x> <y> <x2> <y2> <flags> <bits> [high_voltage] <voltages of Qn...Q0> <modulus>
```
- `modulus`: The number of states, 0 for all of them.

### Delay Buffer (DelayBufferElm)
```
422 <x> <y> <x2> <y2> <flags> <delay>
```
- `delay`: Propagation delay.

### Line (Graphical) (LineElm)
```
423 <x> <y> <x2> <y2> <flags> [<color> <thickness> <style> <arrows>]
```
- The optional fields are written only when one of them differs from the default `- 1 0 0`; the first three as those of a box, `arrows`: 0 none, 1 at the end, 2 at the start, 3 at both ends.
- A graphical line for annotation. No electrical properties.

### Data Input (DataInputElm)
```
424 <x> <y> <x2> <y2> <flags> <sequence>
```
- `sequence`: A string of '0's and '1's representing the data sequence.

### Relay Coil (RelayCoilElm)
```
425 <x> <y> <x2> <y2> <flags> <label> <inductance> <coilCurrent> <onCurrent> <coilR> <offCurrent> <switchingTime> <type> <state> <switchPosition> [<avgCurrent> <sinceTransition>]
```
- `label`: Name that joins the coil with its contacts, escaped.
- `inductance`, `coilR`: Inductance and resistance of the coil.
- `coilCurrent`: The present current of the coil.
- `onCurrent`, `offCurrent`: Currents at which the relay switches on and off.
- `switchingTime`: Delay in seconds.
- `type`: 0 normal, 1 on delay, 2 off delay, 3 latching, 4 set coil and 5 reset coil of a latching relay.
- `state`: 0 off, 1 switching on, 2 on, 3 switching off.
- `switchPosition`: Position of the contacts.
- `avgCurrent`, `sinceTransition`: The average current the coil decides by and the time since the last transition; written when the first is not zero.

### Relay Contact (RelayContactElm)
```
426 <x> <y> <x2> <y2> <flags> <label> <r_on> <r_off> <position>
```
- `flags`: 2 a normally closed contact, 4 IEC symbol.
- `label`: Name that joins the contact with its coil, escaped.
- `r_on`, `r_off`: Resistance of the closed and of the open contact.
- `position`: 0 closed, 1 open.

### Three-Phase Motor (ThreePhaseMotorElm)
```
427 <x> <y> <x2> <y2> <flags> <inductance> <resistance> <torque_constant> <back_emf_constant>
```
- `inductance`: Motor inductance.
- `resistance`: Motor resistance.
- `torque_constant`: Torque constant.
- `back_emf_constant`: Back EMF constant.

### Motor Protection Switch (MotorProtectionSwitchElm)
```
428 <x> <y> <x2> <y2> <flags> <setting>
```
- `setting`: Current setting for thermal protection.

### DPDT Switch (DPDTSwitchElm)
```
429 <x> <y> <x2> <y2> <flags> <position>
```
- `position`: Switch position.

### Cross Switch (CrossSwitchElm)
```
430 <x> <y> <x2> <y2> <flags> <position>
```
- `position`: Switch position (0 for straight, 1 for crossed).

### Polarized Capacitor (PolarCapacitorElm)
```
209 <x> <y> <x2> <y2> <flags> <capacitance> <voltageDiff> <initialVoltage> [<seriesResistance>] <maxNegativeVoltage> [<current>]
```
- `maxNegativeVoltage`: The largest reverse voltage.
- The others as for the capacitor.

### Labeled Node (LabeledNodeElm)
```
207 <x> <y> <x2> <y2> <flags> <name>
```
- `name`: The label or name for the node.

---

## Configuration and Model Definitions

Besides circuit elements, the export format includes lines for defining models, setting up scopes, and other configurations. These lines do not represent a visual component on the schematic but provide data for the simulation.

### Scope Settings
```
o [parameters...]
```
- `o`: Defines settings for a scope plot. The position of the scope is determined by its order in the file.
- `parameters...`: Parameters defining the scope's state and appearance, parsed by the `Scope.undump()` method: `element speed value flags scaleV scaleA position ...`. For an X/Y scope (flag 64) `scaleV` and `scaleA` are the scales of the X and the Y axis, whatever their units are. The bits `1<<24` and `1<<25` of `flags` show the peak-to-peak value and the phase angle.
- `o -1 p element speed ...`: a scope that plots a part of a subcircuit. The same fields follow; an element is its number, or a place such as `5.3.1`: element 5 of the circuit, its part 3, the part 1 of that one, all counted from 0. The value 100 + n is the voltage of pin n. Older versions leave such a scope out.

### Hint
```
h <type> <item1> <item2>
```
- `h`: Provides a hint to the UI, for example to highlight certain elements.
- `type`: The type of hint.
- `item1`, `item2`: Element identifiers for the hint.

### Custom Logic Model
```
! [model data...]
```
- `!`: Defines a custom logic model using `CustomLogicModel.undumpModel()`.
- `model data...`: The definition of the model.

### Diode Model
```
34 [model data...]
```
- `34`: Defines a model for a diode using `DiodeModel.undumpModel()`.
- `model data...`: The parameters for the diode model (e.g., from a SPICE .model line).

### Transistor Model
```
32 [name] [flags] [IS] [1/IKF] [ISE] [NE] [1/IKR] [ISC] [NC] [NF] [NR] [1/VAF] [1/VAR] [BR] [CJE VJE MJE CJC VJC MJC TF TR]
```
- `32`: Defines a model for a transistor using `TransistorModel.undumpModel()`.
- The names are those of SPICE; the knee currents and the Early voltages are written as their inverse, 0 for none.
- The last eight values (junction capacitances in F, potentials in V, grading coefficients, transit times in s) are written only when one of them differs from the default `0 0.75 0.33 0 0.75 0.33 0 0`.

### Adjustable Element
```
38 <element> F<flags> <edit item> <min> <max> <shared> <label> [<step>]
```
- `38`: Defines an adjustable value (slider) using `adjustableManager.addAdjustable()`.
- `element`: number of the element in the file, from 0; `edit item`: number of the value in its edit dialog.
- `flags`: 1 = the field `shared` is present (always written), 2 = logarithmic scale; the whole field may be missing in old files.
- `shared`: number of the slider this value shares, or -1.
- `step`: size of a step of the value, counted from `min`; written only when it is set.

### Custom Composite Model
```
. <name> <flags> <size_x> <size_y> <pin_count> (<label> <node> <position> <side>)... <node_list> <settings> [<sheet>]
```
- `.`: Defines a custom composite model (subcircuit) using `CustomCompositeModel.undumpModel()`.
- `node_list`: The parts, one per line (`\r`): the class name and the node of each pin; node 0 is the ground.
- `settings`: The parameters of the parts in the same order, escaped once more and separated by spaces.
- `sheet`: Where the parts stand and what joins them ([SP_ELB_02_08](./element-base.sp.md#SP_ELB_02_08)). Absent in files of older versions, which also skip it when they read a newer one.

### AFilter-Specific Data
```
% [data...]
? [data...]
B [data...]
```
- These prefixes are used for data specific to the `afilter` application and are ignored by the standard circuit simulator.

---

## Notes

- **ChipElm-based elements** (logic gates, flip-flops, counters, etc.) follow a common pattern: they may include a `bits` parameter if `needsBits()` returns true, followed by voltage values for each pin that has `state=true`.
- **GateElm-based elements** (AND, OR, NOR, etc.) include `inputCount`, current `outputVoltage`, and `highVoltage` parameters.
- All coordinates and values are in simulation units.
- Model names and text strings are escaped using `CircuitElm.escape()`.
- For exact implementation details, refer to the source code: each element class implements a `dump()` method and a `getDumpType()` method.

---

This manual has been verified against the actual source code implementation (as of June 2025). Each format corresponds exactly to what the respective `dump()` method outputs. This version includes all known circuit elements from the CircuitJS1 source code.

---

For implementation details and the most current information, see the source files in `src/com/lushprojects/circuitjs1/client/element`.
