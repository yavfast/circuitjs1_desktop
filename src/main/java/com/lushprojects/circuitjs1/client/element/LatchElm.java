/*    
    Copyright (C) Paul Falstad and Iain Sharp
    
    This file is part of CircuitJS1.

    CircuitJS1 is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 2 of the License, or
    (at your option) any later version.

    CircuitJS1 is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with CircuitJS1.  If not, see <http://www.gnu.org/licenses/>.
*/

package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class LatchElm extends ChipElm {
    final int FLAG_STATE = 2;
    final int FLAG_NO_EDGE = 4;
    // static: setupPins() reads them inside the constructor of ChipElm
    private static final int FLAG_RESET = 8;
    private static final int FLAG_SET = 16;
    /** The number of input and of output enable pins. */
    private static final int FLAG_ENABLE_MASK = 32 | 64;
    private static final int FLAG_ENABLE_SHIFT = 5;
    private static final int FLAG_INVERT_RESET = 128;

    public LatchElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        flags |= FLAG_STATE;
        setupPins();
    }

    public LatchElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                    StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);

        // add FLAG_STATE flag to old latches so their state gets saved
        if ((flags & FLAG_STATE) == 0) {
            flags |= FLAG_STATE;
            setupPins();
        }
    }

    String getChipName() {
        return "Latch";
    }

    boolean needsBits() {
        return true;
    }

    boolean isEdgeTriggered() {
        return (flags & FLAG_NO_EDGE) == 0;
    }

    boolean hasReset() {
        return hasFlag(FLAG_RESET);
    }

    boolean hasSet() {
        return hasFlag(FLAG_SET);
    }

    boolean isResetActiveLow() {
        return hasFlag(FLAG_INVERT_RESET);
    }

    /** @return the number of input enable pins, and of output enable pins too: 0, 1 or 2 */
    int getEnableCount() {
        return Math.min((flags & FLAG_ENABLE_MASK) >> FLAG_ENABLE_SHIFT, 2);
    }

    int loadPin, resetPin, setPin, inputEnablePin, outputEnablePin;

    void setupPins() {
        sizeX = 2;
        int enables = getEnableCount();
        sizeY = bits + 1 + (hasReset() ? 1 : 0) + (hasSet() ? 1 : 0) + enables;
        pins = new Pin[getPostCount()];
        int i;
        for (i = 0; i != bits; i++)
            pins[i] = new Pin(bits - 1 - i, SIDE_W, "I" + i);
        for (i = 0; i != bits; i++) {
            pins[i + bits] = new Pin(bits - 1 - i, SIDE_E, "O");
            pins[i + bits].output = true;
            pins[i + bits].state = (flags & FLAG_STATE) != 0;
        }
        int n = bits * 2;
        int row = bits;
        pins[loadPin = n++] = new Pin(row++, SIDE_W, "Ld");
        if (hasReset()) {
            pins[resetPin = n++] = new Pin(row++, SIDE_W, "R");
            pins[resetPin].lineOver = isResetActiveLow();
        }
        if (hasSet())
            pins[setPin = n++] = new Pin(row++, SIDE_W, "S");
        inputEnablePin = n;
        outputEnablePin = n + enables;
        for (i = 0; i != enables; i++) {
            pins[inputEnablePin + i] = new Pin(row + i, SIDE_W, "IE");
            pins[inputEnablePin + i].lineOver = true;
            pins[outputEnablePin + i] = new Pin(row + i, SIDE_E, "OE");
            pins[outputEnablePin + i].lineOver = true;
        }
        allocNodes();
    }

    /** [SP_ELS_02_02] Set comes before reset, reset before a load; the bits are kept while the outputs are off. */
    void execute() {
        if (skipExecuteAfterLoad(loadPin)) {
            return;
        }
        boolean load = pins[loadPin].value && (!isEdgeTriggered() || !lastClock);
        for (int i = 0; i != getEnableCount(); i++)
            load &= !pins[inputEnablePin + i].value;
        boolean set = hasSet() && pins[setPin].value;
        boolean reset = hasReset() && pins[resetPin].value != isResetActiveLow();
        for (int i = 0; i != bits; i++) {
            if (set || reset)
                pins[i + bits].value = set;
            else if (load)
                pins[i + bits].value = pins[i].value;
        }
        lastClock = pins[loadPin].value;
    }

    // With output enable pins each bit is a source at an inner node; a small resistance joins it with
    // its pin, and an output that is off is held near ground by a large one.

    private static final double ON_RESISTANCE = 1;
    private static final double OFF_RESISTANCE = 1e8;

    private boolean areOutputsEnabled() {
        for (int i = 0; i != getEnableCount(); i++)
            if (getNodeVoltage(outputEnablePin + i) > getThreshold())
                return false;
        return true;
    }

    @Override
    public boolean nonLinear() {
        return getEnableCount() > 0;
    }

    @Override
    public int getInternalNodeCount() {
        return getEnableCount() > 0 ? bits : 0;
    }

    @Override
    public boolean isIdealOutput(int n) {
        return getEnableCount() == 0 && super.isIdealOutput(n);
    }

    @Override
    public void stamp() {
        if (getEnableCount() == 0) {
            super.stamp();
            return;
        }
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != bits; i++) {
            int inner = getNode(getPostCount() + i);
            simulator.stampVoltageSource(0, inner, pins[bits + i].voltSource);
            simulator.stampNonLinear(inner);
            simulator.stampNonLinear(getNode(bits + i));
        }
    }

    @Override
    public void doStep() {
        if (getEnableCount() == 0) {
            super.doStep();
            return;
        }
        CircuitSimulator simulator = simulator();
        boolean enabled = areOutputsEnabled();
        for (int i = 0; i != bits; i++) {
            Pin p = pins[bits + i];
            int inner = getNode(getPostCount() + i);
            simulator.updateVoltageSource(0, inner, p.voltSource, p.value ? highVoltage : 0);
            if (enabled)
                simulator.stampResistor(inner, getNode(bits + i), ON_RESISTANCE);
            else
                simulator.stampResistor(getNode(bits + i), 0, OFF_RESISTANCE);
        }
    }

    /** An output that is off does not show the bit it keeps. */
    @Override
    double getStateVoltage(int i) {
        return getEnableCount() == 0 ? super.getStateVoltage(i) : pins[i].value ? highVoltage : 0;
    }

    public int getVoltageSourceCount() {
        return bits;
    }

    public int getPostCount() {
        return bits * 2 + 1 + (hasReset() ? 1 : 0) + (hasSet() ? 1 : 0) + 2 * getEnableCount();
    }

    int getDumpType() {
        return 168;
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return new EditInfo("# of Bits", bits, 1, 1).setDimensionless();
        if (n == 1)
            return EditInfo.createCheckbox("Edge Triggered", isEdgeTriggered());
        if (n == 2)
            return EditInfo.createCheckbox("Reset Pin", hasReset());
        if (n == 3)
            return EditInfo.createCheckbox("Set Pin", hasSet());
        if (n == 4) {
            EditInfo ei = new EditInfo("Enable Pins", 0, -1, -1);
            ei.choice = new Choice();
            ei.choice.add("None");
            ei.choice.add("1 Input Enable, 1 Output Enable");
            ei.choice.add("2 Input Enable, 2 Output Enable");
            ei.choice.select(getEnableCount());
            return ei;
        }
        if (n == 5 && hasReset())
            return EditInfo.createCheckbox("Invert Reset", isResetActiveLow());
        return null;
    }

    int minBitCount() {
        return 2;
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value >= minBitCount() && bits != (int) ei.value) {
            bits = (int) ei.value;
            setupPins();
            setPoints();
        }
        if (n == 1)
            flags = ei.changeFlagInverted(flags, FLAG_NO_EDGE);
        if (n == 2) {
            changePins(ei.changeFlag(flags, FLAG_RESET));
            ei.newDialog = true;
        }
        if (n == 3)
            changePins(ei.changeFlag(flags, FLAG_SET));
        if (n == 4)
            changePins(flags & ~FLAG_ENABLE_MASK | ei.choice.getSelectedIndex() << FLAG_ENABLE_SHIFT);
        if (n == 5)
            changePins(ei.changeFlag(flags, FLAG_INVERT_RESET));
    }

    /** Other options, the same bits. */
    private void changePins(int newFlags) {
        boolean[] kept = new boolean[bits];
        for (int i = 0; i != bits; i++)
            kept[i] = pins[bits + i].value;
        flags = newFlags;
        setupPins();
        for (int i = 0; i != bits; i++) {
            pins[bits + i].value = kept[i];
            setNodeVoltageDirect(bits + i, kept[i] ? highVoltage : 0);
        }
        setPoints();
    }

    @Override
    public String getJsonTypeName() {
        return "Latch";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("edge_triggered", isEdgeTriggered());
        if (hasReset())
            props.put("has_reset", true);
        if (hasReset() && isResetActiveLow())
            props.put("invert_reset", true);
        if (hasSet())
            props.put("has_set", true);
        if (getEnableCount() > 0)
            props.put("enable_pins", getEnableCount());
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("has_reset", false);
        props.put("invert_reset", false);
        props.put("has_set", false);
        props.put("enable_pins", 0);
        return props;
    }

    @Override
    public String getJsonPropertyLabel(String key) {
        if ("enable_pins".equals(key))
            return "Number of active-low input enable pins, and of output enable pins too: 0, 1 or 2";
        return super.getJsonPropertyLabel(key);
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        // "bits" is restored by ChipElm
        super.applyJsonProperties(properties);
        if (getJsonBoolean(properties, "edge_triggered", isEdgeTriggered()))
            flags &= ~FLAG_NO_EDGE;
        else
            flags |= FLAG_NO_EDGE;
        applyJsonFlagProperty(properties, "has_reset", FLAG_RESET);
        applyJsonFlagProperty(properties, "invert_reset", FLAG_INVERT_RESET);
        applyJsonFlagProperty(properties, "has_set", FLAG_SET);
        int enables = Math.max(0, Math.min(getJsonInt(properties, "enable_pins", getEnableCount()), 2));
        flags = flags & ~FLAG_ENABLE_MASK | enables << FLAG_ENABLE_SHIFT;
        // as the text constructor does: always save output state
        flags |= FLAG_STATE;
        setupPins();
    }
}
