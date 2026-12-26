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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * [SP_IOF_02_09] One sheet of a SPICE netlist: the circuit, or the inside of a subcircuit. It finds the nets
 * and gives them and the elements their names; the elements write their lines by
 * {@link CircuitElm#writeSpice}.
 */
final class SpiceSheet {

    private static final String GROUND = "0";
    private static final String[] SUFFIXES = { "f", "p", "n", "u", "m", "", "k", "meg", "g", "t" };
    /** What the simulator puts between a part of the circuit without a ground and the ground. */
    private static final double FLOATING_RESISTANCE = 1e8;

    /** In a sensor of the current that stands in parallel with others. */
    private static final double SENSOR_RESISTANCE = 1e-6;

    final SpiceNetlist file;
    final List<String> lines = new ArrayList<>();
    private final List<CircuitElm> elms;
    // the nodes each post stands on, before wires join them into nets
    private final Map<CircuitElm, String[]> places = new HashMap<>();
    private final Map<String, String> parents = new HashMap<>();
    private final Map<String, String> nets = new HashMap<>();
    private final Set<String> usedNets = new HashSet<>();
    private final Map<CircuitElm, String> bases = new HashMap<>();
    private final Set<String> usedNames = new HashSet<>();
    private final Map<CircuitElm, String> sourceNames = new HashMap<>();
    // the nets that sources of 0 V join
    private final Map<String, String> shorted = new HashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();
    private int netCount;
    private CircuitElm elm;

    /** @param places the node of each post of each element; equal nodes are joined, {@code 0} is ground */
    SpiceSheet(SpiceNetlist file, List<CircuitElm> elms, List<String[]> places) {
        this.file = file;
        this.elms = elms;
        usedNets.add(GROUND);
        for (int i = 0; i != elms.size(); i++) {
            CircuitElm ce = elms.get(i);
            this.places.put(ce, places.get(i));
            // names come first: a source may read the current of an element that stands behind it
            bases.put(ce, baseName(ce));
        }
    }

    private String baseName(CircuitElm ce) {
        if (ce.hasElementId()) {
            return clean(ce.getElementId());
        }
        String prefix = ce.getIdPrefix();
        int n = counts.getOrDefault(prefix, 0) + 1;
        counts.put(prefix, n);
        return prefix + n;
    }

    /** SPICE names have letters, digits and underscores here; {@code 0} and {@code gnd} are the ground alone. */
    static String clean(String name) {
        String s = name == null ? "" : name.replaceAll("[^A-Za-z0-9_]+", "_");
        return s.isEmpty() || s.equals(GROUND) || s.equalsIgnoreCase("gnd") ? "_" + s : s;
    }

    // ---- nets

    private String find(String node) {
        return root(parents, node);
    }

    void join(String a, String b) {
        String ra = find(a);
        String rb = find(b);
        if (ra.equals(rb)) {
            return;
        }
        if (ra.equals(GROUND)) {
            parents.put(rb, ra);
        } else {
            parents.put(ra, rb);
        }
    }

    /** Joins what wires, closed switches, labels and ground symbols join. */
    void joinNets() {
        for (CircuitElm ce : elms) {
            String[] at = places.get(ce);
            if (ce instanceof GroundElm) {
                join(at[0], GROUND);
            } else if (ce instanceof LabeledNodeElm) {
                join(at[0], "label " + ((LabeledNodeElm) ce).text);
            } else if (ce.isRemovableWire() && at.length == 2) {
                join(at[0], at[1]);
            } else if (!(ce instanceof AmmeterElm)) {
                if (ce instanceof CompositeElm) {
                    joinInside((CompositeElm) ce, at);
                }
                for (int i = 0; i < at.length; i++) {
                    for (int j = i + 1; j < at.length; j++) {
                        if (ce.isContact(i, j)) {
                            join(at[i], at[j]);
                        }
                    }
                }
            }
        }
        for (CircuitElm ce : elms) {
            if (ce instanceof LabeledNodeElm) {
                nameNet(places.get(ce)[0], ((LabeledNodeElm) ce).text);
            }
        }
    }

    /** Joins the pins that the parts of a subcircuit join with each other or with the ground. */
    private void joinInside(CompositeElm ce, String[] at) {
        SpiceSheet inner = ce.spiceSheet(file);
        if (inner == null) {
            return;
        }
        Map<String, String> outside = new HashMap<>();
        outside.put(GROUND, GROUND);
        for (int i = 0; i != at.length; i++) {
            String there = outside.putIfAbsent(inner.find(ce.getSpicePlace(i)), at[i]);
            if (there != null) {
                join(at[i], there);
            }
        }
    }

    /** Names the net of a node, unless it is the ground or has a name. */
    void nameNet(String node, String wanted) {
        String root = find(node);
        if (root.equals(GROUND) || nets.containsKey(root)) {
            return;
        }
        nets.put(root, unused(usedNets, clean(wanted)));
    }

    /** SPICE does not tell capitals from small letters. */
    private static String unused(Set<String> used, String wanted) {
        String name = wanted;
        for (int i = 2; !used.add(name.toLowerCase()); i++) {
            name = wanted + "_" + i;
        }
        return name;
    }

    String netAt(String node) {
        String root = find(node);
        if (root.equals(GROUND)) {
            return GROUND;
        }
        String name = nets.get(root);
        if (name == null) {
            do {
                name = "n" + ++netCount;
            } while (!usedNets.add(name));
            nets.put(root, name);
        }
        return name;
    }

    /** @return the net of a post of any element of the sheet */
    String netOf(CircuitElm ce, int post) {
        return netAt(places.get(ce)[post]);
    }

    /** @return the net of a post of the element that is being written */
    String net(int post) {
        return netOf(elm, post);
    }

    /** @return a net of its own inside the element that is being written */
    String innerNet() {
        return unused(usedNets, bases.get(elm) + "_int");
    }

    List<CircuitElm> getElements() {
        return elms;
    }

    // ---- lines

    /**
     * Writes the elements.
     *
     * @return the names of those that have no equivalent; they stand as comments with their nets
     */
    List<String> write() {
        List<String> leftOut = new ArrayList<>();
        List<CircuitElm> written = new ArrayList<>();
        for (CircuitElm ce : elms) {
            if (ce.isRemovableWire()) {
                continue;
            }
            elm = ce;
            int before = lines.size();
            if (ce.writeSpice(this)) {
                if (lines.size() != before) {
                    written.add(ce);
                }
                continue;
            }
            while (lines.size() > before) {
                lines.remove(lines.size() - 1);
            }
            StringBuilder line = new StringBuilder("* left out: ").append(describe());
            for (int i = 0; i != ce.getPostCount(); i++) {
                line.append(' ').append(net(i));
            }
            lines.add(line.toString());
            leftOut.add(describe());
        }
        tieFloating(written);
        return leftOut;
    }

    private String describe() {
        return bases.get(elm) + " (" + elm.getJsonTypeName() + ")";
    }

    /** Tells the reader that the netlist holds a simpler element than the circuit. */
    void noteSimplified(String what) {
        file.addNote(describe() + ": " + what);
    }

    /** SPICE needs a path to ground from every net, as the simulator does. */
    private void tieFloating(List<CircuitElm> written) {
        Map<String, String> tied = new HashMap<>();
        for (CircuitElm ce : written) {
            int posts = ce.getPostCount();
            for (int i = 0; i != posts; i++) {
                if (ce.hasGroundConnection(i)) {
                    tie(tied, netOf(ce, i), GROUND);
                }
                for (int j = i + 1; j < posts; j++) {
                    if (ce.getConnection(i, j)) {
                        tie(tied, netOf(ce, i), netOf(ce, j));
                    }
                }
            }
        }
        for (String port : ports) {
            tie(tied, port, GROUND);
        }
        for (CircuitElm ce : written) {
            for (int i = 0; i != ce.getPostCount(); i++) {
                String net = netOf(ce, i);
                if (!root(tied, net).equals(root(tied, GROUND))) {
                    lines.add(unused(usedNames, "Rfloat") + " " + net + " 0 " + value(FLOATING_RESISTANCE));
                    tie(tied, net, GROUND);
                }
            }
        }
    }

    private static String root(Map<String, String> tied, String net) {
        String root = net;
        for (String next = tied.get(root); next != null; next = tied.get(root)) {
            root = next;
        }
        while (!net.equals(root)) {
            net = tied.put(net, root); // the way is short the next time
        }
        return root;
    }

    private static void tie(Map<String, String> tied, String a, String b) {
        String ra = root(tied, a);
        String rb = root(tied, b);
        if (!ra.equals(rb)) {
            tied.put(ra, rb);
        }
    }

    private final List<String> ports = new ArrayList<>();

    /** The nets a subcircuit has in common with the outside: their paths to ground may lie there. */
    void setPorts(List<String> nets) {
        ports.addAll(nets);
    }

    /** @return the name of the next line of the element: SPICE knows a device by the first letter of its name */
    String name(String type) {
        return unused(usedNames, withType(type, bases.get(elm)));
    }

    private static String withType(String type, String base) {
        return base.toUpperCase().startsWith(type) ? base : type + "_" + base;
    }

    /** @return the name of the voltage source line of an element, whose current an expression reads */
    private String sourceName(CircuitElm ce) {
        String name = sourceNames.get(ce);
        if (name == null) {
            name = unused(usedNames, withType("V", bases.get(ce)));
            sourceNames.put(ce, name);
        }
        return name;
    }

    /** Writes a source of the element that is being written, whose current {@link #sourceCurrent} reads. */
    void source(String plus, String minus, String wave) {
        if (wave.startsWith("V=")) {
            // the current of an expression source is measured by a source of 0 V behind it
            String inner = innerNet();
            line(name("B"), plus, inner, wave);
            plus = inner;
            wave = "DC 0";
        }
        line(sourceName(elm), plus, minus, wave);
    }

    /**
     * @return the current of a voltage source from its plus through it, or of an ammeter, as an expression;
     *         null when the netlist has no line for the source
     */
    String sourceCurrent(CircuitElm ce) {
        if (ce instanceof VoltageElm && !((VoltageElm) ce).hasSpiceWave()) {
            return null;
        }
        if (ce instanceof AmmeterElm && netOf(ce, 0).equals(netOf(ce, 1))) {
            return "0";
        }
        return "I(" + sourceName(ce) + ")";
    }

    /** @return the current of the last voltage source with these nets at its minus and plus, or null without one */
    String currentOfSourceAt(String minus, String plus) {
        for (int i = elms.size() - 1; i >= 0; i--) {
            CircuitElm ce = elms.get(i);
            if (ce instanceof VoltageElm && ce.getPostCount() == 2 && netOf(ce, 0).equals(minus) && netOf(ce, 1).equals(plus)) {
                return sourceCurrent(ce);
            }
        }
        return null;
    }

    /** Writes an ammeter: a source of 0 V. */
    void ammeter(String plus, String minus) {
        if (!plus.equals(minus)) {
            sensor(sourceName(elm), plus, minus);
        }
    }

    /** @return the current from one net to another through a source of 0 V, which is written here */
    String sensedCurrent(String plus, String minus) {
        if (plus.equals(minus)) {
            return "0";
        }
        String name = name("V");
        sensor(name, plus, minus);
        return "I(" + name + ")";
    }

    private void sensor(String name, String plus, String minus) {
        if (root(shorted, plus).equals(root(shorted, minus))) {
            // the share of the current in a loop of ideal sources has no solution
            minus = behindResistor(minus, SENSOR_RESISTANCE);
            noteSimplified("in parallel with other current sensors, which take its current");
        } else {
            tie(shorted, plus, minus);
        }
        line(name, plus, minus, "DC", "0");
    }

    void line(String... words) {
        lines.add(String.join(" ", words));
    }

    void resistor(String a, String b, double resistance) {
        if (a.equals(b)) {
            return;
        }
        line(name("R"), a, b, value(resistance));
    }

    /** A resistor to {@code b}, or nothing: then {@code b} itself is where the rest of the element goes. */
    String behindResistor(String b, double resistance) {
        if (resistance <= 0) {
            return b;
        }
        String inner = innerNet();
        resistor(b, inner, resistance);
        return inner;
    }

    /** Couples each two of the coils. */
    void couple(String[] coils, double coupling) {
        for (int i = 0; i != coils.length; i++) {
            for (int j = i + 1; j < coils.length; j++) {
                line(name("K"), coils[i], coils[j], value(coupling));
            }
        }
    }

    /** A junction diode with the values of a model. */
    void diode(String anode, String cathode, DiodeElmModel model) {
        line(name("D"), anode, cathode, file.model("D", model.name, "D", model.values));
    }

    /** The name and the values of a {@code .model} line of a diode. */
    static final class DiodeElmModel {
        final String name;
        final String values;

        DiodeElmModel(String name, String values) {
            this.name = name;
            this.values = values;
        }
    }

    // ---- numbers and logic

    /** A number with a scale letter of SPICE, where {@code m} is milli and {@code meg} is mega. */
    static String value(double v) {
        if (v == 0 || Double.isNaN(v)) {
            return "0";
        }
        if (Double.isInfinite(v)) {
            return v > 0 ? "1e30" : "-1e30";
        }
        int e = (int) Math.floor(Math.log10(Math.abs(v)) / 3 + 1e-12);
        if (e < -5 || e > 4) {
            return "" + v;
        }
        double m = Math.round(v / Math.pow(1000, e) * 1e8) / 1e8;
        String s = "" + m;
        if (s.endsWith(".0")) {
            s = s.substring(0, s.length() - 2);
        }
        return s + SUFFIXES[e + 5];
    }

    /** The voltage of a net in an expression. */
    static String voltage(String net) {
        return net.equals(GROUND) ? "0" : "V(" + net + ")";
    }

    /** The level from 0 to 1 of a logic input: it goes over within about a twentieth of the logic voltage. */
    static String level(String voltage, String threshold, double logicVoltage) {
        return "0.5*(1+tanh(" + steepness(logicVoltage) + "*(" + voltage + "-(" + threshold + "))))";
    }

    private static String steepness(double logicVoltage) {
        return value(40 / Math.max(Math.abs(logicVoltage), 1e-3));
    }

    /**
     * The lines of a logic output that follows an expression a little later, as an output of the simulator follows
     * its inputs a step later: a loop of gates has nothing to settle with otherwise. A delay is a matched line.
     */
    List<String> logicOutput(String out, String expression, double delay) {
        List<String> body = new ArrayList<>();
        if (delay > 0) {
            body.add("Braw raw 0 V=2*(" + expression + ")");
            body.add("Rin raw in 1k");
            body.add("Tdelay in 0 lag 0 Z0=1k TD=" + value(delay));
            body.add("Rend lag 0 1k");
        } else {
            body.add("Braw raw 0 V=" + expression);
            body.add("Rlag raw lag 1k");
            body.add("Clag lag 0 " + value(file.timeStep / 4000) + " IC=0");
        }
        body.add("Bout " + out + " 0 V=V(lag)");
        return body;
    }

    /**
     * An input with hysteresis: its level goes to 1 above the upper threshold and back to 0 below the lower one.
     *
     * @param body gets the lines that keep the level
     * @return the expression of the level
     */
    String hysteresisInput(String pin, double lower, double upper, double logicVoltage, List<String> body) {
        String state = "st_" + pin;
        body.add("B" + state + " raw_" + pin + " 0 V=" + level("V(" + pin + ")",
                value(upper) + "-" + value(upper - lower) + "*V(" + state + ")", logicVoltage));
        body.add("R" + state + " raw_" + pin + " " + state + " 1k");
        body.add("C" + state + " " + state + " 0 " + value(file.timeStep / 4000) + " IC=0");
        return "V(" + state + ")";
    }

    /** Writes the element as an instance of a subcircuit with these pins, which take its posts in their order. */
    void instance(String subcircuit, String comment, String[] pins, List<String> body) {
        StringBuilder line = new StringBuilder(name("X"));
        for (int i = 0; i != pins.length; i++) {
            line.append(' ').append(net(i));
        }
        lines.add(line.append(' ').append(file.subcircuit(subcircuit, comment, String.join(" ", pins), body)).toString());
    }

    /** Writes the element as an instance of a subcircuit made of its parts. */
    boolean instance(String subcircuit, SpiceSheet inner, List<String> pinPlaces) {
        List<String> pins = new ArrayList<>();
        StringBuilder line = new StringBuilder(name("X"));
        for (int i = 0; i != pinPlaces.size(); i++) {
            inner.nameNet(pinPlaces.get(i), "p" + (i + 1));
            String pin = inner.netAt(pinPlaces.get(i));
            // pins that are joined inside are one net outside, too ({@link #joinInside})
            if (!pin.equals(GROUND) && !pins.contains(pin)) {
                pins.add(pin);
                line.append(' ').append(net(i));
            }
        }
        inner.setPorts(pins);
        if (!inner.write().isEmpty() || pins.isEmpty()) {
            return false;
        }
        lines.add(line.append(' ')
                .append(file.subcircuit(clean(subcircuit), null, String.join(" ", pins), inner.lines)).toString());
        return true;
    }
}
