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

// contributed by Edward Calver

import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class DeMultiplexerElm extends ChipElm {
    /** The outputs that are not selected are high, as in a 74139. */
    private static final int FLAG_IDLE_HIGH = 1 << 4;

    int selectBitCount;
    int outputCount;
    int qPin;

    boolean hasReset() {
        return false;
    }

    public DeMultiplexerElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public DeMultiplexerElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        try {
            selectBitCount = Integer.parseInt(st.nextToken());
            setupPins();
            allocNodes();
        } catch (Exception e) {
        }
        readOutputs(st);
    }

    String getChipName() {
        return "demultiplexer";
    }

    public String dump() {
        return dumpWithOutputs(dumpValues(super.dump(), selectBitCount));
    }

    void setupPins() {
        if (selectBitCount == 0)
            selectBitCount = 2;
        outputCount = 1 << selectBitCount;
        sizeX = 1 + selectBitCount;
        sizeY = 1 + outputCount;
        // getPostCount() depends on qPin, so compute it before sizing the pin array
        qPin = outputCount + selectBitCount;
        pins = new Pin[getPostCount()];
        int i;
        for (i = 0; i != outputCount; i++) {
            pins[i] = new Pin(i, SIDE_E, "Q" + i);
            pins[i].output = true;
        }
        for (i = 0; i != selectBitCount; i++) {
            int ii = i + outputCount;
            pins[ii] = new Pin(i, SIDE_S, "S" + i);
        }
        qPin = outputCount + selectBitCount;
        pins[qPin] = new Pin(0, SIDE_W, "Q");
    }

    public int getPostCount() {
        return qPin + 1;
    }

    public int getVoltageSourceCount() {
        return outputCount;
    }

    void execute() {
        int val = 0;
        int i;
        for (i = 0; i != selectBitCount; i++)
            if (pins[i + outputCount].value)
                val |= 1 << i;
        for (i = 0; i != outputCount; i++)
            pins[i].value = hasFlag(FLAG_IDLE_HIGH);
        pins[val].value = pins[qPin].value;
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return new EditInfo("# of Select Bits", selectBitCount).setDimensionless();
        if (n == 1)
            return EditInfo.createCheckbox("Keep Inactive Outputs High (74139)", hasFlag(FLAG_IDLE_HIGH));
        return null;
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value >= 1 && ei.value <= 6) {
            selectBitCount = (int) ei.value;
            setupPins();
            setPoints();
        }
        if (n == 1)
            flags = ei.changeFlag(flags, FLAG_IDLE_HIGH);
    }

    int getDumpType() {
        return 185;
    }

    @Override
    public String getJsonTypeName() { return "DeMultiplexer"; }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("select_bits", selectBitCount);
        if (hasFlag(FLAG_IDLE_HIGH))
            props.put("inactive_outputs_high", true);
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("inactive_outputs_high", false);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        applyJsonFlagProperty(properties, "inactive_outputs_high", FLAG_IDLE_HIGH);
        int b = getJsonInt(properties, "select_bits", selectBitCount);
        if (b >= 1 && b <= 6) {
            selectBitCount = b;
            setupPins();
            allocNodes();
        }
    }
}
