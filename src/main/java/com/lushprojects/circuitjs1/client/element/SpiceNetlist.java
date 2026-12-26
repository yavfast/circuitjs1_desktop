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

import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.Point;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * [SP_IOF_02_09] The circuit as a netlist for ngspice, which LTspice reads too apart from conditions in
 * expressions. It starts from the state after a reset, with the switches as they are now.
 */
public final class SpiceNetlist {

    private static final int MIN_STEPS = 1000;
    private static final int MAX_STEPS = 200000;
    private static final int PERIODS = 5;

    final double timeStep;
    private final List<String> leftOut = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    // .model and .subckt by their text, to write each once
    private final Map<String, String> names = new HashMap<>();
    private final Set<String> usedNames = new HashSet<>();
    private final Map<String, Integer> lastNumbers = new HashMap<>();
    private final List<String> models = new ArrayList<>();
    private final List<String> subcircuits = new ArrayList<>();
    private final String title;
    private final String text;

    /** @param title the first line of the netlist, which SPICE takes as the title */
    public SpiceNetlist(CircuitDocument document, String title) {
        this.title = title;
        timeStep = document.simulator.maxTimeStep;
        List<CircuitElm> elms = document.simulator.elmList;
        List<String[]> places = new ArrayList<>();
        for (CircuitElm ce : elms) {
            String[] at = new String[ce.getPostCount()];
            for (int i = 0; i != at.length; i++) {
                Point p = ce.getPost(i);
                at[i] = p.x + "," + p.y;
            }
            places.add(at);
        }
        SpiceSheet sheet = new SpiceSheet(this, elms, places);
        int ground = findGround(elms);
        if (ground >= 0) {
            sheet.join(places.get(ground)[0], "0");
        }
        sheet.joinNets();
        leftOut.addAll(sheet.write());
        text = assemble(sheet.lines, getStopTime(elms));
    }

    /** Without a ground and a rail the simulator grounds the first source, else the first battery. */
    private static int findGround(List<CircuitElm> elms) {
        int source = -1;
        int battery = -1;
        for (int i = 0; i != elms.size(); i++) {
            CircuitElm ce = elms.get(i);
            if (ce instanceof GroundElm || ce instanceof RailElm) {
                return -1;
            }
            if (source < 0 && ce instanceof VoltageElm) {
                source = i;
            }
            if (battery < 0 && ce instanceof BatteryElm) {
                battery = i;
            }
        }
        return source >= 0 ? source : battery;
    }

    /** Long enough for some periods of the slowest source. */
    private double getStopTime(List<CircuitElm> elms) {
        double steps = MIN_STEPS;
        for (CircuitElm ce : elms) {
            if (ce instanceof VoltageElm) {
                double frequency = ((VoltageElm) ce).getSpiceFrequency();
                if (frequency > 0) {
                    steps = Math.max(steps, PERIODS / frequency / timeStep);
                }
            }
        }
        return Math.min(Math.ceil(steps - 1e-6), MAX_STEPS) * timeStep;
    }

    private String assemble(List<String> lines, double stopTime) {
        StringBuilder s = new StringBuilder();
        add(s, "* " + title.replaceAll("[\r\n]+", " "));
        add(s, "* SPICE netlist (dialect: ngspice) written by CircuitJS1 Desktop Mod");
        for (String name : leftOut) {
            add(s, "* Left out, no SPICE equivalent: " + name);
        }
        for (String note : notes) {
            add(s, "* Simplified: " + note);
        }
        add(s, "");
        for (String line : models) {
            add(s, line);
        }
        for (String line : subcircuits) {
            add(s, line);
        }
        add(s, "");
        for (String line : lines) {
            add(s, line);
        }
        add(s, "");
        add(s, "* uic: from the initial values of the elements, as the simulator starts; without it, from the operating point");
        String step = SpiceSheet.value(timeStep);
        add(s, ".tran " + step + " " + SpiceSheet.value(stopTime) + " 0 " + step + " uic");
        add(s, ".end");
        return s.toString();
    }

    /** A number as SPICE reads it. */
    public static String value(double v) {
        return SpiceSheet.value(v);
    }

    private static void add(StringBuilder s, String line) {
        s.append(line).append('\n');
    }

    /** @return the name for a file of the netlist */
    public String getFileName() {
        return title.replaceAll("[.][A-Za-z0-9]+$", "") + ".cir";
    }

    public String getText() {
        return text;
    }

    /** @return the elements that have no equivalent in SPICE: the netlist computes another circuit without them */
    public List<String> getLeftOut() {
        return leftOut;
    }

    /** @return the elements the netlist holds in a simpler form, each with what is simpler */
    public List<String> getNotes() {
        return notes;
    }

    void addNote(String note) {
        if (!notes.contains(note)) {
            notes.add(note);
        }
    }

    private String nameFor(String text, String wanted) {
        String base = wanted.toLowerCase();
        String name = base;
        int number = lastNumbers.getOrDefault(base, 1);
        while (!usedNames.add(name)) {
            name = base + "_" + ++number;
        }
        lastNumbers.put(base, number);
        names.put(text, name);
        return name;
    }

    /** @return the name of the {@code .model} with these values, which is written when it is new */
    String model(String prefix, String name, String type, String values) {
        String key = type + "(" + values + ")";
        String there = names.get(key);
        if (there != null) {
            return there;
        }
        String given = nameFor(key, prefix.toLowerCase() + "_" + SpiceSheet.clean(name));
        models.add(".model " + given + " " + key);
        return given;
    }

    /** @return the name of the {@code .subckt} with this body, which is written when it is new */
    String subcircuit(String name, String comment, String pins, List<String> body) {
        String key = pins + "\n" + String.join("\n", body);
        String there = names.get(key);
        if (there != null) {
            return there;
        }
        String given = nameFor(key, name);
        subcircuits.add("");
        if (comment != null) {
            subcircuits.add("* " + comment);
        }
        subcircuits.add(".subckt " + given + " " + pins);
        subcircuits.addAll(body);
        subcircuits.add(".ends");
        return given;
    }
}
