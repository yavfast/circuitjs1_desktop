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

import com.lushprojects.circuitjs1.client.ExprState;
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
        lastVolts = new double[inputCount];
        lastSlopes = new double[inputCount];
        exprState = new ExprState(inputCount);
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

    public void doStep() {
        int i;
        // converged yet?
        double convergeLimit = getConvergeLimit();
        boolean inputsSettled = true;
        for (i = 0; i != inputCount; i++) {
            if (Math.abs(getNodeVoltage(i) - lastVolts[i]) > convergeLimit)
                simulator().converged = inputsSettled = false;
//        	if (Double.isNaN(getNodeVoltage(i)))
//        	    setNodeVoltageDirect(i, 0);
        }
        int vn = pins[inputCount].voltSource + simulator().nodeList.size();
        if (expr != null) {
            // calculate output
            for (i = 0; i != inputCount; i++)
                exprState.values[i] = getNodeVoltage(i);
            exprState.t = simulator().t;
            exprState.timeStep = simulator().timeStep;
            double v0 = expr.eval(exprState);
            checkOutputConverged(v0, 1e-6, inputsSettled);
            double rs = v0;

            // calculate and stamp output derivatives
            for (i = 0; i != inputCount; i++) {
                double vi = getNodeVoltage(i);
                double dv = vi - lastVolts[i];
                if (Math.abs(dv) < 1e-6)
                    dv = 1e-6;
                exprState.values[i] = vi;
                double v = expr.eval(exprState);
                exprState.values[i] = vi - dv;
                double v2 = expr.eval(exprState);
                double dx = (v - v2) / dv;
                if (Math.abs(dx) < 1e-6)
                    dx = sign(dx, 1e-6);
//        	    if (sim.subIterations > 1)
//        		sim.console("ccedx " + i + " " + dx + " v " + v + " v2 " + v2 + " dv " + dv + " lv " + lastVolts[i] + " " + getNodeVoltage(i) + " " + sim.subIterations + " " + sim.t);
                simulator().stampMatrix(vn, getNode(i), -dx);
                // adjust right side
                rs -= dx * vi;
                lastSlopes[i] = dx;
                exprState.values[i] = vi;
            }
            simulator().stampRightSide(vn, rs);
            lastOffset = rs;
        }

        for (i = 0; i != inputCount; i++)
            lastVolts[i] = getNodeVoltage(i);
    }

    public void stepFinished() {
        exprState.updateLastValues(getNodeVoltage(inputCount) - getNodeVoltage(inputCount + 1));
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
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("expression", exprString);
        props.put("input_count", inputCount);
        return props;
    }
}

