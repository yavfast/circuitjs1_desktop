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

package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitSimulator;

public class Inductor {
    public static final int FLAG_BACK_EULER = 2;

    /** [SP_SIM_02_07] A coil at the DC operating point: a short circuit, with a resistance for the solution to exist. */
    static final double DC_RESISTANCE = 1e-3;

    private CircuitSimulator simulator;

    int n0, n1;
    int flags;

    double inductance;
    double compResistance, current;
    double curSourceValue;
    private final CoilMemory memory = new CoilMemory();

    public Inductor(CircuitSimulator s) {
        simulator = s;
    }

    public void setSimulator(CircuitSimulator s) {
        simulator = s;
    }

    public void setup(double ic, double cr, int f) {
        inductance = ic;
        current = cr;
        flags = f;
    }

    public boolean isTrapezoidal() {
        return (flags & FLAG_BACK_EULER) == 0;
    }

    public void reset() {
        resetTo(0);
    }

    public void resetTo(double c) {
        curSourceValue = current = c;
        memory.restart();
    }

    public void stamp(int n0, int n1) {
        // inductor companion model using trapezoidal or backward euler
        // approximations (Norton equivalent) consists of a current
        // source in parallel with a resistor.  Trapezoidal is more
        // accurate than backward euler but can cause oscillatory behavior.
        // The oscillation is a real problem in circuits with switches.
        this.n0 = n0;
        this.n1 = n1;
        if (simulator.isDcAnalysis())
            compResistance = DC_RESISTANCE;
        else if (isTrapezoidal())
            compResistance = 2 * inductance / simulator.timeStep;
        else // backward euler
            compResistance = inductance / simulator.timeStep;
        simulator.stampResistor(this.n0, this.n1, compResistance);
        simulator.stampRightSide(this.n0);
        simulator.stampRightSide(this.n1);
    }

    /** Whether the current is that of a step: right after a reset or a load it is not. */
    boolean hasStepped() {
        return memory.hasStepped();
    }

    public boolean nonLinear() {
        return false;
    }

    public void startIteration(double voltdiff) {
        memory.startStep(new double[] { current });
        if (simulator.isDcAnalysis())
            curSourceValue = 0;
        else if (isTrapezoidal())
            curSourceValue = voltdiff / compResistance + current;
        else // backward euler
            curSourceValue = current;
    }

    /** @return the current from before the attempt */
    public double stepFailed() {
        double[] start = { current };
        memory.stepFailed(start);
        return current = start[0];
    }

    public double calculateCurrent(double voltdiff) {
        if (memory.hasStepped())
            current = voltdiff / compResistance + curSourceValue;
        return current;
    }

    public void doStep(double voltdiff) {
        simulator.stampCurrentSource(n0, n1, curSourceValue);
    }
}
