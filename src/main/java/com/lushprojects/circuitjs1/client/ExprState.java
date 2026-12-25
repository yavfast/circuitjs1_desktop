package com.lushprojects.circuitjs1.client;

import java.util.List;

public class ExprState {
    public double[] values;
    public double[] lastValues;
    /** Quantities read by name, in the order of {@link ExprParser#getReferences()}, now and one step ago. */
    public double[] refValues = new double[0];
    double[] lastRefValues = new double[0];
    private boolean stepped; // a step has finished since the start
    public double lastOutput;
    public double t;
    public double timeStep;
    /** [SP_SIM_02_07] The time stands still: every rate of change is zero. */
    public boolean still;

    public ExprState(int xx) {
        //n = xx;
        values = new double[9];
        lastValues = new double[9];
        values[4] = Math.E;
    }

    public void setReferenceCount(int n) {
        refValues = new double[n];
        lastRefValues = new double[n];
    }

    /**
     * The expression was changed. While it runs a quantity both expressions read keeps its last value,
     * and a new one has none until the end of the step: its rate is 0. Before the first step (an element
     * that gets its expression after it is made) every last value is 0, as after a reset.
     */
    public void changeReferences(List<ExprReference> before, List<ExprReference> now) {
        double[] last = lastRefValues;
        setReferenceCount(now.size());
        if (!stepped)
            return;
        for (int i = 0; i != lastRefValues.length; i++) {
            int k = before.indexOf(now.get(i));
            lastRefValues[i] = k < 0 ? Double.NaN : last[k];
        }
    }

    double getRefChange(int i) {
        return Double.isNaN(lastRefValues[i]) ? 0 : refValues[i] - lastRefValues[i];
    }

    public void updateLastValues(double lastOut) {
        lastOutput = lastOut;
        stepped = true;
        int i;
        for (i = 0; i != values.length; i++)
            lastValues[i] = values[i];
        for (i = 0; i != refValues.length; i++)
            lastRefValues[i] = refValues[i];
    }

    /**
     * [SP_EXP_02_09] What the next step reads of the last one: the output, the first {@code inputs} values
     * and the quantities read by name, NaN for one that has no last value yet.
     *
     * @return null before the first step
     */
    public double[] getLast(int inputs) {
        if (!stepped)
            return null;
        double[] last = new double[1 + inputs + lastRefValues.length];
        last[0] = lastOutput;
        for (int i = 0; i != inputs; i++)
            last[1 + i] = lastValues[i];
        for (int i = 0; i != lastRefValues.length; i++)
            last[1 + inputs + i] = lastRefValues[i];
        return last;
    }

    /** Goes on from what {@link #getLast} gave; an array of another length or without its numbers is ignored. */
    public void setLast(double[] last, int inputs) {
        if (last == null || last.length != 1 + inputs + lastRefValues.length)
            return;
        for (int i = 0; i != 1 + inputs; i++)
            if (!Double.isFinite(last[i]))
                return;
        lastOutput = last[0];
        // the present values too: a source without a current path finishes steps without reading its inputs
        for (int i = 0; i != inputs; i++)
            values[i] = last[1 + i];
        System.arraycopy(values, 0, lastValues, 0, values.length);
        for (int i = 0; i != lastRefValues.length; i++) {
            double x = last[1 + inputs + i];
            refValues[i] = Double.isFinite(x) ? x : 0;
            lastRefValues[i] = Double.isFinite(x) ? x : Double.NaN;
        }
        stepped = true;
    }

    public void reset() {
        for (int i = 0; i != values.length; i++)
            lastValues[i] = 0;
        for (int i = 0; i != lastRefValues.length; i++)
            lastRefValues[i] = 0;
        lastOutput = 0;
        timeStep = 0;
        stepped = false;
    }
}
