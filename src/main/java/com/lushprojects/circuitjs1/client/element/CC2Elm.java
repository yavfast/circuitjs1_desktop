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
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.StringTokenizer;

public class CC2Elm extends ChipElm {
    double gain;

    public CC2Elm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        gain = 1;
    }

    public CC2Elm(CircuitDocument circuitDocument, int xx, int yy, int g) {
        super(circuitDocument, xx, yy);
        gain = g;
    }

    public CC2Elm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                  StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        gain = parseDouble(st.nextToken());
    }

    public String dump() {
        return dumpValues(super.dump(), gain);
    }

    String getChipName() {
        return "CC2";
    }

    void setupPins() {
        sizeX = 2;
        sizeY = 3;
        pins = new Pin[3];
        pins[0] = new Pin(0, SIDE_W, "X");
        pins[0].output = true;
        pins[1] = new Pin(2, SIDE_W, "Y");
        pins[2] = new Pin(1, SIDE_E, "Z");
    }

    public void getInfo(String arr[]) {
        arr[0] = (gain == 1) ? "CCII+~" : "CCII-~"; // ~ is for localization
        arr[1] = "X,Y = " + getVoltageText(getNodeVoltage(0));
        arr[2] = "Z = " + getVoltageText(getNodeVoltage(2));
        arr[3] = "I = " + getCurrentText(pins[0].current);
    }

    //boolean nonLinear() { return true; }
    @Override
    boolean isDigitalChip() {
        return false;
    }

    /** Z is the output of a current source to ground. */
    @Override
    public boolean leadsDirectCurrentToGround(int post) {
        return post == 2 || super.leadsDirectCurrentToGround(post);
    }

    public void stamp() {
        // X voltage = Y voltage
        CircuitSimulator simulator = simulator();
        simulator().stampVoltageSource(0, getNode(0), pins[0].voltSource);
		simulator.stampVCVS(0, getNode(1), 1, pins[0].voltSource);
        // Z current = gain * X current
		simulator.stampCCCS(0, getNode(2), pins[0].voltSource, gain);
    }

    void calculateCurrent() {
        super.calculateCurrent();
        pins[2].current = pins[0].current * gain;
    }

    public void draw(Graphics g) {
        drawChip(g);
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
        return 179;
    }

    @Override
    public String getJsonTypeName() {
        return "CC2";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("gain", gain);
        props.put("type", gain == 1 ? "CCII+" : "CCII-");
        return props;
    }

    // [SP_AGA_01_05] exported but not applied: type (CCII+/CCII-) is derived from gain
    @Override
    public java.util.Set<String> getJsonReadOnlyProperties() {
        java.util.Set<String> keys = super.getJsonReadOnlyProperties();
        keys.add("type");
        return keys;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // "type" is derived from gain and is not read back
        gain = getJsonDouble(properties, "gain", gain);
    }
}
