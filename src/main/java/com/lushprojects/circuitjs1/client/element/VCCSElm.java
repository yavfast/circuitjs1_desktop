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

import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

import java.util.ArrayList;
import java.util.List;

public class VCCSElm extends ChipElm implements SourceFunction.Owner {
    int inputCount;
    // no initializer: the constructor of ChipElm calls setupPins() first
    SourceFunction function;
    public boolean broken;

    public VCCSElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                   StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        inputCount = Integer.parseInt(st.nextToken());
        setupPins();
        setExpr(CustomLogicModel.unescape(st.nextToken()));
        function.readState(st);
    }

    public VCCSElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        inputCount = 2;
        setupPins();
        setExpr(".1*(a-b)");
    }

    public String dump() {
        return function.dumpState(
                dumpValues(super.dump(), inputCount, CustomLogicModel.escape(function.getExpression())));
    }

    void setupPins() {
        sizeX = 2;
        sizeY = inputCount > 2 ? inputCount : 2;
        pins = new Pin[inputCount + 2];
        int i;
        for (i = 0; i != inputCount; i++)
            pins[i] = new Pin(i, SIDE_W, Character.toString((char) ('A' + i)));
        pins[inputCount] = new Pin(0, SIDE_E, "C+");
        pins[inputCount + 1] = new Pin(1, SIDE_E, "C-");
        setupFunction(inputCount);
        allocNodes();
    }

    void setupFunction(int inputs) {
        if (function == null)
            function = new SourceFunction(this);
        function.setPinInputs(inputs);
    }

    String getChipName() {
        return "VCCS~";
    } // ~ is for localization

    public boolean nonLinear() {
        return true;
    }

    @Override
    boolean isDigitalChip() {
        return false;
    }

    public void stamp() {
        simulator().stampNonLinear(getNode(inputCount));
        simulator().stampNonLinear(getNode(inputCount + 1));
    }

    @Override
    public double getPinInput(int n) {
        return getNodeVoltage(n);
    }

    @Override
    public boolean hasCurrentPins() {
        return false;
    }

    @Override
    public void stampPinSlope(int n, double slope) {
        stampVoltageSlope(getNode(n), 0, slope);
    }

    @Override
    public void stampVoltageSlope(int plus, int minus, double slope) {
        simulator().stampVCCurrentSource(getNode(inputCount), getNode(inputCount + 1), plus, minus, slope);
    }

    @Override
    public void stampCurrentSlope(int source, double slope) {
        simulator().stampCCCS(getNode(inputCount), getNode(inputCount + 1), source, slope);
    }

    @Override
    public void setParentList(ArrayList<CircuitElm> elmList) {
        function.resolve(elmList);
    }

    @Override
    public String getUnknownReference(List<CircuitElm> siblings) {
        return function.findUnknown(siblings);
    }

    @Override
    public boolean readsVoltage(String name) {
        return function.readsVoltage(name);
    }

    public boolean hasCurrentOutput() {
        return true;
    }

    public int getOutputNode(int n) {
        return getNode(n + inputCount);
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

        double v0 = function.solve(simulator(), 1e-9, true);
        simulator().stampCurrentSource(getNode(inputCount), getNode(inputCount + 1), function.getOffset());
        pins[inputCount].current = -v0;
        pins[inputCount + 1].current = v0;
    }

    public void stepFinished() {
        function.stepFinished(pins[inputCount].current);
    }

    public void draw(Graphics g) {
        drawChip(g);
    }

    public int getPostCount() {
        return inputCount + 2;
    }

    public int getVoltageSourceCount() {
        return 0;
    }

    int getDumpType() {
        return 213;
    }

    public boolean getConnection(int n1, int n2) {
        return comparePair(inputCount, inputCount + 1, n1, n2);
    }

    @Override
    public boolean isIdealOutput(int n) {
        return false;
    }

    public boolean hasGroundConnection(int n1) {
        return false;
    }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return function.createEditInfo("Output Function");
        if (n == 1)
            return new EditInfo("# of Inputs", inputCount, 1, 8).
                    setDimensionless();
        return null;
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0) {
            function.setExpression(ei.textf.getText(), true);
            return;
        }
        if (n == 1) {
            if (ei.value < 0 || ei.value > 8)
                return;
            inputCount = (int) ei.value;
            setupPins();
            allocNodes();
            setPoints();
        }
    }

    void setExpr(String expr) {
        function.setExpression(expr, false);
    }

    public void getInfo(String arr[]) {
        super.getInfo(arr);
        int i;
        for (i = 0; arr[i] != null; i++) ;
        arr[i] = "I = " + getCurrentText(pins[inputCount].current);
        function.addUnknownInfo(arr, i + 1);
    }

    public void reset() {
        super.reset();
        function.reset();
    }

    @Override
    public String getJsonTypeName() {
        return "VCCS";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("expression", function.getExpression());
        props.put("input_count", inputCount);
        return props;
    }

    // Same range the "# of Inputs" edit field accepts; subclasses may narrow it.
    boolean isValidInputCount(int n) {
        return n >= 0 && n <= 8;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        String newExpr = getJsonString(properties, "expression", function.getExpression());
        if (!newExpr.equals(function.getExpression()))
            setExpr(newExpr);
        int newCount = getJsonInt(properties, "input_count", inputCount);
        if (newCount != inputCount && isValidInputCount(newCount)) {
            inputCount = newCount;
            // setupPins() rebuilds pins/state arrays and calls allocNodes()
            setupPins();
        }
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        function.addJsonState(state);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        function.applyJsonState(state);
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

    /** What the inputs of the pins are in an expression; writes what is needed to read them. */
    String[] getSpiceInputs(SpiceSheet sheet) {
        String[] inputs = new String[inputCount];
        for (int i = 0; i != inputCount; i++) {
            inputs[i] = SpiceSheet.voltage(sheet.net(i));
        }
        return inputs;
    }
}
