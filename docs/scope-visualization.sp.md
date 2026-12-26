# Scope Visualization — Specification  {#SP_SCP}

> **Code:** SP_SCP
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-24
>
> **Concept:** [C_SCP](./scope-visualization.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), SP_RND, SP_MDS, SP_UTL, SP_DOC
> **Used by specs:** [SP_EDI](./canvas-editor.sp.md), [SP_MEN](./menus-actions.sp.md), SP_DSP, [SP_EDF](./element-definitions.sp.md)
> **Plan:** [scope-visualization.plan.md](./scope-visualization.plan.md)

## 01. Data Structures  {#SP_SCP_01}

### 01_01. ScopeManager state  {#SP_SCP_01_01}

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| scopes | Scope[20] | all null | Fixed-capacity slot array. |
| scopeCount | int | 0 | Active docked scopes. |
| scopeColCount | int[] | — | Per-column counts after `setupScopes`. |
| scopeSelected / scopeMenuSelected / menuScope | int | −1 | Selection indices. |

### 01_02. Scope state  {#SP_SCP_01_02}

Key fields: `scopePointCount` (pow2, default 128; grown to `nextPow2(rect.width)`); `position`, `speed`, `stackCount`; `rect`; visibility flags; `scale[UNITS_COUNT]`, `reduceRange[]`; trigger state (`triggerEnabled/Mode/Slope/Level/Holdoff/Position/Source`, `singleTriggered`, `singleFrozen*`, `lastTriggerTime`); history (`historyEnabled/Depth/CaptureMode/Source`, `Vector<HistoryFrame>`); `TriggerFrame`; `imageCanvas`; `fft`.

### 01_03. ScopePlot state  {#SP_SCP_01_03}

| Field | Type | Description |
|-------|------|-------------|
| elm | CircuitElm | Source element. |
| units | int | UNITS_V/A/W/OHMS. |
| value | int | VAL_* selector (voltage, current, R, VCE, …). |
| minValues[], maxValues[], sampleValues[] | double[scopePointCount] | Ring buffer: extremes and last sample of each column. |
| meanValues[], squareValues[] | double[scopePointCount] | Average of the value and of its square over the time of each column. |
| filled | int | Columns with samples, the present one included. |
| head | int | Number of the present column since the last reset; `ptr` is its place in the ring. |
| ptr | int | Write head; masked on advance. |
| scopePlotSpeed | int | Sim-steps per pixel column. |
| acAlpha | double | High-pass coefficient (`1 − 1/(1.15·speed·spc)`). |
| manScaleSet / manScale / manVPosition | — | Manual scale overrides. |

### 01_04. Flags & constants  {#SP_SCP_01_04}

Dump flags: `FLAG_YELM=32`, `FLAG_IVALUE=2048`, `FLAG_PLOTS=4096`, `FLAG_PERPLOTFLAGS=1<<18`, `FLAG_PERPLOT_MAN_SCALE=1<<19`, `FLAG_MAN_SCALE=16`, `FLAG_DIVISIONS=1<<21`, `FLAG_TRIGGER=1<<22`, `FLAG_HISTORY=1<<23`, `FLAG_SHOW_P2P=1<<24`, `FLAG_SHOW_PHASE=1<<25`. (Falstad's program has the last two at bits 22 and 23; the XML reader moves them.)

Trigger modes: AUTO=0, NORMAL=1, SINGLE=2. Slopes: RISING=0, FALLING=1. History capture: MANUAL=0, ON_TRIGGER=1. Units: V=0, A=1, W=2, OHMS=3, COUNT=4. `V_POSITION_STEPS=200`, `multa={2.0,2.5,2.0}`, `MIN_MAN_SCALE=1e-9`.

## 02. Contracts  {#SP_SCP_02}

### 02_01. ScopePlot.timeStep  {#SP_SCP_02_01}

    FUNCTION timeStep():
        v  = elm.getScopeValue(value)
        IF the ring is not in its start phase: dc = dc + (v - dc) * (1 - acAlpha)
        ELSE IF this is its first sample: dc = v
        v' = acCoupled ? v - dc : v
        dt = the length of this time step
        add v'*dt, v'^2*dt and dt to the sums of the column
        sampleValues[ptr] = v'; meanValues[ptr], squareValues[ptr] = sums / time of the column
        first sample of a new ring: minValues[ptr] = maxValues[ptr] = v', filled = 1
        ELSE widen minValues[ptr], maxValues[ptr] by v'
        IF simulator.t - lastUpdateTime >= maxTimeStep * scopePlotSpeed:
            ptr = (ptr + 1) & (scopePointCount - 1); filled = min(filled + 1, scopePointCount)
            all values of [ptr] = v' (squareValues: v'^2); clear the sums
            lastUpdateTime += maxTimeStep * scopePlotSpeed
            IF start phase: dc = level of all complete columns; end the phase when the ring is full

