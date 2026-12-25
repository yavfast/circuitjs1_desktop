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

    // [SP_EMG_02_05] null for a coil without saturation; the flux at the start of a step with what the voltage from
    // before it adds, the share of a volt at its end, and the point of the last iteration
    private SaturableCore core;
    private double startFlux, fluxPerVolt;
    // the core of the last step, null when it was a plain one: after a change of the coil, and after an operating
    // point, the current is still that of this step until the next one starts
    private SaturableCore stepCore;
    private double lastVoltage, lastCurrent, lastSlope;
    private double saturationCurrent;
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
        core = saturationCurrent > 0 ? new SaturableCore(ic, saturationCurrent, SaturableCore.AIR_PART) : null;
    }

    /** @param isat the current that halves the inductance, 0 for a coil without saturation; before {@code setup} */
    void setSaturationCurrent(double isat) {
        saturationCurrent = isat;
    }

    /** The inductance for a small change of the present current. */
    double getPresentInductance() {
        return core == null ? inductance : core.inductance(current);
    }

    private boolean isSaturable() {
        return core != null && !simulator.isDcAnalysis();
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
        if (isSaturable()) {
            simulator.stampNonLinear(n0);
            simulator.stampNonLinear(n1);
            return;
        }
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
        return core != null;
    }

    public void startIteration(double voltdiff) {
        memory.startStep(new double[] { current });
        stepCore = isSaturable() ? core : null;
        if (stepCore != null) {
            fluxPerVolt = isTrapezoidal() ? simulator.timeStep / 2 : simulator.timeStep;
            startFlux = core.flux(current) + (isTrapezoidal() ? fluxPerVolt * voltdiff : 0);
            setPoint(voltdiff);
            return;
        }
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
        if (memory.hasStepped() && stepCore != null)
            current = stepCore.current(startFlux + fluxPerVolt * voltdiff);
        else if (memory.hasStepped())
            current = voltdiff / compResistance + curSourceValue;
        return current;
    }

    private void setPoint(double voltdiff) {
        lastVoltage = voltdiff;
        lastCurrent = core.current(startFlux + fluxPerVolt * voltdiff);
        lastSlope = fluxPerVolt / core.inductance(lastCurrent);
    }

    public void doStep(double voltdiff) {
        if (isSaturable()) {
            double expected = lastCurrent + lastSlope * (voltdiff - lastVoltage);
            setPoint(voltdiff);
            if (Math.abs(expected - lastCurrent) > SaturableCore.TOLERANCE * (saturationCurrent + Math.abs(lastCurrent)))
                simulator.converged = false;
            simulator.stampConductance(n0, n1, lastSlope);
            simulator.stampCurrentSource(n0, n1, lastCurrent - lastSlope * voltdiff);
            return;
        }
        simulator.stampCurrentSource(n0, n1, curSourceValue);
    }
}
