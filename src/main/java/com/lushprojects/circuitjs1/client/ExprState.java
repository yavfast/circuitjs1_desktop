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
