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

import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class MonostableElm extends ChipElm {
    /** A falling edge starts the pulse, not a rising one. */
    private static final int FLAG_INVERT_TRIGGER = 1 << 1;

    //Used to detect rising edge
    private boolean retriggerable = false;
    private boolean triggered = false;
    private double lastRisingEdge = 0;
    private double delay = 0.01;
    /** From a load to the first step: the time since the edge when the circuit was saved, else -1. */
    private double loadedSinceEdge = -1;

    public MonostableElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        reset();
    }

    public MonostableElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                         StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        retriggerable = parseBool(st.nextToken());
        delay = parseDouble(st.nextToken());
        reset();
        justLoaded = true;
        double[] saved = readSavedState(st, 1);
        if (saved != null && saved[0] >= 0) {
            loadedSinceEdge = saved[0];
            triggered = true;
            pins[1].value = true;
            pins[2].value = false;
        }
    }

    String getChipName() {
        return "Monostable";
    }

    void setupPins() {
        sizeX = 2;
        sizeY = 2;
        pins = new Pin[getPostCount()];
        pins[0] = new Pin(0, SIDE_W, "");
        pins[0].clock = true;
        pins[0].bubble = hasFlag(FLAG_INVERT_TRIGGER);
        pins[1] = new Pin(0, SIDE_E, "Q");
        pins[1].output = true;
        pins[2] = new Pin(1, SIDE_E, "Q");
        pins[2].output = true;
        pins[2].lineOver = true;
    }

    public void reset() {
        super.reset();
        pins[2].value = true;
        triggered = false;
        loadedSinceEdge = -1;
    }

    /** Loading a circuit starts its time anew, so the time since the edge is saved, not that of the edge. */
    private double getSinceEdge() {
        return loadedSinceEdge >= 0 ? loadedSinceEdge : simulator().t - lastRisingEdge;
    }

    public int getPostCount() {
        return 3;
    }

    public int getVoltageSourceCount() {
        return 2;
    }

    void execute() {
        if (loadedSinceEdge >= 0) {
            lastRisingEdge = simulator().t - loadedSinceEdge;
            loadedSinceEdge = -1;
        }
        if (skipExecuteAfterLoad(0)) {
            return;
        }
        CircuitSimulator simulator = simulator();
        boolean edge = pins[0].value != lastClock && pins[0].value != hasFlag(FLAG_INVERT_TRIGGER);
        if (edge && (retriggerable || !triggered)) {
            lastRisingEdge = simulator.t;
            pins[1].value = true;
            pins[2].value = false;
            triggered = true;
        }

        if (triggered && simulator.t > lastRisingEdge + delay) {
            pins[1].value = false;
            pins[2].value = true;
            triggered = false;
        }
        lastClock = pins[0].value;
    }

    public String dump() {
        // "true"/"false" as in the original format (Boolean.parseBoolean readers); parseBool also takes 1/0
        String line = dumpValues(super.dump(), String.valueOf(retriggerable), delay);
        return triggered ? dumpValues(line, getSinceEdge()) : line;
    }

    int getDumpType() {
        return 194;
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Retriggerable", retriggerable);
            return ei;
        }
        if (n == 1) {
            EditInfo ei = new EditInfo("Period (s)", delay, 0.001, 0.1);
            return ei;
        }
        if (n == 2)
            return EditInfo.createCheckbox("Invert Trigger", hasFlag(FLAG_INVERT_TRIGGER));
        return super.getChipEditInfo(n);
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0) {
            retriggerable = ei.checkbox.getState();
        }
        if (n == 1) {
            delay = ei.value;
        }
        if (n == 2) {
            flags = ei.changeFlag(flags, FLAG_INVERT_TRIGGER);
            pins[0].bubble = hasFlag(FLAG_INVERT_TRIGGER);
            setPoints();
        }
        super.setChipEditValue(n, ei);
    }

    @Override
    public String getJsonTypeName() {
        return "Monostable";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("delay", getJsonUnitText(delay, "s"));
        props.put("retriggerable", retriggerable);
        if (hasFlag(FLAG_INVERT_TRIGGER))
            props.put("invert_trigger", true);
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("invert_trigger", false);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        delay = getJsonDouble(properties, "delay", delay);
        retriggerable = getJsonBoolean(properties, "retriggerable", retriggerable);
        applyJsonFlagProperty(properties, "invert_trigger", FLAG_INVERT_TRIGGER);
        pins[0].bubble = hasFlag(FLAG_INVERT_TRIGGER);
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("prevInputValue", lastClock);
        state.put("triggered", triggered);
        state.put("lastRisingEdge", lastRisingEdge);
        state.put("sinceEdge", getSinceEdge());
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state.containsKey("triggered"))
            triggered = (Boolean) state.get("triggered");
        if (state.containsKey("lastRisingEdge"))
            lastRisingEdge = ((Number) state.get("lastRisingEdge")).doubleValue();
        loadedSinceEdge = triggered ? getJsonDouble(state, "sinceEdge", -1) : -1;
    }
}
