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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.lushprojects.circuitjs1.client.StringTokenizer;

/**
 * What the coils of an element need of the last finished step. Trapezoidal integration needs their
 * voltages beside the currents ([SP_ELC_02_06]); the nodes of a loaded circuit start from zero, so
 * the first step takes the voltages from here. A step tried again needs the currents from before it.
 */
final class CoilMemory {
    private static final String JSON_KEY = "coil_voltages";

    // null when nothing was loaded, or the first step is over
    private double[] values;

    // before the first step the currents are the ones set by a load, after a failed one those from
    // before it; an analysis writes the voltage of a grounded node, which must not compute them anew
    private boolean stepped;
    private double[] startCurrents;

    /** Whether the voltages at the nodes and the companion sources are those of a step. */
    boolean hasStepped() {
        return stepped;
    }

    /** At the start of a step, with the currents of the last finished one. */
    void startStep(double[] currents) {
        stepped = true;
        startCurrents = new double[currents.length];
        System.arraycopy(currents, 0, startCurrents, 0, currents.length);
    }

    /** The attempt has changed the currents: puts back those from before it. */
    void stepFailed(double[] currents) {
        if (startCurrents != null && startCurrents.length == currents.length)
            System.arraycopy(startCurrents, 0, currents, 0, currents.length);
        stepped = false;
    }

    /** The currents were set from outside: a load or a reset. */
    void restart() {
        stepped = false;
        values = null;
    }

    /** Reads {@code count} values at the end of an element line. */
    void read(StringTokenizer st, int count) {
        values = CircuitElm.readSavedState(st, count);
    }

    /** From now on the nodes have the voltages. */
    void stepFinished() {
        values = null;
    }

    /** Puts the loaded values in place of the voltages at the nodes, until the first step is over. */
    double[] orElse(double[] present) {
        return values != null && values.length == present.length ? values : present;
    }

    /** Whether there is something to save: a coil at zero volts goes on without it. */
    static boolean areKnown(double[] voltages) {
        boolean known = false;
        for (double v : voltages) {
            if (!Double.isFinite(v))
                return false;
            known |= v != 0;
        }
        return known;
    }

    /** The end of the element line. */
    static String dump(double[] voltages) {
        StringBuilder sb = new StringBuilder();
        for (double v : voltages)
            sb.append(' ').append(CircuitElm.dumpValue(v));
        return sb.toString();
    }

    static void addJsonState(Map<String, Object> state, double[] voltages) {
        if (!areKnown(voltages))
            return;
        List<Object> list = new ArrayList<>();
        for (double v : voltages)
            list.add(v);
        state.put(JSON_KEY, list);
    }

    /** A state without voltages is of coils at zero volts: the nodes inside the element are not in it. */
    void applyJsonState(Map<String, Object> state, int count) {
        applyJsonState(state, new double[count]);
    }

    /** @param v the voltages when the state has no list of them */
    void applyJsonState(Map<String, Object> state, double[] v) {
        restart();
        int count = v.length;
        Object json = state.get(JSON_KEY);
        if (json instanceof List && ((List<?>) json).size() == count) {
            for (int i = 0; i != count; i++) {
                Object x = ((List<?>) json).get(i);
                v[i] = x instanceof Number ? ((Number) x).doubleValue() : 0;
            }
        }
        values = v;
    }
}
