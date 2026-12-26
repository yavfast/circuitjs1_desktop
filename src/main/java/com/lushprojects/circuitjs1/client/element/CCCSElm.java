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
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

import java.util.ArrayList;

public class CCCSElm extends VCCSElm {
    static int FLAG_SPICE = 2;
    VoltageElm voltageSources[];

    public CCCSElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                   StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    public CCCSElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        setExpr("2*a");
    }

    int inputPairCount;

    void setupPins() {
        sizeX = 2;
        sizeY = inputCount > 2 ? inputCount : 2;
        pins = new Pin[inputCount + 2];
        inputPairCount = inputCount / 2;
        int i;
        for (i = 0; i != inputPairCount; i++) {
            pins[i * 2] = new Pin(i * 2, SIDE_W, Character.toString((char) ('A' + i)) + "+");
            pins[i * 2 + 1] = new Pin(i * 2 + 1, SIDE_W, Character.toString((char) ('A' + i)) + "-");
            pins[i * 2 + 1].output = true;
        }
        pins[i * 2] = new Pin(0, SIDE_E, "O+");
        pins[i * 2].output = true;
        pins[i * 2 + 1] = new Pin(1, SIDE_E, "O-");
        setupFunction(inputPairCount);
        allocNodes();
    }

    String getChipName() {
        return "CCCS";
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        int i;
        if (isSpiceStyle()) {
            for (i = 0; i != inputCount; i += 2)
                pins[i + 1].voltSource = voltageSources[i / 2].getVoltageSource();
        } else {
            // voltage sources (0V) between C+ and C- so we can measure current
            for (i = 0; i != inputCount; i += 2) {
                int vn1 = pins[i + 1].voltSource;
                simulator.stampVoltageSource(getNode(i), getNode(i + 1), vn1, 0);
            }
        }

        simulator.stampNonLinear(getNode(inputCount));
        simulator.stampNonLinear(getNode(inputCount + 1));
    }

    @Override
    public double getPinInput(int n) {
        return pins[n * 2 + 1].current;
    }

    @Override
    public boolean hasCurrentPins() {
        return true;
    }

    @Override
    public void stampPinSlope(int n, double slope) {
        stampCurrentSlope(pins[n * 2 + 1].voltSource, slope);
    }

    // get the currents of the connected voltage sources
    private void readSpiceInputs() {
        for (int i = 0; isSpiceStyle() && i != inputPairCount; i++)
            pins[i * 2 + 1].current = voltageSources[i].getCurrent();
    }

    @Override
    public void stampVoltageSlope(int plus, int minus, double slope) {
        simulator().stampVCCurrentSource(getNode(inputCount + 1), getNode(inputCount), plus, minus, slope);
    }

    @Override
    public void stampCurrentSlope(int source, double slope) {
        simulator().stampCCCS(getNode(inputCount + 1), getNode(inputCount), source, slope);
    }

    public void doStep() {
        // no current path?  give up
        if (broken) {
            pins[inputCount].current = 0;
            pins[inputCount + 1].current = 0;
            // avoid singular matrix errors
            simulator().stampResistor(getNode(inputCount), getNode(inputCount + 1), 1e8);
            return;
        }

        readSpiceInputs();
        double v0 = function.solve(simulator(), 1e-9, false);
        simulator().stampCurrentSource(getNode(inputCount + 1), getNode(inputCount), function.getOffset());
        pins[inputCount].current = v0;
        pins[inputCount + 1].current = -v0;
    }

    public void stepFinished() {
        function.stepFinished(pins[inputCount].current);
    }

    public int getPostCount() {
        return inputCount + 2;
    }

    public int getVoltageSourceCount() {
        return isSpiceStyle() ? 0 : inputPairCount;
    }

    int getDumpType() {
        return 215;
    }

    public boolean getConnection(int n1, int n2) {
        return (n1 / 2 == n2 / 2);
    }

    public boolean hasCurrentOutput() {
        return true;
    }

    boolean isSpiceStyle() {
        return (flags & FLAG_SPICE) != 0;
    }

    public void setCurrent(int vn, double c) {
        int i;
        for (i = 0; i != inputCount; i += 2)
            if (pins[i + 1].voltSource == vn) {
                pins[i].current = -c;
                pins[i + 1].current = c;
                return;
            }
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 1) {
            // make sure number of inputs is even
            if (ei.value < 0 || ei.value > 8 || (ei.value % 2) == 1)
                return;
            inputCount = (int) ei.value;
            setupPins();
            allocNodes();
            setPoints();
        } else
            super.setEditValue(n, ei);
    }

    // overrides CircuitElm.setParentList (the Vector overload left by the element-list refactor
    // was never called, so a SPICE-style source never found its input voltage sources)
    @Override
    public void setParentList(ArrayList<CircuitElm> elmList) {
        super.setParentList(elmList);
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
        function.addUnknownInfo(arr, i);
    }

    @Override
    public String getJsonTypeName() {
        return "CCCS";
    }

    @Override
    boolean isValidInputCount(int n) {
        // make sure number of inputs is even (same check as the edit dialog)
        return super.isValidInputCount(n) && (n % 2) == 0;
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        if (broken) {
            // without a path for the current the simulator puts a resistor in its place
            sheet.resistor(sheet.net(inputCount), sheet.net(inputCount + 1), 1e8);
            return true;
        }
        String function = this.function.toSpice(sheet, getSpiceInputs(sheet));
        if (function == null) {
            return false;
        }
        sheet.line(sheet.name("B"), sheet.net(inputCount + 1), sheet.net(inputCount), "I=" + function);
        return true;
    }

    @Override
    String[] getSpiceInputs(SpiceSheet sheet) {
        String[] inputs = new String[inputPairCount];
        for (int i = 0; i != inputPairCount; i++) {
            if (isSpiceStyle()) {
                // SPICE counts the current of a source from its plus into it
                String current = sheet.currentOfSourceAt(sheet.net(i * 2), sheet.net(i * 2 + 1));
                if (current == null) {
                    return null;
                }
                inputs[i] = "(-" + current + ")";
            } else {
                inputs[i] = sheet.sensedCurrent(sheet.net(i * 2), sheet.net(i * 2 + 1));
            }
        }
        return inputs;
    }
}
