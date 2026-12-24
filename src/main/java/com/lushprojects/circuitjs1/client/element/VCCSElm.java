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

import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Expr;
import com.lushprojects.circuitjs1.client.ExprParser;
import com.lushprojects.circuitjs1.client.ExprState;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public class VCCSElm extends ChipElm {
    double gain;
    int inputCount;
    Expr expr;
    ExprState exprState;
    String exprString;
    public boolean broken;

    public VCCSElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                   StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        inputCount = Integer.parseInt(st.nextToken());
        exprString = CustomLogicModel.unescape(st.nextToken());
        parseExpr();
        setupPins();
    }

    public VCCSElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        inputCount = 2;
        exprString = ".1*(a-b)";
        parseExpr();
        setupPins();
    }

    public String dump() {
        return dumpValues(super.dump(), inputCount, CustomLogicModel.escape(exprString));
    }

    double lastVolts[];

    // the linearization stamped last: output = lastOffset + sum(lastSlopes[i] * input i)
    double lastSlopes[];
    double lastOffset;

    // How long a step is held for its output, see checkOutputConverged(). An attempt at an adaptive step has
    // 100 iterations, so a smooth function gets a smaller time step before MAX_OUTPUT_RETRIES is reached.
    private static final int MAX_OUTPUT_RETRIES = 100;
    private static final int MAX_JUMP_ITERATIONS = 20;
    private static final int JUMP_TEST_AFTER = 5;
    private int outputMismatches; // iterations with a wrong output in this attempt at a step
    private int outputRetries; // those of them with settled inputs
    private int jumpIterations; // those of them since a jump of the function was found
    private boolean jumpFound;

    void setupPins() {
        sizeX = 2;
        sizeY = inputCount > 2 ? inputCount : 2;
        pins = new Pin[inputCount + 2];
        int i;
        for (i = 0; i != inputCount; i++)
            pins[i] = new Pin(i, SIDE_W, Character.toString((char) ('A' + i)));
        pins[inputCount] = new Pin(0, SIDE_E, "C+");
        pins[inputCount + 1] = new Pin(1, SIDE_E, "C-");
        lastVolts = new double[inputCount];
        lastSlopes = new double[inputCount];
        exprState = new ExprState(inputCount);
        allocNodes();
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

    double sign(double a, double b) {
        return a > 0 ? b : -b;
    }

    double getConvergeLimit() {
        // get maximum change in voltage per step when testing for convergence.  be more lenient over time
        if (simulator().subIterations < 10)
            return .001;
        if (simulator().subIterations < 200)
            return .01;
        return .1;
    }

    /** Input n of the output function as solved: a voltage, or a current for the current-controlled sources. */
    double getSolvedInput(int n) {
        return getNodeVoltage(n);
    }

    /** Input n in the previous iteration. */
    double getLastInput(int n) {
        return lastVolts[n];
    }

    void setExprInput(int n, double value) {
        exprState.values[n] = value;
    }

    /**
     * [SP_EOA_02_02] The solved output comes from the linearization stamped last; the step has converged
     * only when it agrees with the output function at the solved inputs. An input may settle within its
     * own limit while a steep function still gives a different output.
     * A function that jumps inside a feedback loop (a comparator, a bang-bang regulator) may have no
     * solution at all: once a jump is found between two iterations, settled inputs are enough after
     * {@link #MAX_JUMP_ITERATIONS} more.
     *
     * @param output        the function's value at the solved inputs, with the sign it is stamped with
     * @param floor         difference that is always small enough (V or A)
     * @param inputsSettled the inputs passed their own convergence check
     */
    void checkOutputConverged(double output, double floor, boolean inputsSettled) {
        if (simulator().subIterations == 0) {
            outputMismatches = outputRetries = jumpIterations = 0;
            jumpFound = false;
        }
        double solved = lastOffset;
        for (int i = 0; i != lastSlopes.length; i++)
            solved += lastSlopes[i] * getSolvedInput(i);
        double tolerance = Math.max(floor, Math.abs(output) * .001);
        if (!(Math.abs(solved - output) > tolerance))
            return;
        outputMismatches++;
        if (inputsSettled)
            outputRetries++;
        if (!jumpFound && outputMismatches >= JUMP_TEST_AFTER)
            jumpFound = jumpsSinceLastIteration(tolerance);
        if (jumpFound)
            jumpIterations++;
        if (jumpFound ? jumpIterations <= MAX_JUMP_ITERATIONS : outputRetries <= MAX_OUTPUT_RETRIES)
            simulator().converged = false;
    }

    /**
     * Whether the output function jumps between the inputs of the previous iteration and the solved ones:
     * halves the way between them, keeping the half where the function changes more. The change of a
     * smooth function, however steep, vanishes; a jump stays.
     */
    private boolean jumpsSinceLastIteration(double tolerance) {
        double lo = 0, hi = 1;
        double atLo = evalBetween(lo), atHi = evalBetween(hi);
        double change = Math.abs(atHi - atLo);
        for (int i = 0; i != 36 && Math.abs(atHi - atLo) > tolerance; i++) {
            double mid = (lo + hi) / 2;
            double atMid = evalBetween(mid);
            if (Math.abs(atMid - atLo) > Math.abs(atHi - atMid)) {
                hi = mid;
                atHi = atMid;
            } else {
                lo = mid;
                atLo = atMid;
            }
        }
        for (int i = 0; i != lastSlopes.length; i++)
            setExprInput(i, getSolvedInput(i));
        double left = Math.abs(atHi - atLo);
        return left > tolerance && left > change / 16;
    }

    // the output function on the way from the last inputs (0) to the solved ones (1)
    private double evalBetween(double part) {
        for (int i = 0; i != lastSlopes.length; i++)
            setExprInput(i, getLastInput(i) + (getSolvedInput(i) - getLastInput(i)) * part);
        return expr.eval(exprState);
    }

    public boolean hasCurrentOutput() {
        return true;
    }

    public int getOutputNode(int n) {
        return getNode(n + inputCount);
    }

    public void doStep() {
        int i;

        // no current path?  give up
        if (broken) {
            pins[inputCount].current = 0;
            pins[inputCount + 1].current = 0;
            // avoid singular matrix errors
            simulator().stampResistor(getNode(inputCount), getNode(inputCount + 1), 1e8);
            return;
        }

        // converged yet?
        double convergeLimit = getConvergeLimit();
        boolean inputsSettled = true;
        for (i = 0; i != inputCount; i++) {
            if (Math.abs(getNodeVoltage(i) - lastVolts[i]) > convergeLimit) {
                simulator().converged = inputsSettled = false;
//        	    sim.console("vcvs " + i + " " + getNodeVoltage(i) + " " + lastVolts[i] + " " + sim.subIterations);
            }
//        	if (Double.isNaN(getNodeVoltage(i)))
//        	    setNodeVoltageDirect(i, 0);
        }
        if (expr != null) {
            // calculate output
            for (i = 0; i != inputCount; i++)
                exprState.values[i] = getNodeVoltage(i);
            exprState.t = simulator().t;
            exprState.timeStep = simulator().timeStep;
            double v0 = -expr.eval(exprState);
            checkOutputConverged(v0, 1e-9, inputsSettled);
            double rs = v0;

            // calculate and stamp output derivatives
            for (i = 0; i != inputCount; i++) {
                double vi = getNodeVoltage(i);
                double dv = vi - lastVolts[i];
                if (Math.abs(dv) < 1e-6)
                    dv = 1e-6;
                exprState.values[i] = vi;
                double v = -expr.eval(exprState);
                exprState.values[i] = vi - dv;
                double v2 = -expr.eval(exprState);
                double dx = (v - v2) / dv;
                if (Math.abs(dx) < 1e-6)
                    dx = sign(dx, 1e-6);
                simulator().stampVCCurrentSource(getNode(inputCount), getNode(inputCount + 1), getNode(i), 0, dx);
                //if (sim.subIterations > 1)
                //sim.console("ccedx " + i + " " + dx + " " + sim.subIterations + " " + sim.t);
                // adjust right side
                rs -= dx * vi;
                lastSlopes[i] = dx;
                exprState.values[i] = vi;
            }
//        	sim.console("ccers " + rs);
            simulator().stampCurrentSource(getNode(inputCount), getNode(inputCount + 1), rs);
            lastOffset = rs;
            pins[inputCount].current = -v0;
            pins[inputCount + 1].current = v0;
        }

        for (i = 0; i != inputCount; i++)
            lastVolts[i] = getNodeVoltage(i);
    }

    public void stepFinished() {
        exprState.updateLastValues(pins[inputCount].current);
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
        if (n == 0) {
            EditInfo ei = new EditInfo(EditInfo.makeLink("customfunction.html", "Output Function"), 0, -1, -1);
            ei.text = exprString;
            ei.disallowSliders();
            return ei;
        }
        if (n == 1)
            return new EditInfo("# of Inputs", inputCount, 1, 8).
                    setDimensionless();
        return null;
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0) {
            exprString = ei.textf.getText();
            parseExpr(true);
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
        exprString = expr;
        parseExpr();
    }

    void parseExpr() {
        parseExpr(false);
    }

    // Only an interactive edit may alert; during load/import a parse error is logged instead.
    void parseExpr(boolean interactive) {
        ExprParser parser = new ExprParser(exprString);
        expr = parser.parseExpression();
        String err = parser.gotError();
        if (err == null)
            return;
        String msg = Locale.LS("Parse error in expression") + ": " + exprString + ": " + err;
        CirSim.console(msg);
        if (interactive)
            Window.alert(msg);
    }

    public void getInfo(String arr[]) {
        super.getInfo(arr);
        int i;
        for (i = 0; arr[i] != null; i++) ;
        arr[i] = "I = " + getCurrentText(pins[inputCount].current);
    }

    public void reset() {
        super.reset();
        exprState.reset();
    }

    @Override
    public String getJsonTypeName() {
        return "VCCS";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("expression", exprString);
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
        String newExpr = getJsonString(properties, "expression", exprString);
        if (!newExpr.equals(exprString)) {
            exprString = newExpr;
            parseExpr();
        }
        int newCount = getJsonInt(properties, "input_count", inputCount);
        if (newCount != inputCount && isValidInputCount(newCount)) {
            inputCount = newCount;
            // setupPins() rebuilds pins/state arrays and calls allocNodes()
            setupPins();
        }
    }
}

