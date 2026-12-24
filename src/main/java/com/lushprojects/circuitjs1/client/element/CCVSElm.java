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

import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.ExprState;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

import java.util.ArrayList;

public class CCVSElm extends VCCSElm {
    static int FLAG_SPICE = 2;
    VoltageElm voltageSources[];
    int outputVS;

    public CCVSElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                   StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
//	    exprString = CustomLogicModel.unescape(st.nextToken());
//	    inputCount = 2;
//	    parseExpr();
        setupPins();
    }

    public CCVSElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        exprString = "2*a";
        parseExpr();
//	    setupPins();
    }

    int inputPairCount;

    void setupPins() {
        sizeX = 2;
        sizeY = inputCount > 2 ? inputCount : 2;
        inputPairCount = inputCount / 2;
        pins = new Pin[inputCount + 2];
        int i;
        for (i = 0; i != inputPairCount; i++) {
            pins[i * 2] = new Pin(i * 2, SIDE_W, Character.toString((char) ('A' + i)) + "+");
            pins[i * 2 + 1] = new Pin(i * 2 + 1, SIDE_W, Character.toString((char) ('A' + i)) + "-");
            pins[i * 2 + 1].output = true;
        }
        pins[i * 2] = new Pin(0, SIDE_E, "V+");
        pins[i * 2].output = true;
        pins[i * 2 + 1] = new Pin(1, SIDE_E, "V-");
        exprState = new ExprState(inputPairCount);
        lastCurrents = new double[inputPairCount];
        lastSlopes = new double[inputPairCount];
        allocNodes();
    }

    String getChipName() {
        return "CCVS";
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        int i;
        if (isSpiceStyle()) {
            for (i = 0; i != inputCount; i += 2)
                pins[i + 1].voltSource = voltageSources[i / 2].getVoltageSource();
        } else {
            // voltage source (0V) between C+ and C- so we can measure current
            for (i = 0; i != inputCount; i += 2) {
                int vn1 = pins[i + 1].voltSource;
				simulator.stampVoltageSource(getNode(i), getNode(i + 1), vn1, 0);
            }
        }

        // voltage source for outputs
        int vn2 = pins[inputCount].voltSource;
        outputVS = vn2;
		simulator.stampNonLinear(vn2 + simulator().nodeList.size());
		simulator.stampVoltageSource(getNode(inputCount + 1), getNode(inputCount), vn2);
    }

    double lastCurrents[];

    double getSolvedInput(int n) {
        return pins[n * 2 + 1].current;
    }

    double getLastInput(int n) {
        return lastCurrents[n];
    }

    void setExprInput(int n, double value) {
        setCurrentExprValue(n, value);
    }

    public void doStep() {
        // converged yet?
        double convergeLimit = getConvergeLimit() * .1;
        boolean inputsSettled = true;

        int i;
        if (isSpiceStyle()) {
            for (i = 0; i != inputPairCount; i++)
                pins[i * 2 + 1].current = voltageSources[i].getCurrent();
        }

        CircuitSimulator simulator = simulator();
        for (i = 0; i != inputPairCount; i++) {
            double cur = pins[i * 2 + 1].current;
            if (Math.abs(cur - lastCurrents[i]) > convergeLimit)
				simulator.converged = inputsSettled = false;
        }

        int vno = outputVS + simulator().nodeList.size();
        if (expr != null) {
            // calculate output
            for (i = 0; i != inputPairCount; i++)
                setCurrentExprValue(i, pins[i * 2 + 1].current);
            exprState.t = simulator().t;
            exprState.timeStep = simulator().timeStep;
            double v0 = expr.eval(exprState);
            checkOutputConverged(v0, 1e-6, inputsSettled);
            double rs = v0;

            for (i = 0; i != inputPairCount; i++) {
                double cur = pins[i * 2 + 1].current;
                double dv = cur - lastCurrents[i];
                int vni = pins[i * 2 + 1].voltSource + simulator().nodeList.size();
                if (Math.abs(dv) < 1e-9)
                    dv = 1e-9;
                setCurrentExprValue(i, cur);
                double v = expr.eval(exprState);
                setCurrentExprValue(i, cur - dv);
                double v2 = expr.eval(exprState);
                double dx = (v - v2) / dv;
                if (Math.abs(dx) < 1e-6)
                    dx = sign(dx, 1e-6);
				simulator.stampMatrix(vno, vni, -dx);
                // adjust right side
                rs -= dx * cur;
                lastSlopes[i] = dx;
                //if (sim.subIterations > 1)
                //sim.console("ccedx " + i + " " + cur + " " + dx + " " + rs + " " + sim.subIterations + " " + sim.t);
                setCurrentExprValue(i, cur);
            }
			simulator.stampRightSide(vno, rs);
            lastOffset = rs;
        }

        for (i = 0; i != inputPairCount; i++)
            lastCurrents[i] = pins[i * 2 + 1].current;
    }

    public void stepFinished() {
        exprState.updateLastValues(getNodeVoltage(inputCount) - getNodeVoltage(inputCount + 1));
    }

    void setCurrentExprValue(int n, double cur) {
        // set i to current for backward compatibility
        if (n == 0 && inputPairCount < 9)
            exprState.values[8] = cur;
        exprState.values[n] = cur;
    }

    public int getPostCount() {
        return inputCount + 2;
    }

    public int getVoltageSourceCount() {
        return isSpiceStyle() ? 1 : 1 + inputPairCount;
    }

    int getDumpType() {
        return 214;
    }

    public boolean getConnection(int n1, int n2) {
        return (n1 / 2 == n2 / 2);
    }

    public boolean hasCurrentOutput() {
        return false;
    }

    boolean isSpiceStyle() {
        return (flags & FLAG_SPICE) != 0;
    }

    public void setCurrent(int vn, double c) {
        int i = 0;
        if (!isSpiceStyle()) {
            for (i = 0; i != inputCount; i += 2)
                if (pins[i + 1].voltSource == vn) {
                    pins[i].current = -c;
                    pins[i + 1].current = c;
                    return;
                }
        } else
            i = inputCount;
        if (pins[i].voltSource == vn) {
            pins[i].current = c;
            pins[i + 1].current = -c;
        }
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 1) {
            // make sure number of inputs is even
            if (ei.value < 0 || ei.value > 8 || (ei.value % 2) == 1)
                return;
            inputCount = (int) ei.value;
            setupPins();
            allocNodes();
            setPoints();
        } else
            super.setChipEditValue(n, ei);
    }

    // overrides CircuitElm.setParentList (the Vector overload left by the element-list refactor
    // was never called, so a SPICE-style source never found its input voltage sources)
    @Override
    public void setParentList(ArrayList<CircuitElm> elmList) {
        int i, j;
        if (!isSpiceStyle())
            return;

        // look for voltage sources across our inputs and use them rather than
        // creating our own.  this is useful for converting spice subcircuits
        voltageSources = new VoltageElm[inputPairCount];
        for (i = 0; i != inputCount; i += 2) {
            for (j = 0; j != elmList.size(); j++) {
                CircuitElm ce = elmList.get(j);
                if (!(ce instanceof VoltageElm))
                    continue;
                if (ce.getNode(0) == getNode(i) && ce.getNode(1) == getNode(i + 1))
                    voltageSources[i / 2] = (VoltageElm) ce;
            }
        }
    }

    public void setVoltageSource(int j, int vs) {
        if (isSpiceStyle())
            pins[inputCount].voltSource = vs;
        else
            super.setVoltageSource(j, vs);
    }

    public void getInfo(String arr[]) {
        super.getInfo(arr);
        int i = 1;
        int j;
        for (j = 0; j != inputCount; j += 2)
            arr[i++] = pins[j].text + " = " + getCurrentText(-pins[j].current);
        arr[i++] = pins[j].text + " = " + getVoltageText(getNodeVoltage(j)) + "; " + pins[j + 1].text + " = " + getVoltageText(getNodeVoltage(j + 1));
        arr[i++] = "I = " + getCurrentText(pins[j].current);
        arr[i++] = null;
    }

    @Override
    public String getJsonTypeName() {
        return "CCVS";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("expression", exprString);
        props.put("input_count", inputCount);
        return props;
    }

    @Override
    boolean isValidInputCount(int n) {
        // make sure number of inputs is even (same check as the edit dialog)
        return super.isValidInputCount(n) && (n % 2) == 0;
    }
}