- **AC coupling starts settled.** In the start phase, until the ring is full for the first time, one level is removed from all columns, and it is found anew as columns arrive (the older ones are shifted). It is the average weighted by `sin²` over the columns so far, so a part of a period at the end does not shift it: a signal with or without a DC level is centred after about two periods, and nothing bent stays on the screen. The normal filter goes on from that level. A new start phase begins when the ring is emptied: Reset, another speed.
- Switching between AC and DC in the start phase shifts the columns already there; later they stay as they were recorded.
- **`filled`** counts the columns that hold samples. A ring that is resized keeps its newest columns; a full reset or another speed empties it. Columns that were never written are not drawn and not read.
- `CircuitJS1.resetSimulation()` empties the rings as the Reset button does.

### 02_02. Scope.findTriggerIndex  {#SP_SCP_02_02}

    FUNCTION findTriggerIndex(plot, pre, post):
        maxSearch = min(spc - 2, max(width*4, width + post + 2))
        FOR k in 1..maxSearch:
            cur  = sampleValues[(ptr - k) & mask]
            prev = sampleValues[(ptr - k - 1) & mask]
            IF edgeMatches(prev, cur, slope, level):
                triggerTime = timeOfSlot(k)
                IF triggerTime - lastTriggerTime < holdoff: CONTINUE
                RETURN (ptr - k) & mask
        RETURN null

### 02_03. ScopeManager.setupScopes  {#SP_SCP_02_03}

    FUNCTION setupScopes():
        prune scopes where needToRemove(); compact; normalise position
        colct = max(position) + 1
        widthBudget = canvasWidth - INFO_WIDTH * (1.5 if colct<=2 else 1.0)
        w = max(widthBudget / colct, 2 * margin)
        FOR each scope:
            stackCount = scopeColCount[col]
            unify speed across column (call resetGraph if changed)
            rect = (col*w, canvasHeight - h + row*colh, w - margin, colh)
            if rect changed: setRect(rect)
        IF scopeCount changed: renderer.setCircuitArea()

### 02_04. Readings  {#SP_SCP_02_04}

Max, Min, peak-to-peak (their difference), RMS, average, duty cycle and frequency (`ScopeReadings`) describe **one** trace: the selected one, else the first visible one. With more than one visible trace a square in its colour stands before each reading. They are taken from the columns the scope shows: the frame held by the trigger, else the ring; columns without samples do not count.

- **Period.** The middle of a column is `(min + max) / 2`; `mid` is the middle of the range of these middles, the band is 10 % of that range to either side. A period starts where the middle of a column rises through `mid`, and counts after the signal has been below the band and then above it. A column that holds more than half of the range was low and high: its last sample tells which it ended as, its average where the edge lies, so pulses and gaps of a column or two count wherever they fall. Other edges are interpolated. Edges closer than 2.5 columns to the one before are no new period: ringing, noise, a burst of a fast signal. Known limit: a square wave with ringing of over about 60 % of its step that lasts several columns can show twice its frequency.
- **After a transient.** When the columns shown give no period, or the last one ended over three periods and a third of the width ago, the newer half is looked at alone. It needs two periods and at least 5 % of the whole range. Max and Min stay those of all columns.
- **RMS, average, duty cycle** are integrals over all whole periods shown, of the averages stored per column, so pulses narrower than a column count with their real width. RMS is shown for voltage and current only.
- **Frequency** is the mean of the periods within 10 % or 1.5 columns of the median one. It is shown when they are at least three quarters of all: a transient or the valley of a modulated signal spoils only a few.
- **No reading but the extremes** without one whole period, for periods below 4 columns, for a range within rounding (1e-7 of the value), and when over 55 % of the columns hold more than half of the range: such a signal is too fast for the columns and could look like a slower one.
- **Phase angle** is a reading of two traces, shown when the scope has exactly two visible ones: a voltage against a current, whatever their order (positive when the current lags, as in a coil), or of two traces with one unit the second against the first (negative when the second lags, as the output of a low-pass filter). It is the difference of the angles of the first harmonic (`ScopeReadings.phase`) over the whole periods of the trace that has a frequency, over -180° up to 180°, to 0.1°. There is none without a frequency, when both have one and their periods differ by more than 10 % or 1.5 columns, and for a trace whose harmonic is below 1 % of its range.

