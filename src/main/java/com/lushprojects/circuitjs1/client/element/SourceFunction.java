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

import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Expr;
import com.lushprojects.circuitjs1.client.ExprParser;
import com.lushprojects.circuitjs1.client.ExprReference;
import com.lushprojects.circuitjs1.client.ExprState;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * [SP_EOA_02_02] The output function of a controlled source and its solution by Newton's method.
 * The inputs are the pins of the source, then the quantities the expression reads by name
 * ([SP_ESRC_02_07]). The source stamps the linearization itself.
 */
final class SourceFunction {

    /** What the function needs of the controlled source it belongs to. */
    interface Owner {
        /** Input n of the pins as solved: a voltage, or a current for the current-controlled sources. */
        double getPinInput(int n);

        /** Whether the inputs of the pins are currents. */
        boolean hasCurrentPins();

        /** Stamps d(output)/d(pin input n). */
        void stampPinSlope(int n, double slope);

        /** Stamps d(output)/d(voltage from node plus to node minus). */
        void stampVoltageSlope(int plus, int minus, double slope);

        /** Stamps d(output)/d(current of a voltage source). */
        void stampCurrentSlope(int source, double slope);
    }

    // How long a step is held for its output, see checkOutputConverged(). An attempt at an adaptive step has
    // 100 iterations, so a smooth function gets a smaller time step before MAX_OUTPUT_RETRIES is reached.
    private static final int MAX_OUTPUT_RETRIES = 100;
    private static final int MAX_JUMP_ITERATIONS = 20;
    private static final int JUMP_TEST_AFTER = 5;
    // in a text line: this quantity has no last value yet
    private static final String NO_VALUE = "?";

    private final Owner owner;
    private String text = "";
    private Expr expr;
    private ExprState state = new ExprState(0);
    private int pinInputs;
    private List<ExprReference> references = new ArrayList<>();
    // the labeled node, voltmeter or ammeter each name means; null for a name nothing has
    private CircuitElm[] targets = new CircuitElm[0];

    private double[] lastInputs = new double[0];
    // the linearization stamped last: output = lastOffset + sum(lastSlopes[i] * input i)
    private double[] lastSlopes = new double[0];
    private double lastOffset;

    private int outputMismatches; // iterations with a wrong output in this attempt at a step
    private int outputRetries; // those of them with settled inputs
    private int jumpIterations; // those of them since a jump of the function was found
    private boolean jumpFound;

    SourceFunction(Owner owner) {
        this.owner = owner;
    }

    String getExpression() {
        return text;
    }

    /**
     * Only an interactive edit may alert; during load or import a parse error is logged instead.
     */
    void setExpression(String expression, boolean interactive) {
        if (expr != null && expression.equals(text))
            return;
        text = expression;
        ExprParser parser = new ExprParser(expression);
        expr = parser.parseExpression();
        List<ExprReference> before = references;
        references = parser.getReferences();
        targets = new CircuitElm[references.size()];
        state.changeReferences(before, references);
        allocInputs();
        String err = parser.gotError();
        if (err == null)
            return;
        String msg = Locale.LS("Parse error in expression") + ": " + expression + ": " + err;
        CirSim.console(msg);
        if (interactive)
            Window.alert(msg);
    }

    /** The pins of the source were made anew: with another number of them the state is forgotten. */
    void setPinInputs(int n) {
        // an edit of a property sets the pins again: the last step stays
        if (pinInputs == n)
            return;
        pinInputs = n;
        state = new ExprState(n);
        state.setReferenceCount(references.size());
        allocInputs();
    }

    private void allocInputs() {
        int n = pinInputs + references.size();
        lastInputs = new double[n];
        lastSlopes = new double[n];
    }

    EditInfo createEditInfo(String title) {
        EditInfo ei = new EditInfo(EditInfo.makeLink("customfunction.html", title), 0, -1, -1);
        ei.text = text;
        ei.disallowSliders();
        return ei;
    }

    // ---- names ([SP_ESRC_02_07])

    /** Finds what the names mean among the elements the source stands with. */
    void resolve(List<CircuitElm> siblings) {
        for (int k = 0; k != targets.length; k++)
            targets[k] = find(references.get(k), siblings);
    }

    /** @return the first name that no sibling has, as the expression writes it, or null */
    String findUnknown(List<CircuitElm> siblings) {
        for (ExprReference ref : references)
            if (find(ref, siblings) == null)
                return ref.toString();
        return null;
    }

    boolean readsVoltage(String name) {
        for (ExprReference ref : references)
            if (!ref.current && ref.name.equals(name))
                return true;
        return false;
    }

