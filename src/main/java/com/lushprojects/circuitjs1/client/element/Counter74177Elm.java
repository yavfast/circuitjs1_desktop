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
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

/**
 * [SP_ELS_02_08] Presettable counter and latch, as the 74177: bit 0 counts the falling edges of CLK1, the
 * other bits those of CLK2. With one clock, bit 0 clocks the others.
 */
public class Counter74177Elm extends ChipElm {
    static final int FLAG_SINGLE_CLOCK = 2;
    static final int MAX_BITS = 30;

    // places of the pins, set by setupPins(); clk2 is -1 when there is no such pin
    int clk1, clk2, load, clr, outputs;
    boolean lastRippleClock;

    public Counter74177Elm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public Counter74177Elm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    @Override
    boolean needsBits() {
        return true;
    }

    @Override
    String getChipName() {
        return "Presettable Counter/Latch";
    }

    private boolean hasSecondClock() {
        return bits > 1 && !hasFlag(FLAG_SINGLE_CLOCK);
    }

    @Override
    void setupPins() {
        bits = Math.max(1, Math.min(bits, MAX_BITS));
        clk1 = bits;
        clk2 = hasSecondClock() ? bits + 1 : -1;
        load = hasSecondClock() ? bits + 2 : bits + 1;
        clr = load + 1;
        outputs = clr + 1;
        sizeX = 2;
        sizeY = outputs;
        pins = new Pin[getPostCount()];
        makeBitPins(bits, 0, SIDE_W, 0, "I", false, false);
        makeBitPins(bits, 0, SIDE_E, outputs, "Q", true, false);
        for (int i = clk1; i != outputs; i++) {
            pins[i] = new Pin(i, SIDE_W, i == clr ? "CLR" : i == load ? "LOAD" : i == clk2 ? "CLK2" : clk2 < 0 ? "" : "CLK1");
            pins[i].bubble = true;
            pins[i].clock = i == clk1 || i == clk2;
        }
        allocNodes();
    }

    @Override
    public int getPostCount() {
        return 2 * bits + (hasSecondClock() ? 4 : 3);
    }

    @Override
    public int getVoltageSourceCount() {
        return bits;
    }

    /** What clocks the bits above bit 0. */
    private boolean getRippleClock() {
        return pins[clk2 < 0 ? outputs : clk2].value;
    }

    @Override
    void primeEdgeInputs() {
        lastRippleClock = getRippleClock();
    }

    @Override
    void execute() {
        if (skipExecuteAfterLoad(clk1))
            return;
        if (!pins[clr].value) {
            for (int i = 0; i != bits; i++)
                writeOutput(outputs + i, false);
        } else if (!pins[load].value) {
            for (int i = 0; i != bits; i++)
                writeOutput(outputs + i, pins[i].value);
        } else {
            if (lastClock && !pins[clk1].value)
                writeOutput(outputs, !pins[outputs].value);
            // each further bit changes when the one below it falls
            boolean falls = lastRippleClock && !getRippleClock();
            for (int i = 1; i < bits && falls; i++) {
                falls = pins[outputs + i].value;
                writeOutput(outputs + i, !falls);
            }
        }
        lastClock = pins[clk1].value;
        lastRippleClock = getRippleClock();
    }

    @Override
    public void reset() {
        super.reset();
        lastRippleClock = false;
    }

    @Override
    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return new EditInfo("# of Bits", bits, 1, 1).setDimensionless();
        if (n == 1 && bits > 1)
            return EditInfo.createCheckbox("Single Clock (bit 0 clocks the others)", hasFlag(FLAG_SINGLE_CLOCK));
        return null;
    }

    @Override
    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value >= 1 && ei.value <= MAX_BITS)
            bits = (int) ei.value;
        if (n == 1)
            flags = ei.changeFlag(flags, FLAG_SINGLE_CLOCK);
        setupPins();
        setPoints();
    }

    @Override
    int getDumpType() {
        return 444;
    }

    @Override
    public String getJsonTypeName() {
        return "PresettableCounter";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("single_clock", hasFlag(FLAG_SINGLE_CLOCK));
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        if (getJsonBoolean(properties, "single_clock", hasFlag(FLAG_SINGLE_CLOCK)))
            flags |= FLAG_SINGLE_CLOCK;
        else
            flags &= ~FLAG_SINGLE_CLOCK;
        super.applyJsonProperties(properties);
    }
}