### 02_05. Spectrum  {#SP_SCP_02_05}

The input of the FFT is `meanValues` of the first visible plot. The average over a column damps frequencies above the range of the spectrum; the middle of min and max, used before, is not linear and turned them into false low ones.

The height of a line is relative to the highest one, the DC line among them. "Log Spectrum" shows decibels: 0 dB at the top (also for a current of nanoamperes; below 1e-8 V or 1e-15 of another unit is taken as nothing), 80 dB down to the line above the frequencies, a grid line for each 20 dB (40 or 80 in a low scope). With either picture the cursor tells the level of the line under it to 0.1 dB, or "< -80 dB".

### 02_06. What a scope plots  {#SP_SCP_02_06}

- An element without a current of its own (output, logic output, audio output, voltmeter, test point) gets no current plot.
- `getCurrent()` of an SCR is the current of its anode, of a relay and a relay coil that of the coil, of a relay contact that of the contact; the power is that current times its voltage. The agent's readings use the same values.
- The channel and its AC/DC coupling can be chosen in the properties with an automatic scale too.

### 02_07. X/Y picture and its scale  {#SP_SCP_02_07}

- **Scale.** Without a manual scale each axis has its own one, the value at the edge of the picture (`XYScale`). It doubles until a new point is inside. It is halved, at once as often as needed, when the points of two windows in a row (the time the scope would show as a trace) need less than 45 % of it. An axis that had to grow again after that waits twice as many windows the next time, up to 256: a figure slower than the window soon keeps its scale. Windows with nothing above 1e-6 of the largest value seen, zero among them, change no scale.
- **Picture.** After a change of the scale the picture is drawn larger or smaller around the origin; it starts empty when a factor is below 1/16 or above 4. It has the size of the scope: another width resets the scope, another height empties the picture only.
- **Start.** A scope that becomes an X/Y one starts with the scales its traces had. Reset forgets the points seen, not the scales.
- **Files.** The text line of an X/Y scope has the scales of X and Y in the two fields that hold those of voltage and current otherwise, whatever the units are. JSON has them as `scales.x` and `scales.y`; files without these keys use `voltage` for X and `current` for Y.

### 02_08. Where things are drawn  {#SP_SCP_02_08}

- Traces, history, grid lines, the zero mark and the dot of the cursor are at the pixel nearest to the value. The dot is not drawn when the value is outside the scope.
- "Show Scale" always shows the time per division. With an automatic scale the vertical one is shown when all visible traces have one unit; traces of different units have no common grid.
- No trace is selected while the splitter above the scopes is dragged.
- The value at the cursor is that of the column shown, also in a frame held by the trigger; over an empty part of a trace there is none. The cursor stands under the mouse, also when the trigger finds another frame between two pictures.

### 02_09. Default settings  {#SP_SCP_02_09}

- "Save as Default" stores under `scopeDefaults`: `2 flags speed divisions`, the seven trigger and the four history fields of the text line, then for the first trace of each unit `unit plotFlags scalePerDivision position`. An automatic scale itself is not a setting. `1 flags speed`, written by older versions, is read too; a text with a field that cannot be read or is out of range counts as none.
- A new scope takes them, also one added with a chosen value; the scale and position of a trace only with a manual scale, and never the X/Y mode.
- A scope read from a file (text or JSON) does **not** depend on them: what the file leaves out has the value of the program. The scopes made by "Separate" have the settings of the one they come from.

### 02_10. Export of a scope  {#SP_SCP_02_10}

The menu of a scope, docked or in the circuit, saves what it shows as a file: Export As CSV, Export As Image (PNG), Export As SVG. The file is named `scope-yyyyMMdd-HHmmss`; the browser downloads it, the desktop program asks where to save it. An export is no history step and does not mark the circuit as changed; the scope looks the same after it.

