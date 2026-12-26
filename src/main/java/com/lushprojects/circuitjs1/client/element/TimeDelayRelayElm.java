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

import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class TimeDelayRelayElm extends ChipElm {
    double lastTransition;
    boolean poweredState;
    boolean onState;
    final double vinResistance = 10e3;
    double resistance;
    double onDelay, offDelay;
    double onResistance, offResistance;

    public TimeDelayRelayElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        onDelay = 1;
        offDelay = 0;
        onResistance = 1;
        offResistance = resistance = 10e6;
    }

    public TimeDelayRelayElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                             StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        onDelay = Double.parseDouble(st.nextToken());
        offDelay = Double.parseDouble(st.nextToken());
        onResistance = Double.parseDouble(st.nextToken());
        offResistance = resistance = Double.parseDouble(st.nextToken());
        double[] saved = readSavedState(st, 3);
        if (saved != null) {
            poweredState = saved[0] != 0;
            onState = saved[1] != 0;
            loadedSinceTransition = saved[2];
        }
    }

    /** From a load to the first step: the time since the last transition when the circuit was saved, else -1. */
    private double loadedSinceTransition = -1;

    /** Loading a circuit starts its time anew, so the time since the transition is saved, not that of the transition. */
    private double getSinceTransition() {
        return loadedSinceTransition >= 0 ? loadedSinceTransition : simulator().t - lastTransition;
    }

    @Override
    public void startIteration() {
        super.startIteration();
        if (loadedSinceTransition >= 0) {
            lastTransition = simulator().t - loadedSinceTransition;
            loadedSinceTransition = -1;
        }
    }

    public void reset() {
        lastTransition = 0;
        poweredState = onState = false;
        loadedSinceTransition = -1;
    }

    public String dump() {
        String line = dumpValues(super.dump(), onDelay, offDelay, onResistance, offResistance);
        return poweredState || onState ? dumpValues(line, poweredState ? 1 : 0, onState ? 1 : 0, getSinceTransition()) : line;
    }

    String getChipName() {
        return "time delay relay";
    }

    void setupPins() {
        sizeX = 2;
        sizeY = 2;
        pins = new Pin[4];
        pins[0] = new Pin(1, SIDE_W, "Vin");
        pins[1] = new Pin(1, SIDE_E, "gnd");
        pins[2] = new Pin(0, SIDE_W, "in");
        pins[3] = new Pin(0, SIDE_E, "out");
    }

    public boolean nonLinear() {
        return true;
    }

    public void stamp() {
        resistance = (onState) ? onResistance : offResistance;
        simulator().stampResistor(getNode(0), getNode(1), vinResistance);
        simulator().stampNonLinear(getNode(2));
        simulator().stampNonLinear(getNode(3));
    }

    public void doStep() {
        resistance = (onState) ? onResistance : offResistance;
        simulator().stampResistor(getNode(2), getNode(3), resistance);
    }

    public void stepFinished() {
        boolean oldState = poweredState;
        poweredState = (getNodeVoltage(0) - getNodeVoltage(1) > 2.5);
        if (oldState != poweredState)
            lastTransition = simulator().t;
        if (isDcAnalysis() || simulator().t > lastTransition + (poweredState ? onDelay : offDelay))
            onState = poweredState;
    }

    public void draw(Graphics g) {
        pins[0].current = -(getNodeVoltage(0) - getNodeVoltage(1)) / vinResistance;
        pins[2].current = -(getNodeVoltage(2) - getNodeVoltage(3)) / resistance;
        pins[1].current = -pins[0].current;
        pins[3].current = -pins[2].current;
        drawChip(g);
    }

    @Override
    boolean isDigitalChip() {
        return false;
    }

    public int getPostCount() {
        return 4;
    }

    public int getVoltageSourceCount() {
        return 0;
    }

    int getDumpType() {
        return 414;
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return new EditInfo("On Delay (s)", onDelay, 0, 0);
        if (n == 1)
            return new EditInfo("Off Delay (s)", offDelay, 0, 0);
        if (n == 2)
            return new EditInfo("On Resistance (ohms)", onResistance, 0, 0);
        if (n == 3)
            return new EditInfo("Off Resistance (ohms)", offResistance, 0, 0);
        return null;
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0)
            onDelay = ei.value;
        if (n == 1)
            offDelay = ei.value;
        if (n == 2 && ei.value > 0)
            onResistance = ei.value;
        if (n == 3 && ei.value > 0)
            offResistance = ei.value;
    }

    @Override
    public String getJsonTypeName() { return "TimeDelayRelay"; }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("on_delay", getJsonUnitText(onDelay, "s"));
        props.put("off_delay", getJsonUnitText(offDelay, "s"));
        props.put("on_resistance", getJsonUnitText(onResistance, "Ohm"));
        props.put("off_resistance", getJsonUnitText(offResistance, "Ohm"));
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        onDelay = getJsonDouble(properties, "on_delay", onDelay);
        offDelay = getJsonDouble(properties, "off_delay", offDelay);
        // Same validation as setChipEditValue: only positive resistances are accepted.
        double v = getJsonDouble(properties, "on_resistance", onResistance);
        if (v > 0)
            onResistance = v;
        v = getJsonDouble(properties, "off_resistance", offResistance);
        if (v > 0)
            offResistance = v;
        // Same as the text ctor: start in the off state.
        resistance = offResistance;
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("lastTransition", lastTransition);
        state.put("sinceTransition", getSinceTransition());
        state.put("poweredState", poweredState);
        state.put("onState", onState);
        state.put("resistance", resistance);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state.containsKey("lastTransition"))
            lastTransition = ((Number) state.get("lastTransition")).doubleValue();
        if (state.containsKey("poweredState"))
            poweredState = (Boolean) state.get("poweredState");
        if (state.containsKey("onState"))
            onState = (Boolean) state.get("onState");
        if (state.containsKey("resistance"))
            resistance = ((Number) state.get("resistance")).doubleValue();
        loadedSinceTransition = getJsonDouble(state, "sinceTransition", -1);
    }

    /** The coil and the contact. */
    @Override
    public boolean passesDirectCurrent(int a, int b) {
        return a / 2 == b / 2;
    }
}
