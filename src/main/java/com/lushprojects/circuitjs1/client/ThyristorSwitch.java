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

package com.lushprojects.circuitjs1.client;

/**
 * [SP_EDS_02_05] The switch of the second model of the SCR and the triac: a resistance that follows
 * a control state x smoothly. x follows the drive of the element (gate current / trigger current +
 * main current / holding current) with a short time constant, from 0 to {@link #X_MAX}. Once on, the
 * main current holds it on; where neither on nor off is consistent it settles part way on.
 */
public class ThyristorSwitch {
    static final double ON_RESISTANCE = .0105;
    static final double OFF_RESISTANCE = 10e5;
    // the range of x where the resistance goes from one to the other
    static final double X_OFF = .95;
    static final double X_ON = 1.1;
    public static final double X_MAX = 2;
    static final double TIME_CONSTANT = 1e-6;
    // how exactly x is solved for
    static final double TOLERANCE = 1e-4;

    private CircuitSimulator simulator;

    // x at the end of the last time step, and the value being tried
    private double state, trialState;
    private double resistance;
    // the range the solution is known to be in, and whether to bisect it
    private double lowState, highState;
    private boolean bisecting;
    private double lastDirection;
    // iterations since trialState changed
    private int trialCount;
    private double lastWant;

    public ThyristorSwitch(CircuitSimulator s) {
        simulator = s;
        setState(0);
    }

    public void setSimulator(CircuitSimulator s) {
        simulator = s;
    }

    /** Takes a saved value too: anything outside of the range is brought into it. */
    public void setState(double x) {
        state = Double.isFinite(x) ? Math.min(Math.max(x, 0), X_MAX) : 0;
        startIteration();
    }

    public double getState() {
        return state;
    }

    public boolean isOn() {
        return state > 1;
    }

    /** The resistance to stamp. */
    public double getResistance() {
        return resistance;
    }

    /** Smooth on a log scale. */
    static double resistanceFor(double x) {
        double u = Math.min(Math.max((x - X_OFF) / (X_ON - X_OFF), 0), 1);
        return OFF_RESISTANCE * Math.pow(ON_RESISTANCE / OFF_RESISTANCE, u * u * (3 - 2 * u));
    }

    /** Before a time step; also takes back one that failed. */
    public void startIteration() {
        trialState = state;
        resistance = resistanceFor(state);
        lowState = 0;
        highState = X_MAX;
        bisecting = false;
        lastDirection = trialCount = 0;
        lastWant = 0;
    }

    public void stepFinished() {
        state = trialState;
    }

    /**
     * Solves for x at the end of this time step (backward Euler): holds the resistance still until
     * the rest of the circuit settles, then corrects x. Solving for x in the matrix, along with the
     * voltages, often fails to converge when the switch turns on.
     *
     * @param drive   of the last solution
     * @param settled false while the junctions of the element were limited in it
     */
    public void doStep(double drive, boolean settled) {
        double k = simulator.timeStep / TIME_CONSTANT;
        // x is limited and not the drive, so that a large short pulse has the right effect
        double want = Math.min(Math.max((state + k * drive) / (1 + k), 0), X_MAX);
        double error = want - trialState;

        // far off, only the direction matters
        boolean ready = ++trialCount >= 2 && settled
                && Math.abs(want - lastWant) < Math.max(TOLERANCE, .1 * Math.abs(error));
        lastWant = want;
        if (!ready) {
            simulator.converged = false;
        } else if (Math.abs(error) > TOLERANCE && highState - lowState > 1e-9) {
            trialState = nextTrialState(want);
            resistance = resistanceFor(trialState);
            trialCount = 0;
            simulator.converged = false;
        }
    }

    private double nextTrialState(double want) {
        double x = trialState;
        double direction = Math.signum(want - x);
        if (direction > 0)
            lowState = x;
        else
            highState = x;

        // Going straight to want cannot skip over a solution while more x gives more drive. Once
        // one is passed, it is in between, and the range can be bisected.
        if (lastDirection != 0 && direction != lastDirection)
            bisecting = true;
        lastDirection = direction;

        // outside of X_OFF-X_ON the resistance does not change, so want is right if it is there too
        boolean exact = (x > X_ON && want >= X_ON) || (x < X_OFF && want <= X_OFF);
        if ((exact || !bisecting) && want > lowState && want < highState)
            return want;

        // a little past X_OFF-X_ON, to be able to leave it
        double lo = Math.max(lowState, X_OFF - .001);
        double hi = Math.min(highState, X_ON + .001);
        return lo < hi ? (lo + hi) / 2 : (lowState + highState) / 2;
    }
}
