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
 * [SP_EDS_02_05] The junction capacitance of the second model of the SCR and the triac, from the
 * anode (or MT2) to the gate junction. A fast change of the anode voltage triggers them by the
 * current through it (dV/dt triggering). Does nothing while the capacitance is 0, the default.
 */
public class JunctionCapacitor {
    private CircuitSimulator simulator;
    private double capacitance;
    // Voltage at the end of the last time step, kept without a capacitance too, so that setting one
    // causes no jump. NaN before the first step: it then starts with the voltage there is, so that
    // starting a circuit does not trigger the element.
    private double voltage = Double.NaN;
    private double current;

    public JunctionCapacitor(CircuitSimulator s) {
        simulator = s;
    }

    public void setSimulator(CircuitSimulator s) {
        simulator = s;
    }

    public double getCapacitance() {
        return capacitance;
    }

    /** Takes no value that is negative or not a number. */
    public void setCapacitance(double c) {
        if (Double.isFinite(c) && c >= 0)
            capacitance = c;
    }

    /** NaN before the first step. */
    public double getVoltage() {
        return voltage;
    }

    public void setVoltage(double v) {
        voltage = v;
    }

    public double getCurrent() {
        return current;
    }

    public void reset() {
        voltage = Double.NaN;
        current = 0;
    }

    // the voltage at the start of the step
    private double startVoltage(double voltdiff) {
        return Double.isNaN(voltage) ? voltdiff : voltage;
    }

    /** Backward Euler. */
    public void stamp(int n0, int n1) {
        if (capacitance > 0)
            simulator.stampConductance(n0, n1, capacitance / simulator.timeStep);
    }

    public void doStep(int n0, int n1, double voltdiff) {
        if (capacitance > 0)
            simulator.stampCurrentSource(n0, n1,
                    -startVoltage(voltdiff) * capacitance / simulator.timeStep);
    }

    public void calculateCurrent(double voltdiff) {
        current = capacitance > 0
                ? (voltdiff - startVoltage(voltdiff)) * capacitance / simulator.timeStep : 0;
    }

    public void stepFinished(double voltdiff) {
        voltage = voltdiff;
    }
}
