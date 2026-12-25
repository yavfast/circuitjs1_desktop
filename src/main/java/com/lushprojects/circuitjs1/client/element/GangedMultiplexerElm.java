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

/** [SP_ECH_01_03] Multiplexers of two inputs with one select pin for all, as the 74157 and the 74158. */
public class GangedMultiplexerElm extends ChipElm {
    // the same bits as in MultiplexerElm
    static final int FLAG_INVERTED_OUTPUT = 2;
    static final int FLAG_STROBE = 4;
    static final int MAX_COUNT = 16;

    int count;

    public GangedMultiplexerElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        count = 4;
        setupPins();
    }

    public GangedMultiplexerElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        try {
            count = Integer.parseInt(st.nextToken());
        } catch (Exception e) {
        }
        setupPins();
        readOutputs(st);
    }

    @Override
    String getChipName() {
        return "Ganged Multiplexer";
    }

    @Override
    public String dump() {
        return dumpWithOutputs(dumpValues(super.dump(), count));
    }

    // pins: A1, B1, A2, B2, …, S, the outputs Y, their inversions, STR
    @Override
    void setupPins() {
        count = Math.max(1, Math.min(count, MAX_COUNT));
        sizeX = 2;
        sizeY = 2 * count + 1;
        pins = new Pin[getPostCount()];
        int select = 2 * count;
        pins[select] = new Pin(0, SIDE_S, "S");
        for (int i = 0; i != count; i++) {
            pins[2 * i] = new Pin(2 * i, SIDE_W, "A" + (i + 1));
            pins[2 * i + 1] = new Pin(2 * i + 1, SIDE_W, "B" + (i + 1));
            pins[select + 1 + i] = new Pin(2 * i, SIDE_E, "Y" + (i + 1));
            pins[select + 1 + i].output = true;
            if (hasFlag(FLAG_INVERTED_OUTPUT)) {
                Pin p = pins[select + 1 + count + i] = new Pin(2 * i + 1, SIDE_E, "Y" + (i + 1));
                p.output = p.bubble = p.lineOver = true;
            }
        }
        if (hasFlag(FLAG_STROBE))
            pins[getPostCount() - 1] = new Pin(1, SIDE_S, "STR");
        allocNodes();
    }

    @Override
    public int getPostCount() {
        return 2 * count + 1 + getVoltageSourceCount() + (hasFlag(FLAG_STROBE) ? 1 : 0);
    }

    @Override
    public int getVoltageSourceCount() {
        return hasFlag(FLAG_INVERTED_OUTPUT) ? 2 * count : count;
    }

    @Override
    void execute() {
        int select = 2 * count;
        boolean strobed = hasFlag(FLAG_STROBE) && pins[getPostCount() - 1].value;
        for (int i = 0; i != count; i++) {
            boolean value = !strobed && pins[2 * i + (pins[select].value ? 1 : 0)].value;
            writeOutput(select + 1 + i, value);
            if (hasFlag(FLAG_INVERTED_OUTPUT))
                writeOutput(select + 1 + count + i, !value);
        }
    }

    @Override
    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return new EditInfo("# of Multiplexers", count, 1, MAX_COUNT).setDimensionless();
        if (n == 1)
            return EditInfo.createCheckbox("Inverted Output", hasFlag(FLAG_INVERTED_OUTPUT));
        if (n == 2)
            return EditInfo.createCheckbox("Strobe Pin", hasFlag(FLAG_STROBE));
        return null;
    }

    @Override
    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value >= 1 && ei.value <= MAX_COUNT)
            count = (int) ei.value;
        if (n == 1)
            flags = ei.changeFlag(flags, FLAG_INVERTED_OUTPUT);
        if (n == 2)
            flags = ei.changeFlag(flags, FLAG_STROBE);
        setupPins();
        setPoints();
    }

    @Override
    int getDumpType() {
        return 446;
    }

    @Override
    public String getJsonTypeName() {
        return "GangedMultiplexer";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("count", count);
        props.put("inverted_output", hasFlag(FLAG_INVERTED_OUTPUT));
        props.put("strobe_pin", hasFlag(FLAG_STROBE));
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        count = getJsonInt(properties, "count", count);
        if (getJsonBoolean(properties, "inverted_output", hasFlag(FLAG_INVERTED_OUTPUT)))
            flags |= FLAG_INVERTED_OUTPUT;
        else
            flags &= ~FLAG_INVERTED_OUTPUT;
        if (getJsonBoolean(properties, "strobe_pin", hasFlag(FLAG_STROBE)))
            flags |= FLAG_STROBE;
        else
            flags &= ~FLAG_STROBE;
        super.applyJsonProperties(properties);
    }
}