- **CSV** (`ScopeExport`). UTF-8 with a byte order mark, commas, a point in numbers. One row for each pixel column that holds samples, of the frame held by the trigger, else of the ring. The first field is the simulated time in seconds at which the column begins (`Columns.startTime`, `step`), rounded to a ten-thousandth of a column. Three fields follow for each visible trace: average, min and max over the column. The name of a trace is the text of its element in a scope, or the label of the scope when it has only this trace, with the unit; a repeated name gets a number. A trace without samples in a column has empty fields. When only the spectrum is shown, the rows hold all traces of the scope, not the spectrum. An X/Y scope gives the two values over time.
- **Picture.** The scope in the colours of the screen, on black, or on white with Printable (an X/Y figure keeps its own background). It has no settings wheel, no cursor and no marks of the pointer, and no trace is selected. PNG has twice the size of the scope, SVG its size. The drawing is an offscreen one ([SP_AGA_02_08](./agent-api.sp.md#SP_AGA_02_08)): scale, time base and trigger stay as they are. The figure of an X/Y scope is a raster image in the SVG too.

### 02_11. A drag that measures  {#SP_SCP_02_11}

A press of the left button in a docked scope and a drag from there compare two points of a trace, until the button goes up.

- **Shown** above the scope: `Δt`, the time between the points and the frequency with that period, `Δ`, the difference of the values, then the value and the time at the cursor. A line and a dot mark the start. The difference goes from the earlier point to the later one, so the direction of the drag does not matter. The values are those of [§02_08](#SP_SCP_02_08): the highest ones of their columns.
- **The trace** is the one nearest to the press and stays selected. The mouse may leave the scope: it measures to its edge; outside the window the last place stays. A change of the document ends the measuring.
- **The start** stays on its point of the trace while the time goes on; with a trigger, at its time from the trigger. Once it has left the picture, only `Δt` is shown.
- An X/Y picture and a scope with a spectrum have no such drag. A scope in the circuit is moved by a drag, as before.
- It is no edit: no history step, no change of the circuit. State: `Scope.measuredScope`, set by `startMeasuring` from `CircuitEditor.onMouseDown`, cleared by the end of the gesture.

### 02_12. A part of a subcircuit  {#SP_SCP_02_12}

Purpose: a scope can show what goes on inside a running subcircuit, seen with "Look Inside" ([SP_EDI_02_14](./canvas-editor.sp.md#SP_EDI_02_14)).

- **What can be plotted.** A part, with the same values as an element of that type in the circuit. A wire or a label of the sheet: the solver has no such element, so the plot is the voltage of the pin its net takes its voltage from, value `VAL_PIN + n` (100 + the number of the pin). A net without a pin of a part, or on ground, has nothing to plot.
- **The place** (`PartPath`): the element of the circuit, then the number of the part in it, and so on inward, all from 0 in the order of the definition. A `ScopePlot` finds it for its element when it is made. `getCircuitElm()` is the element of the circuit the plot belongs to: the plotted one itself, or the subcircuit around it.
- **Parts that are built anew** (another setting, an edited definition). Before each frame, and before a save, a plot takes the part that is at its place now, when that is of the same class; else the plot goes, as that of a deleted element.
- **Names.** The text of such a plot starts with the names of the subcircuits, from the circuit inward: `adder › inverter: …`. A pin is `pin 2`, counted from 1.
- **Under the pointer.** A scope of a part highlights the part while it is shown, else its subcircuit.
- **Text file.** A line with such a plot is `o -1 p <the usual fields>`, and each element number in it may be a place: `5.3.1`. Older versions of this program and Falstad's take -1 for "no element" and leave the scope out; with a place in the usual field they would plot another element. The same after `403`, with `_` between the fields; the settings of a `403` line are read after the last line, as the elements they name can stand after it. A place or a pin that is not there, for any plot of the line: the whole line is left out and reported as one that could not be read, since the length of its other fields depends on the plot.
- **JSON.** `element` is the ID of the subcircuit, `part` of the plot the list of numbers. A plot whose part or pin is not there is left out; a scope that loses all its plots so is left out with a warning.
- **Agent API.** `getCircuit` lists such a view as `{element, part, quantity?}`, of a pin as `{element, part, pin}` (post number from 0), and `importCircuit` takes these back; `removeScope` and `delete` of the subcircuit take it away.

## 03. Validation Rules  {#SP_SCP_03}

- `scopePointCount` is always a power of two; 512 before the first layout.
- All columns of a ring have one length. After a change of the time step the scope starts anew: with the next frame, or with the next step when that comes first.
- Columns are numbered from the last reset on (`ScopePlot.head`). A column the ring has overwritten counts as empty: a trigger event that is almost a ring old is shown, and exported, without the columns before it that are gone. A frame held by the trigger is not taken again once columns of it are gone, and stays when a trace is removed.
- An X/Y scope and a spectrum do not use the time base of a trigger.
- `ptr < scopePointCount` always holds post-advance (mask enforces).
- `scopes.length == 20` invariant.
- `triggerEnabled` implies `!showFFT && !plot2d && !plotXY`.
- AC coupling only valid for `UNITS_V`.

## 04. State Transitions  {#SP_SCP_04}

Trigger lifecycle:

| From | To | Trigger | Side effect |
|------|----|---------|-------------|
| AUTO, no trigger | rolling | per frame | null override |
| NORMAL, found trigger | frozen | trigger edge | capture TriggerFrame |
| NORMAL, lost trigger | held | per frame | retain last TriggerFrame |
| SINGLE, found first trigger | locked | trigger edge | singleTriggered=true; freeze |
| SINGLE, locked | armed | rearmSingleTrigger() | clear triggerFrame |

## 05. Verification Criteria  {#SP_SCP_05}

### 05_01. Functional  {#SP_SCP_05_01}

| Contract | Scenario | Input | Expected |
|----------|----------|-------|----------|
| ScopePlot.timeStep | many sim steps | `scopePlotSpeed=10` | one ptr advance per 10 samples |
| findTriggerIndex | rising slope crossing | pre=10, post=100 | returns index of crossing |
| setupScopes | 2 scopes position=0 | — | side-by-side columns |
| FFT | pure sine 1 kHz | voltage plot | magnitude peak near 1 kHz bin |
| level of a line | two tones, 5 V and 0.5 V | cursor on the second | about -20 dB (§02_05) |
| phase angle | RC, RL at 160 Hz | voltage and current of the part | -90°, 90° (§02_04) |
| drag that measures | both ways, beyond the edge, running, trigger | live scenario `scope_measure` | §02_11 |

### 05_02. Invariants  {#SP_SCP_05_02}

| Invariant | Verification |
|-----------|--------------|
| Ring mask correctness | `(idx) & mask == idx mod spc` |
| 0-Hz suppression in FFT | first bin magnitude ≈ 0 for AC-only input |

### 05_03. Edge Cases  {#SP_SCP_05_03}

| Case | Input | Expected |
|------|-------|----------|
| dock beyond 20 | addScope call | silently dropped |
| scopeTimeStep mismatch | maxTimeStep changed | resetGraph() on next draw |
| all plots removed | elm deletion | scope pruned in setupScopes |
| two traces, 5 V sine and 1 V sine at 10 V | none selected | Max 5 V, RMS 3.54 V |
| just loaded or reset | 5 V with a small sine | Min is not 0; readings appear with the first whole period after the signal has been low |
| viewing WireElm | any scope | canDelayWireProcessing() = false |
| run started right after a load, before a frame | text or JSON file with a scope | the plots have buffers, the run goes on |
| X/Y scope, 100 V in the first period, 2 V after | automatic scale | the figure fills the scope again after some windows |
| manual scale switched on in the first scope of a session | — | 8 divisions, a finite scale |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-12-24 | §02_04–02_06 new: readings of one trace over whole periods, the spectrum from column averages, currents of SCRs and relays. §02_01: column averages, `filled`, AC coupling that starts settled. |
| 2026-12-24 | §02_07–02_09 new: the scale and the picture of X/Y scopes, positions to the nearest pixel, "Show Scale" with several units, all settings in "Save as Default". |
| 2026-12-25 | §05_03: a scope read from a text line has its buffers at once. |
| 2026-12-25 | §03: columns of one length, numbered columns, no trigger time base for X/Y. |
| 2026-12-25 | §02_08: the value at the cursor. |
| 2026-12-25 | §02_10 new: a scope is saved as CSV, PNG or SVG from its menu. |
| 2026-12-25 | §02_11 new: a drag measures time and value. §02_04: peak-to-peak, phase angle. §02_05: levels in dB. §02_08: the cursor stays under the mouse with a trigger (task_20261225_234554_scope-measure). |
| 2026-12-26 | §02_12 added: a part of a subcircuit (task_20261226_110000_subcircuit-scopes) |