    private static CircuitElm find(ExprReference ref, List<CircuitElm> siblings) {
        CircuitElm meter = null;
        for (CircuitElm ce : siblings) {
            // a labeled node goes before a voltmeter of the same name
            if (!ref.current && ce instanceof LabeledNodeElm && ((LabeledNodeElm) ce).text.equals(ref.name))
                return ce;
            if (meter == null && (ref.current ? ce instanceof AmmeterElm : ce instanceof ProbeElm)
                    && ref.name.equals(ref.current ? ((AmmeterElm) ce).label : ((ProbeElm) ce).label))
                meter = ce;
        }
        return meter;
    }

    /** Adds a line for each name the last search did not find. */
    void addUnknownInfo(String[] arr, int i) {
        for (int k = 0; k != targets.length && i < arr.length - 1; k++)
            if (targets[k] == null)
                arr[i++] = Locale.LS("unknown name") + ": " + references.get(k);
        if (i < arr.length)
            arr[i] = null;
    }

    /** @return the expression for SPICE with these texts for the pin inputs, or null when it has no equivalent */
    String toSpice(SpiceSheet sheet, String[] pinTexts) {
        if (expr == null || pinTexts == null)
            return null;
        String[] texts = new String[references.size()];
        for (int k = 0; k != texts.length; k++) {
            CircuitElm target = targets[k] != null ? targets[k] : find(references.get(k), sheet.getElements());
            if (target instanceof AmmeterElm)
                texts[k] = sheet.sourceCurrent(target);
            else if (target instanceof ProbeElm)
                texts[k] = "(" + SpiceSheet.voltage(sheet.netOf(target, 0)) + "-" + SpiceSheet.voltage(sheet.netOf(target, 1)) + ")";
            else if (target != null)
                texts[k] = SpiceSheet.voltage(sheet.netOf(target, 0));
        }
        String text = expr.toSpice(pinTexts, texts);
        if (text != null && expr.hasOpenPower())
            sheet.noteSimplified("a power with a changing exponent takes the magnitude of its base");
        return text;
    }

    // ---- solution

    private boolean isCurrent(int i) {
        return i < pinInputs ? owner.hasCurrentPins() : references.get(i - pinInputs).current;
    }

    private double getInput(int i) {
        if (i < pinInputs)
            return owner.getPinInput(i);
        CircuitElm target = targets[i - pinInputs];
        if (target == null)
            return 0;
        if (target instanceof AmmeterElm)
            return target.getCurrent();
        return target.getNodeVoltage(0) - (target instanceof ProbeElm ? target.getNodeVoltage(1) : 0);
    }

    private void setExprInput(int i, double value) {
        if (i >= pinInputs) {
            state.refValues[i - pinInputs] = value;
            return;
        }
        // set i to the first current for backward compatibility
        if (i == 0 && owner.hasCurrentPins())
            state.values[8] = value;
        state.values[i] = value;
    }

    private void stampSlope(int i, double slope) {
        if (i < pinInputs) {
            owner.stampPinSlope(i, slope);
            return;
        }
        CircuitElm target = targets[i - pinInputs];
        if (target instanceof AmmeterElm)
            owner.stampCurrentSlope(target.voltSource, slope);
        else if (target != null)
            owner.stampVoltageSlope(target.getNode(0), target instanceof ProbeElm ? target.getNode(1) : 0, slope);
    }

    // get maximum change in voltage per step when testing for convergence.  be more lenient over time
    private static double getConvergeLimit(CircuitSimulator simulator) {
        if (simulator.subIterations < 10)
            return .001;
        if (simulator.subIterations < 200)
            return .01;
        return .1;
    }

    /**
     * One iteration: checks the convergence of the last one and has the source stamp the slopes at
     * the solved inputs.
     *
     * @param floor  difference of the output that is always small enough (V or A)
     * @param negate the source stamps the function with the opposite sign
     * @return the output at the solved inputs, with the sign it is stamped with; what the slopes do
     *         not give is {@link #getOffset()}
     */
    double solve(CircuitSimulator simulator, double floor, boolean negate) {
        double limit = getConvergeLimit(simulator);
        boolean inputsSettled = true;
        int n = lastInputs.length;
        for (int i = 0; i != n; i++) {
            double x = getInput(i);
            if (Math.abs(x - lastInputs[i]) > (isCurrent(i) ? limit * .1 : limit))
                simulator.converged = inputsSettled = false;
            setExprInput(i, x);
        }
        state.t = simulator.t;
        state.still = simulator.isDcAnalysis();
        state.timeStep = state.still ? 0 : simulator.timeStep;
        double sign = negate ? -1 : 1;
        double output = sign * expr.eval(state);
        checkOutputConverged(simulator, output, floor, inputsSettled);

        double offset = output;
        for (int i = 0; i != n; i++) {
            double x = getInput(i);
            double dx = x - lastInputs[i];
            double least = isCurrent(i) ? 1e-9 : 1e-6;
            if (Math.abs(dx) < least)
                dx = least;
            double v = sign * expr.eval(state);
            setExprInput(i, x - dx);
            double slope = (v - sign * expr.eval(state)) / dx;
            setExprInput(i, x);
            if (Math.abs(slope) < 1e-6)
                slope = slope > 0 ? 1e-6 : -1e-6;
            stampSlope(i, slope);
            lastSlopes[i] = slope;
            // adjust right side
            offset -= slope * x;
        }
        lastOffset = offset;
        for (int i = 0; i != n; i++)
            lastInputs[i] = getInput(i);
        return output;
    }

