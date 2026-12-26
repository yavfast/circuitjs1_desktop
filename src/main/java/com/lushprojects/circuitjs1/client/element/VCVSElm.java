/*    
    Copyright (C) Paul Falstad
    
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

public class VCVSElm extends VCCSElm {
    public VCVSElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                   StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    public VCVSElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    void setupPins() {
        sizeX = 2;
        sizeY = inputCount > 2 ? inputCount : 2;
        pins = new Pin[inputCount + 2];
        int i;
        for (i = 0; i != inputCount; i++)
            pins[i] = new Pin(i, SIDE_W, Character.toString((char) ('A' + i)));
        pins[inputCount] = new Pin(0, SIDE_E, "V+");
        pins[inputCount].output = true;
        pins[inputCount + 1] = new Pin(1, SIDE_E, "V-");
        setupFunction(inputCount);
        allocNodes();
    }

    String getChipName() {
        return "VCVS";
    }

    public void stamp() {
        int vn = pins[inputCount].voltSource + simulator().nodeList.size();
        simulator().stampNonLinear(vn);
        simulator().stampVoltageSource(getNode(inputCount + 1), getNode(inputCount), pins[inputCount].voltSource);
    }

    @Override
    public void stampVoltageSlope(int plus, int minus, double slope) {
        int vn = pins[inputCount].voltSource + simulator().nodeList.size();
        simulator().stampMatrix(vn, plus, -slope);
        simulator().stampMatrix(vn, minus, slope);
    }

    @Override
    public void stampCurrentSlope(int source, double slope) {
        int nodes = simulator().nodeList.size();
        simulator().stampMatrix(pins[inputCount].voltSource + nodes, source + nodes, -slope);
    }

    public void doStep() {
        function.solve(simulator(), 1e-6, false);
        simulator().stampRightSide(pins[inputCount].voltSource + simulator().nodeList.size(), function.getOffset());
    }

    public void stepFinished() {
        function.stepFinished(getNodeVoltage(inputCount) - getNodeVoltage(inputCount + 1));
    }

    public int getPostCount() {
        return inputCount + 2;
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    public int getDumpType() {
        return 212;
    }

    public boolean hasCurrentOutput() {
        return false;
    }

    public void setCurrent(int vn, double c) {
        if (pins[inputCount].voltSource == vn) {
            pins[inputCount].current = c;
            pins[inputCount + 1].current = -c;
        }
    }

    @Override
    public String getJsonTypeName() {
        return "VCVS";
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        String function = this.function.toSpice(sheet, getSpiceInputs(sheet));
        if (function == null) {
            return false;
        }
        sheet.line(sheet.name("B"), sheet.net(inputCount), sheet.net(inputCount + 1), "V=" + function);
        return true;
    }
}
