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
 * [SP_ELS_02_08] Up/down counter with a clock for each direction, as the 74193; with FLAG_DECADE it counts
 * from 0 to 9, as the 74192. CO and BO are the clocks of the next stage.
 */
public class Counter74193Elm extends ChipElm {
    static final int FLAG_DECADE = 2;
    static final int MAX_BITS = 30;

    // places of the pins, set by setupPins()
    int up, down, clr, load, carry, borrow;
    boolean lastDown;

    public Counter74193Elm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        guardAfterReset();
    }

    public Counter74193Elm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    @Override
    boolean needsBits() {
        return true;
    }

    @Override
    String getChipName() {
        return hasFlag(FLAG_DECADE) ? "Decade Up/Down Counter" : "Up/Down Counter";
    }

    @Override
    void setupPins() {
        bits = hasFlag(FLAG_DECADE) ? 4 : Math.max(1, Math.min(bits, MAX_BITS));
        up = 2 * bits;
        down = up + 1;
        clr = up + 2;
        load = up + 3;
        carry = up + 4;
        borrow = up + 5;
        sizeX = 2;
        sizeY = Math.max(bits + 4, 6);
        pins = new Pin[getPostCount()];
        makeBitPins(bits, 0, SIDE_E, 0, "Q", true, true);
        makeBitPins(bits, 0, SIDE_W, bits, "I", false, true);
        pins[up] = new Pin(bits, SIDE_W, "U");
        pins[down] = new Pin(bits + 1, SIDE_W, "D");
        pins[up].clock = pins[down].clock = true;
        pins[clr] = new Pin(bits + 2, SIDE_W, "CLR");
        pins[load] = new Pin(bits + 3, SIDE_W, "LD");
        pins[load].bubble = true;
        pins[carry] = new Pin(bits, SIDE_E, "CO");
        pins[borrow] = new Pin(bits + 1, SIDE_E, "BO");
        pins[carry].output = pins[borrow].output = true;
        pins[carry].bubble = pins[borrow].bubble = true;
        allocNodes();
    }

    @Override
    public int getPostCount() {
        return 2 * bits + 6;
    }

    @Override
    public int getVoltageSourceCount() {
        return bits + 2;
    }

    private int getLast() {
        return hasFlag(FLAG_DECADE) ? 9 : (1 << bits) - 1;
    }

    private int getCount() {
        int count = 0;
        for (int i = 0; i != bits; i++)
            if (pins[bits - 1 - i].value)
                count |= 1 << i;
        return count;
    }

    private void setCount(int count) {
        for (int i = 0; i != bits; i++)
            writeOutput(bits - 1 - i, (count & (1 << i)) != 0);
    }

    @Override
    void primeEdgeInputs() {
        lastDown = pins[down].value;
    }

    @Override
    void execute() {
        if (!skipExecuteAfterLoad(up)) {
            if (pins[clr].value) {
                setCount(0);
            } else if (!pins[load].value) {
                for (int i = 0; i != bits; i++)
                    writeOutput(i, pins[bits + i].value);
            } else if (pins[up].value && !lastClock) {
                int count = getCount();
                setCount(count >= getLast() ? 0 : count + 1);
            } else if (pins[down].value && !lastDown) {
                int count = getCount();
                setCount(count == 0 ? getLast() : count - 1);
            }
            lastClock = pins[up].value;
            lastDown = pins[down].value;
        }
        // also before the circuit has settled: the next stage waits for these levels
        int count = getCount();
        writeOutput(carry, pins[up].value || count != getLast());
        writeOutput(borrow, pins[down].value || count != 0);
    }

    @Override
    public void reset() {
        super.reset();
        lastDown = false;
        guardAfterReset();
    }

    @Override
    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return EditInfo.createCheckbox("Decade Counter (74192)", hasFlag(FLAG_DECADE));
        if (n == 1 && !hasFlag(FLAG_DECADE))
            return new EditInfo("# of Bits", bits, 1, 1).setDimensionless();
        return null;
    }

    @Override
    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0) {
            flags = ei.changeFlag(flags, FLAG_DECADE);
            ei.newDialog = true;
        }
        if (n == 1 && ei.value >= 1 && ei.value <= MAX_BITS)
            bits = (int) ei.value;
        setupPins();
        setPoints();
    }

    @Override
    int getDumpType() {
        return 445;
    }

    @Override
    public String getJsonTypeName() {
        return "UpDownCounter";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("decade", hasFlag(FLAG_DECADE));
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        if (getJsonBoolean(properties, "decade", hasFlag(FLAG_DECADE)))
            flags |= FLAG_DECADE;
        else
            flags &= ~FLAG_DECADE;
        super.applyJsonProperties(properties);
    }
}