    /** @return the part of the output the stamped slopes do not give */
    double getOffset() {
        return lastOffset;
    }

    /**
     * The solved output comes from the linearization stamped last; the step has converged
     * only when it agrees with the output function at the solved inputs. An input may settle within its
     * own limit while a steep function still gives a different output.
     * A function that jumps inside a feedback loop (a comparator, a bang-bang regulator) may have no
     * solution at all: once a jump is found between two iterations, settled inputs are enough after
     * {@link #MAX_JUMP_ITERATIONS} more.
     */
    private void checkOutputConverged(CircuitSimulator simulator, double output, double floor, boolean inputsSettled) {
        if (simulator.subIterations == 0) {
            outputMismatches = outputRetries = jumpIterations = 0;
            jumpFound = false;
        }
        double solved = lastOffset;
        for (int i = 0; i != lastSlopes.length; i++)
            solved += lastSlopes[i] * getInput(i);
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
            simulator.converged = false;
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
            setExprInput(i, getInput(i));
        double left = Math.abs(atHi - atLo);
        return left > tolerance && left > change / 16;
    }

    // the output function on the way from the last inputs (0) to the solved ones (1)
    private double evalBetween(double part) {
        for (int i = 0; i != lastSlopes.length; i++)
            setExprInput(i, lastInputs[i] + (getInput(i) - lastInputs[i]) * part);
        return expr.eval(state);
    }

    /** The step is accepted: its values become the last ones. */
    void stepFinished(double output) {
        state.updateLastValues(output);
    }

    void reset() {
        state.reset();
        allocInputs();
        lastOffset = 0;
    }

    // ---- saved state ([SP_EXP_02_09])

    // null when the next step does not depend on the last one
    private double[] getLast() {
        return expr.readsPast() ? state.getLast(pinInputs) : null;
    }

    private void setLast(double[] last) {
        state.setLast(last, pinInputs);
        // the first current stands for i as well, see setExprInput()
        if (last != null && pinInputs > 0 && owner.hasCurrentPins())
            state.values[8] = state.lastValues[8] = state.lastValues[0];
    }

    /** Adds the state to the end of the text line of the source. */
    String dumpState(String line) {
        double[] last = getLast();
        if (last == null)
            return line;
        StringBuilder sb = new StringBuilder(line);
        for (double x : last)
            sb.append(' ').append(Double.isFinite(x) ? CircuitElm.dumpValue(x) : NO_VALUE);
        return sb.toString();
    }

    /** Reads what {@link #dumpState} wrote; the expression and the inputs are set. */
    void readState(StringTokenizer st) {
        if (!expr.readsPast())
            return;
        double[] last = new double[1 + pinInputs + references.size()];
        for (int i = 0; i != last.length; i++) {
            String token = st.peekToken();
            if (token == null || token.startsWith("#"))
                return;
            last[i] = CircuitElm.parseDouble(st.nextToken(), Double.NaN);
        }
        String rest = st.peekToken();
        if (rest == null || rest.startsWith("#"))
            setLast(last);
    }

    void addJsonState(Map<String, Object> json) {
        double[] last = getLast();
        if (last == null)
            return;
        List<Object> values = new ArrayList<>();
        for (double x : last)
            values.add(Double.isFinite(x) ? (Object) x : null); // JSON has no NaN
        json.put("last_step", values);
    }

    void applyJsonState(Map<String, Object> json) {
        Object values = json == null ? null : json.get("last_step");
        if (!(values instanceof List) || !expr.readsPast())
            return;
        List<?> list = (List<?>) values;
        double[] last = new double[list.size()];
        for (int i = 0; i != last.length; i++)
            last[i] = list.get(i) instanceof Number ? ((Number) list.get(i)).doubleValue() : Double.NaN;
        setLast(last);
    }
}
