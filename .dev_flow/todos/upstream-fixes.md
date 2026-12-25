# Todo details: upstream fixes missing here

> Details of the rows «Upstream: fixes» of the [register](_index.md). Status lives in the register.
> **Created:** 2026-12-24 · **Source:** pfalstad/circuitjs1, all 922 commits after our base `943b76fa` ([adoption note](../../docs/ext_adoption/pfalstad-circuitjs1.md))

## Common to all records

- **Evidence.** Found by comparing code; every location and commit was checked, **nothing was reproduced in the app** unless a record has a status note. Reproduce first; a row that does not show in the app is dropped with that reason.
- **Commits** are in `ext_repos/pfalstad-circuitjs1` (`git show <hash>`). Upstream reads `volts[i]`, `x`, `y`; here it is `getNodeVoltage(i)` and `geom()`.
- **Paths** are relative to `src/main/java/com/lushprojects/circuitjs1/client/`; line numbers as of `96bd6fa`.
- **Effort:** S — one or two classes; M — several.
- **Route:** `fix`. **Scope:** Standard unless said otherwise.

## Wave 1 — wrong results, lost work

### TD_20261224_093025_models-overwritten — Models are replaced or lost without a word

- **Return trigger:** next; before the next packaged release.
- **Relevant docs:** [C_SHM](../../docs/shared-models.concept.md) · [C_IOF](../../docs/io-framework.concept.md) · [C_DSP](../../docs/dialog-specialized.concept.md)
- **Status note:** rows 1, 2 and 4–7 done on 2026-12-24 in [task_20261224_093730_models-overwritten](../tasks/task_20261224_093730_models-overwritten.md): models belong to the circuit ([C_SHM_DEC_01](../../docs/shared-models.concept.md#C_SHM_DEC_01)). Row 3 (a missing subcircuit definition) done on 2026-12-25 in [task_20261225_101200_missing-subcircuit](../tasks/task_20261225_101200_missing-subcircuit.md).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| Opening or pasting a circuit whose subcircuit has the name of another existing one replaces it; elements in other tabs change too. The guard exists only for agent imports | `CustomCompositeModel.undumpModel` (152–168), `TextCircuitImporter.keepExistingModel` (278) | `75ecc9d4` | M | high for subcircuits, medium for the other model types |
| Create Subcircuit with an existing name replaces the old model without asking; with "save" unticked it also deletes the saved copy | `EditCompositeModelDialog.enterPressed` (216–225), `CustomCompositeModel.setName` (62) | `d034adb9` | S | high |
| A circuit whose subcircuit definition is missing loses that element on opening; the next Save makes it final | `CustomCompositeElm.updateModels` (192), `setPoints` reads `model.sizeX` | `10df8473` | M | high |
| A saved subcircuit that uses a custom diode or transistor model falls back to the default model after a restart | `CustomCompositeModel.initModelMap` (82–101) parses only the first line | `c536d9ac` | S–M | medium–high |
| One damaged stored subcircuit can stop the loading of all the others | `CustomCompositeModel.initModelMap`: no per-entry `try` | `ef644ee5` | S | medium |
| A transistor model saved with an empty name is never registered | `EditTransistorModelDialog` (21–22), `TransistorModel` (279); the same item is [PL_DSP backlog #1](../../docs/dialog-specialized.plan.md#backlog) | `960ff8cb` | S | high |
| A subcircuit placed with the "default" model offers no model choice and shows its name as "efault" | `CustomCompositeElm` (240, 270, 299) test `builtin` | `7a13ac27`, `32f5a4b2` | S | high |

### TD_20261224_093025_chip-input-sampling — Chips read their inputs on every Newton iteration

- **Return trigger:** next; before the next packaged release.
- **Relevant docs:** [C_ECH](../../docs/elements-chips.concept.md) · [C_ELS](../../docs/elements-logic-sequential.concept.md) · [C_SIM](../../docs/simulator-engine.concept.md)
- **Status note:** done on 2026-12-24 in [task_20261224_104626_chip-input-sampling](../tasks/task_20261224_104626_chip-input-sampling.md) ([SP_ECH_02_03](../../docs/elements-chips.sp.md#SP_ECH_02_03)).
- **Notes:** Related: TD_20261005_220500_run-rng-determinism (random settling of latches).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| Inputs are sampled and `execute()` runs on every iteration of a time step instead of once at its start | `ChipElm.doStep` (379), `CustomLogicElm.doStep` (145), `PhaseCompElm.doStep` (66) | `a8bfdc6a` | M | high |
| After load and then Reset, a clocked chip skips its first step | `ChipElm.reset` (403) clears `primeClockAfterLoad` but not `justLoaded` | `08541e45` | S | high, small effect |

### TD_20261224_093025_newton-convergence — Wrong convergence of controlled sources, triodes and transistors

- **Return trigger:** next; before the next packaged release.
- **Relevant docs:** [C_SIM](../../docs/simulator-engine.concept.md) · [C_ESRC](../../docs/elements-sources.concept.md) · [C_ETR](../../docs/elements-transistors.concept.md) · [C_EOA](../../docs/elements-opamps-analog.concept.md)
- **Status note:** done on 2026-12-24 in [task_20261224_111329_newton-convergence](../tasks/task_20261224_111329_newton-convergence.md) ([SP_EOA_02](../../docs/elements-opamps-analog.sp.md#SP_EOA_02), [SP_ETR_03](../../docs/elements-transistors.sp.md#SP_ETR_03)).
- **Notes:** Skill: `.dev_flow/skills/simulator/newton-raphson-loop.md`.

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| CCVS and CCCS declare convergence too early and output a wrong value | `CCVSElm.doStep` (98–151), `CCCSElm.doStep` (94–160) | `7482a1e0` | S | high |
| Triode: `Gds` and `gm` are swapped, so the iteration is slow or fails | `TriodeElm` (215–216) | `0bd2dbb2` | S | high |
| A hard-to-converge part causes false current spikes in unrelated transistors | `TransistorElm` (352, 355, 718) use the global `subIterations`; keep our panic levels | `9cef78fe` | S | medium for the visible effect |
| An op-amp output that drives a junction into an ideal source gives a singular matrix | `OpAmpElm.stamp` (241–244) | `22e4accb` | S | medium–high; our stabilizers may change the symptom |

### TD_20261224_093025_state-after-load — Saved state is lost or misread after load and undo

- **Return trigger:** next; before the next packaged release.
- **Relevant docs:** [C_ELS](../../docs/elements-logic-sequential.concept.md) · [C_ETR](../../docs/elements-transistors.concept.md) · [C_IOF](../../docs/io-framework.concept.md) · [C_UND](../../docs/commands-undo.concept.md)
- **Status note:** done on 2026-12-24 in [task_20261224_121000_state-after-load](../tasks/task_20261224_121000_state-after-load.md) ([SP_ECH_02_03](../../docs/elements-chips.sp.md#SP_ECH_02_03), [SP_ETR_02_04](../../docs/elements-transistors.sp.md#SP_ETR_02_04)).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| Latch, SIPO and PISO registers take new data right after a load or an undo when the clock input is high | `LatchElm` (80), `SipoShiftElm` (98), `PisoShiftElm` (123): no `skipExecuteAfterLoad` | `b725b567` | S | high |
| A circuit that holds state in MOSFETs comes back in an arbitrary state; JSON keeps it, text and undo do not | `MosfetElm.dump` (181) writes only `vt, beta` | `d46fad03` | S–M | high |
| A counter or flip-flop counts once more after a text load when its high clock arrives a step late (through a logic chip or an analog switch); JSON with state is right. Reproduced 2026-12-24: 4 → 5 | `ChipElm.skipExecuteAfterLoad`: the guard ends after one step and takes the still low clock as the previous level | — (found in review) | S | high |
| Load while stopped, then save or undo before running: the state of gates and transistors is lost | constructors of `GateElm` (64–72) and `TransistorElm` (74–82) | `dd31de58` | S | high |

### TD_20261224_093025_source-frequency — Changing the frequency makes the waveform jump

- **Return trigger:** next; before the next packaged release.
- **Relevant docs:** [C_ESRC](../../docs/elements-sources.concept.md) · [C_WFM](../../docs/waveforms.concept.md)
- **Status note:** done on 2026-12-24 in [task_20261224_132307_source-frequency](../tasks/task_20261224_132307_source-frequency.md) ([SP_WFM_03_04](../../docs/waveforms.sp.md#SP_WFM_03_04)).
- **Notes:** Not an upstream fix: restore the behaviour of 943b76fa. Close the matching item of the [PL_WFM backlog](../../docs/waveforms.plan.md#backlog) (`freqTimeZero` only resets on `reset()`). A dialog in the middle of a slider drag needs a decision.

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| The waveform jumps when the frequency is edited or moved by a slider | `element/waveform/*Waveform.setEditValue`: only `frequency = ei.value` | base `943b76fa` `VoltageElm.setEditValue` | S | high |
| A frequency too high for the time step is accepted silently; the original offered to shorten the time step | the same place | the same | S | high |

### TD_20261224_093025_render-freeze — One failing element freezes the canvas

- **Return trigger:** next; before the next packaged release.
- **Relevant docs:** [C_RND](../../docs/rendering-primitives.concept.md) · [C_EDI](../../docs/canvas-editor.concept.md)
- **Notes:** Do the first row even if the rest waits.

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| The canvas stops refreshing after an exception in `draw()` | `CircuitRenderer.repaint` (202–210): `needsRepaint` stays true; `drawElements` (338–354) has no `catch` | `df2f474c` | S | high |
| The red element that stopped the simulation can be hidden by elements drawn after it | `CircuitRenderer.drawElements` | `dbbdb891` | S | medium |
| The "(N x)" speed next to the time is a prediction, not the measured speed | `CircuitRenderer` (565) | `928e5594`, `16e2ea0e` | S | high |
| The first info line of transistors, MOSFETs and JFETs is cut off at the end | `TransistorElm` (560), `MosfetElm` (577) | `ab852472`, `23a457d2` | S | cosmetic |

## Wave 2 — visible defects of everyday work

### TD_20261224_093025_subcircuit-inner — Subcircuits with some elements fail

- **Return trigger:** after the first wave of fixes, or the next change to `CompositeElm`.
- **Relevant docs:** [C_ELB](../../docs/element-base.concept.md) · [C_ESW](../../docs/elements-switches.concept.md) · [C_ELC](../../docs/elements-logic-combinational.concept.md)
- **Status note:** done on 2026-12-24 in [task_20261224_144800_subcircuit-inner](../tasks/task_20261224_144800_subcircuit-inner.md) ([SP_ELB_02_06](../../docs/element-base.sp.md#SP_ELB_02_06)). Row 3: the editor cannot make such a subcircuit since task_20261224_093730; a file with one loads without that element, as with a missing definition.

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| Exception in a subcircuit with a DPDT switch, a cross switch or a Schmitt-input gate | arrays created only in `setPoints`: `DPDTSwitchElm` (78), `CrossSwitchElm` (70), `GateElm` (103) | `2b566166` | S | high |
| A subcircuit with two pins on one inner node is refused | `CustomCompositeModel` (356) | `aad03bd1` | M | high |
| A subcircuit that contains itself: unknown result | no guard in `CustomCompositeElm.applyModel`, `CompositeElm.loadComposite` | `9f567f18` | S | **try first** |

### TD_20261224_093025_drag-and-selection — Dragging and selecting picks the wrong elements

- **Return trigger:** after the first wave of fixes, or the next change to `CircuitEditor`.
- **Relevant docs:** [C_EDI](../../docs/canvas-editor.concept.md) · [C_UND](../../docs/commands-undo.concept.md)
- **Status note:** done on 2026-12-24 in [task_20261224_151300_drag-and-selection](../tasks/task_20261224_151300_drag-and-selection.md) ([SP_EDI_02_05](../../docs/canvas-editor.sp.md#SP_EDI_02_05)). Leaving the canvas does not end a drag, unlike upstream: it ends with the release of the button, wherever that is.

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| On Windows a right-click clears the selection, so Cut / Copy / Flip acts on one element | `CircuitEditor.onMouseUp` (785): no button check | `14ba83fe` | S | high (Windows) |
| Releasing the button outside the canvas leaves the drag active | `CircuitEditor.onMouseOut` (869); the fix must also end the undo gesture | `f29b0340` | S | high |
| Drag Row and Drag Column pick up every element they pass and merge rows | `CircuitEditor.dragRow` / `dragColumn` (314–358) | `8b4a2a28` | S | high |
| **Regression of this fork:** a non-horizontal element can be dropped exactly onto another | `CircuitElm.allowMove` (767): `cg.getY2() == ny` must be `ny2` | base `943b76fa` | S | high |
| A selection cannot move onto a spot that one of its own elements leaves | `CircuitElm.allowMove` | `846e21f9` | S | high |
| Dragging from a docked scope into the circuit moves the plotted element | `CircuitEditor` (192, 539) | `3d620ab7` | S | medium–high |
| While a new element is drawn, the one under the start point stays highlighted | `CircuitEditor.mouseDragged` (210); use the later version | `130b1267` (not `1a4c0eeb`) | S | cosmetic |

### TD_20261224_093025_edit-dialog-input — Dialogs drop what the user typed

- **Return trigger:** after the first wave of fixes, or the next change to `EditDialog`.
- **Relevant docs:** [C_DIN](../../docs/dialog-info.concept.md) · [C_EIC](../../docs/edit-info-contract.concept.md) · [C_WFM](../../docs/waveforms.concept.md)
- **Status note:** done on 2026-12-24 in [task_20261224_153357_edit-dialog-input](../tasks/task_20261224_153357_edit-dialog-input.md) ([SP_EIC_02_02](../../docs/edit-info-contract.sp.md#SP_EIC_02_02)). Also fixed there: `3,3k` was read as 33k, and OK handed over lists nobody had touched. The scope properties dialog still ignores what it cannot read.

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| A value with a lowercase exponent (`4.416e-8`) is ignored | `EditDialog.parseUnits` (287) | `93685686` | S | high |
| Unreadable and out-of-range values are dropped with no message | `EditDialog.apply`: `catch … /* ignored */`; per-element guards | `07edc75b`, `31c8f28f` | M | high; closer to an improvement |
| "rms" means peak/√2 for every waveform, which is wrong for all but sine | `EditDialog` (198–201, 239–241) | `53ad9fad` | S–M | high |
| MOSFET: switching "Show Bulk" also changes "Digital Symbol" or "Simulate Body Diode" | `EditDialog.itemStateChanged` (290–314) with `MosfetElm.setEditValue` row 4 | `f1e167a9` (idea only) | S | high; other dialogs not checked |
| A context menu near the edge of the window is partly off-screen | `MenuManager` (926, 942) | `61e3edde` | S | high |

### TD_20261224_093025_element-defects — Small defects of single elements

- **Return trigger:** after the first wave of fixes, or the next change to one of the elements.
- **Relevant docs:** [C_ECH](../../docs/elements-chips.concept.md) · [C_ESW](../../docs/elements-switches.concept.md) · [C_EEM](../../docs/elements-electromechanical.concept.md) · [C_EOA](../../docs/elements-opamps-analog.concept.md) · [C_EIO](../../docs/elements-io-probes-meters.concept.md)
- **Notes:** The rows are independent: split at pickup if one grows. The DC motor (369866c7, cebc832d: one constant instead of K and Kb) is left out: it would remove the JSON parameter `back_emf_constant`, a product decision.
- **Status note:** done on 2026-12-24 in [task_20261224_161000_element-defects](../tasks/task_20261224_161000_element-defects.md) ([SP_ECH_01_04](../../docs/elements-chips.sp.md#SP_ECH_01_04), [SP_EDS_02_04](../../docs/elements-diodes-semis.sp.md#SP_EDS_02_04)). Also fixed there: the optocoupler could not be placed or loaded at all, JSON lost the contents of an SRAM, and OK without a change cleared the state of a chip.

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| SRAM always outputs 5 V, whatever the logic voltage | `SRAMElm` (259) | `30efaefe` | S | high |
| SRAM contents: one bad number silently drops the rest of its line after the old contents were cleared | `SRAMElm.setChipEditValue` | `0c385f52` | S | high |
| A binary file loads one byte per address into an SRAM with more than 8 data bits | `SRAMLoadFile` | `ef7ecf86` | S | high |
| (done in task_20261224_144800_subcircuit-inner) A DPDT switch with more than two poles checks the connections of the first two only | `DPDTSwitchElm.getConnection` (216) | `475cf19a` | S | high |
| A three-phase motor resets its coil currents at every stamp | `ThreePhaseMotorElm.stamp` (207–211) | `bf141c9b` | S | high |
| An optocoupler takes the diode model last used elsewhere, so a circuit can behave differently between sessions | `OptocouplerElm` (17), `DiodeElm` (55); the inner transistor has the same pattern | `82887584` | S | high |
| LED array pixels stay lit for seconds, and Reset does not clear them | `LEDArrayElm` (173) | `20a5a62f`, `cafdfecb`, `8e23b606`, `fdcd6602` | S | high |
| OK in the dialog of a decimal display resets it to 0 while stopped; many bits run over the chip edge | `DecimalDisplayElm.setChipEditValue`, `setupPins` | `e1a19103`, `75cc6d85` | S | high |
| An empty or non-numeric file in Data Input stops the simulation with an exception | `DataInputElm` (112, 183–203) | `c8c04a84` | S | high |
| An old text op-amp without a gain value gets gain 0 | `OpAmpElm` (82–84) | `a6d692e4` | S | high; rare |
| A tapped transformer with a spacing below the editor's minimum jumps up at the first step of a column drag (y 352 to 288) | `TappedTransformerElm.movePoint` | — (found in review of task_20261224_151300_drag-and-selection) | S | reproduced |
| Current dots of an analog switch may stand still after load | `AnalogSwitchElm` (152) | `9f122864` | S | **try first**; a two-line guard |

### TD_20261224_093025_meters-time — Meters measure by the clock of the computer

- **Return trigger:** after the first wave of fixes, or the next change to `ProbeElm` / `TestPointElm`.
- **Relevant docs:** [C_EIO](../../docs/elements-io-probes-meters.concept.md)
- **Notes:** The same task can add the average voltage (591a3892).
- **Status note:** done on 2026-12-24 in [task_20261224_163000_meters-time](../tasks/task_20261224_163000_meters-time.md) ([SP_EIO_02_01](../../docs/elements-io-probes-meters.sp.md#SP_EIO_02_01)), with the average voltage. The frequency was computed nowhere, and Reset kept the old readings.

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| Frequency, period and pulse width are wrong unless the simulation runs in real time | `ProbeElm` (265–291), `TestPointElm` (252–278): `System.currentTimeMillis()` | `fd89bfd3` | S | high |
| Ringing may break the RMS and the period of the meters | `stepFinished` of `ProbeElm`, `AmmeterElm`, `TestPointElm` | `b892a654` | S | **read first** |

### TD_20261224_093025_scope-measurements-fix — Scope readings are wrong

- **Return trigger:** after the first wave of fixes, or the next change to `Scope`.
- **Relevant docs:** [C_SCP](../../docs/scope-visualization.concept.md) · [C_MDS](../../docs/math-dsp.concept.md)
- **Notes:** The current row also affects the readings of the Agent API.
- **Status note:** done on 2026-12-24 in [task_20261224_165700_scope-measurements](../tasks/task_20261224_165700_scope-measurements.md) ([SP_SCP_02_04](../../docs/scope-visualization.sp.md#SP_SCP_02_04)).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| Combined scope: Max / Min are taken over all plots but labelled as the first; RMS, average and duty cycle are wrong or missing | `Scope` (1501–1505, 1996, 2064, 2075) | `b892a654` | M | high |
| The frequency flickers after Reset and is wrong for signals centred on 0 V or with a low duty cycle | `CircuitMath` (221–236) | `cfe65d50`, `3b43a49e` | S | high |
| The spectrum shows frequencies above its range as false low ones | `Scope` (1188) | `2682c191` | S | high |
| The current of an SCR, a relay, a relay coil or a relay contact always reads 0 | no `getCurrent()` in `SCRElm`, `RelayElm`, `RelayCoilElm`, `RelayContactElm` | `0bd2dbb2`, `72a705bc` | S | high |
| An AC-coupled trace starts with a long transient and keeps old filter state after Reset; the choice is hidden in auto scale | `ScopePlot` (81, 120), `ScopePropertiesDialog` (840) | `a5c29008` | S | high |
| A scope on a test point gets a useless current trace | `Scope` (942) | `04e0ed64` | S | high |

### TD_20261224_093025_stop-trigger — The stop trigger fires at once

- **Return trigger:** after the first wave of fixes, or a user report.
- **Relevant docs:** [C_EIO](../../docs/elements-io-probes-meters.concept.md)
- **Notes:** Upstream added options in the same code: a required count (d79243dc) and a minimum duration (dbe055e3). Take them in the same task. Agent runs end with `stop_trigger`: keep that contract.
- **Status note:** done on 2026-12-24 in [task_20261224_174300_stop-trigger](../tasks/task_20261224_174300_stop-trigger.md) ([SP_EIO_02_04](../../docs/elements-io-probes-meters.sp.md#SP_EIO_02_04)).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| Stops right after a load or a Reset | `StopTriggerElm.stepFinished` (104–117): no "armed" state | `29cb42cc` | S | high |
| After it fires, Run stops again at once | the same place | `d79243dc` | S | high |

## Wave 3 — with the next change to the area

### TD_20261224_093025_flip-geometry — Flipping and dragging draw some elements wrong

- **Return trigger:** the next change to these elements, or a user report.
- **Relevant docs:** [C_ETR](../../docs/elements-transistors.concept.md) · [C_ESW](../../docs/elements-switches.concept.md) · [C_ECH](../../docs/elements-chips.concept.md)
- **Notes:** Both the JFET and the triode need a flag so that old files keep their look.
- **Status note:** done on 2026-12-24 in [task_20261224_175200_flip-geometry](../tasks/task_20261224_175200_flip-geometry.md) ([SP_EDI_02_06](../../docs/canvas-editor.sp.md#SP_EDI_02_06)).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| Mirroring a circuit with a JFET breaks its drain and source connections | `JfetElm.setPoints` (128) ignores `FLAG_FLIP` | `a052faf2` | S | high |
| After one of two linked SPDT switches is flipped, they take opposite positions | `Switch2Elm.toggle` (167–179), `flipX/Y/XY` (252–265) | `e75271fe` (completes `9e618af8`) | S | high |
| A triode dragged right to left is upside down and cannot be flipped | `TriodeElm.setPoints`, `canFlipX/Y` (280) | `f43f1169` | S | high |
| A new chip keeps an invisible second end far to the right | `ChipElm` (243) | `640ac37a` | S | medium for the effect |
| Any top or bottom pin shrinks all side labels of a chip | `ChipElm` (129–147) | `5fdacaad` | S | cosmetic |

### TD_20261224_093025_scope-display-fix — The scope picture is wrong or lost

- **Return trigger:** the next change to `Scope`, or a user report.
- **Relevant docs:** [C_SCP](../../docs/scope-visualization.concept.md)
- **Status note:** done on 2026-12-24 in [task_20261224_183200_scope-display](../tasks/task_20261224_183200_scope-display.md) ([SP_SCP_02_07](../../docs/scope-visualization.sp.md#SP_SCP_02_07)).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| An X/Y or V-vs-I scope made taller keeps the old image height | `Scope.setRect` (884–892) | `a0f1f3c5`, `e5b39db0` | S | high |
| The scale of an auto-scaled X/Y scope is lost on save and reload | `Scope.dump` writes `scale[]`, drawing uses `scaleX/scaleY` | `9a637f50` | S | high for text; JSON not checked |
| X/Y auto-scale only grows, so one transient leaves the trace tiny | `Scope` (1076–1084) | `f81dcafd` | M | high; partly an improvement |
| "Show Scale" shows nothing in auto scale with voltage and current together | `Scope.drawScale` (2015) | `732031c2` | S | high |
| "Save as Default" ignores scale, position, coupling and trigger settings | `Scope` (2621) | `54ed3080` | S–M | high |
| The cursor dot is drawn outside the scope for off-scale values | `Scope.drawCursor` | `1f504874` | S | high |
| Traces are up to one pixel off | `Scope` (1785, 1817): truncation instead of rounding | `3434e873` | S | high |
| A plot is highlighted while the splitter is dragged | `CircuitRenderer` (516) | `19974216` | S | cosmetic |

### TD_20261224_093025_wheel-and-zoom — The mouse wheel acts on the wrong thing

- **Return trigger:** the next change to the wheel or zoom code, or a user report.
- **Relevant docs:** [C_EDI](../../docs/canvas-editor.concept.md) · [C_UND](../../docs/commands-undo.concept.md)
- **Status note:** done on 2026-12-24 in [task_20261224_185500_wheel-and-zoom](../tasks/task_20261224_185500_wheel-and-zoom.md) ([SP_EDI_02_07](../../docs/canvas-editor.sp.md#SP_EDI_02_07), [SP_UND_02_05](../../docs/commands-undo.sp.md#SP_UND_02_05)).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| With "Edit Values With Mouse Wheel" off, the wheel over a scope zooms the circuit | `CircuitEditor.onMouseWheel` (848–858) | `9d6b00b1` | S | high |
| With it on, the wheel over a scope of a potentiometer, LDR, thermistor or variable rail changes the component | `CircuitEditor.onMouseWheel` (856–859) | `78a7d240` | S | high |
| The view jitters while scrolling at the zoom limit | `CircuitRenderer` (162–164) | `62365c5c` | S | high |
| Zooming out of a large centred circuit makes it jump larger | `CircuitRenderer` (162, 693) | `64f183b9` | S | high |
| Undo and Redo jump back to the zoom and position saved with the entry | `UndoManager` (567–571); done on purpose here, so **a decision first** | `b19860b3` | S–M | high |

### TD_20261224_093025_export-and-bounds — Images and prints cut the circuit

- **Return trigger:** the next change to image export or print, or a user report.
- **Relevant docs:** [C_IEU](../../docs/import-export-ui.concept.md) · [C_RND](../../docs/rendering-primitives.concept.md)
- **Notes:** The renderer of the Agent API measures text extents already: reuse it.
- **Status note:** done on 2026-12-24 in [task_20261224_192000_export-and-bounds](../tasks/task_20261224_192000_export-and-bounds.md) ([SP_IEU_02_07](../../docs/import-export-ui.sp.md#SP_IEU_02_07)).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| Chips and subcircuits are cut off in images and ignored when the circuit is centred | `CircuitRenderer.getCircuitBounds` (709–726) uses the endpoints only | `d79564a6` | S | high |
| Export, copy or print of a very large circuit gives an empty image | `CircuitRenderer` (797): no upper limit; Chrome allows 16384 × 16384 | `66ecd628` | S | high |
| A tall circuit prints on several pages | `CirSim` (967): only `max-width`; adapt the idea, our print code differs | `66ecd628`, `28e14568` | S | medium |
| Long labels at the edge may be cut off | bounds ignore label text | `bbd8110b` | S | **try first** |

### TD_20261224_093025_validation-messages — Wiring errors do not name the cause

- **Return trigger:** the next change to validation / `FindPathInfo`.
- **Relevant docs:** [C_NET](../../docs/netlist-graph.concept.md) · [C_SIM](../../docs/simulator-engine.concept.md)
- **Notes:** Keep the recovery mode (`warn` plus stabilizers). Together with TD_20261005_155200_cappar-retry-limit, which waits for the same trigger.
- **Status note:** done on 2026-12-24 in [task_20261224_194100_validation-messages](../tasks/task_20261224_194100_validation-messages.md) ([SP_NET_02_04](../../docs/netlist-graph.sp.md#SP_NET_02_04), [SP_ELB_02_07](../../docs/element-base.sp.md#SP_ELB_02_07)).

| What the user sees | Where | Upstream | Effort | Certainty |
|---|---|---|---|---|
| A gate, op-amp, chip, AM, FM or sweep output wired to ground gives a general "Singular matrix!" | `FindPathInfo` (174) checks rails and logic inputs only | `06555615` | S–M | high |
| SPDT, DPDT and cross switches in a loop without resistance get no named error | `FindPathInfo` (158); upstream then gave the contacts a small resistance (3cf43532) | `0c4bceff` | S | high; **try the effect first** |
| Two joined logic inputs get no named error; a capacitor in such a loop gets no protective resistance | `FindPathInfo` (82, 92) | `98bc99c2` | S | medium for the effect |
| A ring of wires shows a warning and arbitrary currents | `CircuitSimulator` (541–554) cuts any stuck wire, not one proven to be on the loop | `1e88166e` | M | high |
