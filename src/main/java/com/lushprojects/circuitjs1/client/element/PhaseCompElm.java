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


import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.StringTokenizer;

public class PhaseCompElm extends ChipElm {
    public PhaseCompElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public PhaseCompElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                        StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        double[] saved = readSavedState(st, 2);
        if (saved != null) {
            ff1 = saved[0] != 0;
            ff2 = saved[1] != 0;
            waitsAfterLoad = true;
        }
    }

    /** Loaded with its flip-flops: inputs that are high at the load are no edges ([SP_ECH_02_03]). */
    private boolean waitsAfterLoad;
    /** The flip-flops are those of a run, or of a circuit saved after one. */
    private boolean hasRun;

    @Override
    public void reset() {
        super.reset();
        ff1 = ff2 = hasRun = waitsAfterLoad = false;
    }

    @Override
    void primeEdgeInputs() {
        pins[0].value = getNodeVoltage(0) > getThreshold();
        pins[1].value = getNodeVoltage(1) > getThreshold();
    }

    @Override
    public String dump() {
        return hasRun || waitsAfterLoad ? dumpValues(super.dump(), ff1 ? 1 : 0, ff2 ? 1 : 0) : super.dump();
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("ff1", ff1);
        state.put("ff2", ff2);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        ff1 = getJsonBoolean(state, "ff1", false);
        ff2 = getJsonBoolean(state, "ff2", false);
        waitsAfterLoad = state.containsKey("ff1");
    }

    String getChipName() {
        return "phase comparator";
    }

    void setupPins() {
        sizeX = 2;
        sizeY = 2;
        pins = new Pin[3];
        pins[0] = new Pin(0, SIDE_W, "I1");
        pins[1] = new Pin(1, SIDE_W, "I2");
        pins[2] = new Pin(0, SIDE_E, "O");
        pins[2].output = true;
    }

    public boolean nonLinear() {
        return true;
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        int vn = simulator.nodeList.size() + pins[2].voltSource;
        simulator.stampNonLinear(vn);
        simulator.stampNonLinear(0);
        simulator.stampNonLinear(getNode(2));
    }

    boolean ff1, ff2;

    @Override
    public void startIteration() {
        if (waitsAfterLoad && skipExecuteAfterLoad(0)) {
            return;
        }
        hasRun = true;
        boolean v1 = getNodeVoltage(0) > getThreshold();
        boolean v2 = getNodeVoltage(1) > getThreshold();
        if (v1 && !pins[0].value)
            ff1 = true;
        if (v2 && !pins[1].value)
            ff2 = true;
        if (ff1 && ff2)
            ff1 = ff2 = false;
        pins[0].value = v1;
        pins[1].value = v2;
    }

    public void doStep() {
        double out = (ff1) ? highVoltage : (ff2) ? 0 : -1;
        CircuitSimulator simulator = simulator();
        if (out != -1)
            simulator.stampVoltageSource(0, getNode(2), pins[2].voltSource, out);
        else {
            // tie current through output pin to 0
            int vn = simulator.nodeList.size() + pins[2].voltSource;
            simulator.stampMatrix(vn, vn, 1);
        }
    }

    public int getPostCount() {
        return 3;
    }

    @Override
    public boolean isIdealOutput(int n) {
        return false;
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    int getDumpType() {
        return 161;
    }

    @Override
    public String getJsonTypeName() { return "PhaseComparator"; }
}
    
