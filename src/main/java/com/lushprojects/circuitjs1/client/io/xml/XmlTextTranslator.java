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

package com.lushprojects.circuitjs1.client.io.xml;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.ExprParser;
import com.lushprojects.circuitjs1.client.ExprReference;
import com.lushprojects.circuitjs1.client.element.CompositeLayout;

/**
 * Turns a circuit saved as XML by Falstad 4.0+ into the lines of the text format
 * ([SP_IOF_02_07]). It only reads the document: nothing is created and no model is defined.
 */
public final class XmlTextTranslator {

    /** Something of the XML that is not in the translated circuit as the XML has it. */
    public static final class Problem {
        /** True: a whole element is missing; false: an option or a reference is ignored. */
        public final boolean leftOut;
        public final String message;
        /** Where in the XML, as {@code <tag> (x1 y1 x2 y2)}. */
        public final String place;

        Problem(boolean leftOut, String message, String place) {
            this.leftOut = leftOut;
            this.message = message;
            this.place = place;
        }
    }

    /** A slider; its parameter is found when the elements exist. */
    public static final class Slider {
        /** Number of the element in the translated circuit, or -1 when the element is left out. */
        public final int element;
        public final String parameter;
        public final int parameterIndex;
        public final String min;
        public final String max;
        public final String text;
        /** Number of the slider this one shares, among all sliders of the XML, or -1. */
        public final int shared;
        public final boolean logarithmic;
        public final String step;

        Slider(int element, String parameter, int parameterIndex, String min, String max, String text, int shared,
               boolean logarithmic, String step) {
            this.element = element;
            this.parameter = parameter;
            this.parameterIndex = parameterIndex;
            this.min = min;
            this.max = max;
            this.text = text;
            this.shared = shared;
            this.logarithmic = logarithmic;
            this.step = step;
        }
    }

    /** The translated circuit. */
    public static final class Result {
        final List<String> lines = new ArrayList<>();
        final List<String> places = new ArrayList<>();
        final List<Slider> sliders = new ArrayList<>();
        final Map<String, List<Integer>> linkedPots = new LinkedHashMap<>();
        final List<Problem> problems = new ArrayList<>();

        /** @return the circuit in the text format, without its sliders */
        public String getText() {
            StringBuilder sb = new StringBuilder();
            for (String line : lines) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        }

        /** @return where the XML has what the line of that number (from 1) says */
        public String getPlace(int line) {
            return line >= 1 && line <= places.size() ? places.get(line - 1) : "XML";
        }

        public List<Slider> getSliders() {
            return sliders;
        }

        /** @return the numbers of the potentiometers that turn together, a list for each group */
        public Collection<List<Integer>> getLinkedPots() {
            return linkedPots.values();
        }

        public List<Problem> getProblems() {
            return problems;
        }
    }

    /** The subcircuits this program has: a file need not define the built-in ones. */
    public interface KnownSubcircuits {
        /** @return the text of the inner elements ({@code CustomCompositeModel.elmDump}), or null */
        String elements(String name);
    }

    /** Thrown inside the translation of an element that cannot be loaded; the message names the reason. */
    private static final class Unsupported extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Unsupported(String message) {
            super(message);
        }
    }

    /** The fields of an element after its coordinates. */
    private static final class Fields {
        int flags;
        final StringBuilder text = new StringBuilder();

        void add(String token) {
            text.append(' ').append(token);
        }

        /** @return flags and fields, as the text of an inner element of a subcircuit */
        @Override
        public String toString() {
            return flags + text.toString();
        }
    }

    /** A number without its sign, as a pattern. */
    private static final String DIGITS = "([0-9]+\\.?[0-9]*|\\.[0-9]+)([eE][+-]?[0-9]+)?";
    private static final int CHIP_WIDE_DISPLAY = 1 << 1;
    private static final int CHIP_FLIP_X = 1 << 10;
    private static final int CHIP_FLIP_XY = 1 << 12;
    private static final int CHIP_CUSTOM_VOLTAGE = 1 << 13;

    private static final int RELAY_PULLDOWN = 16;

    // scope flags: those of the XML that mean something else in the text format, and those of the
    // text format that say which fields its line has
    private static final int SCOPE_MAN_SCALE = 16;
    private static final int SCOPE_SHOW_I = 1;
    private static final int SCOPE_SHOW_V = 2;
    private static final int SCOPE_2D = 64;
    private static final int SCOPE_XY = 128;
    private static final int SCOPE_FOREIGN = 32 | 2048 | 1 << 18 | 1 << 19 | 1 << 21 | 1 << 22 | 1 << 23 | 1 << 24;
    // the peak-to-peak value and the phase angle: bits 22 and 23 of the XML, 24 and 25 here
    private static final int SCOPE_READINGS = 1 << 22 | 1 << 23;
    private static final int SCOPE_PLOTS = 4096;
    private static final int SCOPE_PLOT_FLAGS = 1 << 18;
    private static final int SCOPE_PLOT_MAN_SCALE = 1 << 19;
    private static final int SCOPE_DIVISIONS = 1 << 21;
    private static final int SCOPE_TRIGGER = 1 << 22;

    private static final int UNIT_V = 0;
    private static final int UNIT_A = 1;
    private static final int UNIT_OTHER = 2;
    private static final int UNIT_NONE = -1;

    private final Result result = new Result();
    /** The model definitions of the document, inner ones too, by name. */
    private final Map<String, XmlNode> mosfetModels = new HashMap<>();
    private final Map<String, XmlNode> relayModels = new HashMap<>();
    private final Map<String, XmlNode> logicModels = new HashMap<>();
    private final Map<String, XmlNode> subcircuits = new HashMap<>();
    /** A subcircuit's text holds that of every subcircuit it uses: it grows with each level. */
    private static final int MAX_SUBCIRCUIT_LENGTH = 2000000;
    private static final int MAX_CHIP_BITS = 64;
    private static final int MAX_COILS = 100;
    /** Inner element texts of the subcircuits already written, by name; null: cannot be loaded. */
    private final Map<String, String> writtenSubcircuits = new HashMap<>();
    private final Set<String> openSubcircuits = new HashSet<>();
    /** Element numbers of the XML → numbers of the text; -1: left out. */
    private final List<Integer> numbers = new ArrayList<>();
    private final List<String> tags = new ArrayList<>();
    private int elementCount;
    /** Options ignored while one element is translated; reported when the element is kept. */
    private final List<String> ignored = new ArrayList<>();

    private final KnownSubcircuits known;

    private XmlTextTranslator(KnownSubcircuits known) {
        this.known = known;
    }

    /**
     * @param root  the {@code <cir>} element
     * @param known the subcircuits of the session
     * @param paste true for a paste: scopes, sliders and hints are left out, as a pasted text has none
     */
    public static Result translate(XmlNode root, KnownSubcircuits known, boolean paste) {
        XmlTextTranslator t = new XmlTextTranslator(known);
        t.options(root);
        t.collectModels(root);
        t.models(root);
        // before the elements: a scope element names elements that follow it
        t.numberElements(root);
        t.elements(root, !paste);
        if (!paste) {
            t.references(root);
        }
        return t.result;
    }

    /** The models and subcircuits alone, for an import that takes nothing else. */
    public static Result translateModels(XmlNode root, KnownSubcircuits known) {
        XmlTextTranslator t = new XmlTextTranslator(known);
        t.options(root);
        t.collectModels(root);
        t.models(root);
        return t.result;
    }

    // ------------------------------------------------------------------ document

    private void options(XmlNode root) {
        StringBuilder sb = new StringBuilder("$");
        for (String field : "f=0 ts=0.000005 ic=10.20027730826997 cb=50 vr=5 pb=50 mts=5e-11".split(" ")) {
            int eq = field.indexOf('=');
            String name = field.substring(0, eq);
            String value = field.substring(eq + 1);
            try {
                value = name.equals("f") || name.endsWith("b") ? intValue(root, name, value) : number(root, name, value);
            } catch (Unsupported e) {
                problem(false, e.getMessage() + ", the usual value is taken", "options");
            }
            sb.append(' ').append(value);
        }
        line(sb.toString(), "options");
    }

    private void line(String line, String place) {
        result.lines.add(line);
        result.places.add(place);
    }

    private void problem(boolean leftOut, String message, String place) {
        result.problems.add(new Problem(leftOut, message, place));
    }

    private static boolean isReserved(String tag) {
        switch (tag) {
            case "o": case "adj": case "h": case "dm": case "tm": case "mm": case "rlm": case "clm": case "ccm":
            case "test": case "switchevent": case "scopedata": case "ext": case "pl":
                return true;
            default:
                return false;
        }
    }

    private static boolean isElement(XmlNode node) {
        return !isReserved(node.tag()) && node.attribute("x") != null;
    }

    private static String place(XmlNode node) {
        String x = node.attribute("x");
        String name = node.attribute("nm");
        return "<" + node.tag() + ">" + (isElement(node) ? " (" + x + ")" : name != null ? " '" + clip(name) + "'" : "");
    }

    private static String clip(String s) {
        return s.length() > 40 ? s.substring(0, 40) + "…" : s;
    }

    // ------------------------------------------------------------------ models

    private void collectModels(XmlNode parent) {
        for (XmlNode node : parent.children()) {
            Map<String, XmlNode> map;
            switch (node.tag()) {
                case "mm": map = mosfetModels; break;
                case "rlm": map = relayModels; break;
                case "clm": map = logicModels; break;
                case "ccm": map = subcircuits; break;
                default: continue;
            }
            map.put(string(node, "nm", ""), node);
            if (map == subcircuits) {
                collectModels(node);
            }
        }
    }

    private void models(XmlNode parent) {
        for (XmlNode node : parent.children()) {
            String tag = node.tag();
            try {
                if (tag.equals("dm")) {
                    line("34 " + escape(string(node, "nm", "")) + " " + intValue(node, "f", "0") + " " + number(node, "is", "1e-14")
                            + " " + number(node, "rs", "0") + " " + number(node, "n", "1") + " " + number(node, "bv", "0")
                            + " " + number(node, "fi", "0"), place(node));
                } else if (tag.equals("tm")) {
                    StringBuilder sb = new StringBuilder("32 " + escape(string(node, "nm", "")) + " " + intValue(node, "f", "0"));
                    String[] fields = "is=1e-13 ikf=0 ise=0 ne=1.5 ikr=0 isc=0 nc=2 nf=1 nr=1 vaf=0 var=0 br=1".split(" ");
                    for (String field : fields) {
                        int eq = field.indexOf('=');
                        sb.append(' ').append(number(node, field.substring(0, eq), field.substring(eq + 1)));
                    }
                    if (!isNeutral(node.attribute("cje"), "0") || !isNeutral(node.attribute("cjc"), "0")
                            || !isNeutral(node.attribute("tf"), "0") || !isNeutral(node.attribute("tr"), "0")) {
                        for (String field : "cje=0 vje=0.75 mje=0.33 cjc=0 vjc=0.75 mjc=0.33 tf=0 tr=0".split(" ")) {
                            int eq = field.indexOf('=');
                            sb.append(' ').append(number(node, field.substring(0, eq), field.substring(eq + 1)));
                        }
                    }
                    line(sb.toString(), place(node));
                } else if (tag.equals("clm")) {
                    line("! " + escape(string(node, "nm", "")) + " " + intValue(node, "f", "0") + " " + escape(string(node, "in", ""))
                            + " " + escape(string(node, "o", "")) + " " + escape(string(node, "if", "")) + " " + escape(node.text()),
                            place(node));
                } else if (tag.equals("ccm")) {
                    subcircuit(string(node, "nm", ""));
                }
            } catch (Unsupported e) {
                // a subcircuit has said its reason itself
                if (!tag.equals("ccm")) {
                    problem(true, "model: " + e.getMessage(), place(node));
                }
            }
        }
    }

    /**
     * Writes the model line of a subcircuit, after the lines of what it uses.
     *
     * @return its inner elements, as the line of an element that uses it repeats them
     */
    private String subcircuit(String name) {
        if (!writtenSubcircuits.containsKey(name)) {
            XmlNode node = subcircuits.get(name);
            String elements = node == null ? known.elements(name) : null;
            if (elements != null) {
                return elements;
            }
            if (node == null || !openSubcircuits.add(name)) {
                throw new Unsupported("subcircuit '" + clip(name) + "' "
                        + (node == null ? "is not in the file" : "contains itself"));
            }
            List<String> outerIgnored = new ArrayList<>(ignored);
            ignored.clear();
            String inner = null;
            try {
                models(node);
                inner = subcircuitLine(name, node);
                reportIgnored(place(node));
            } catch (Unsupported e) {
                problem(true, "subcircuit '" + clip(name) + "': " + e.getMessage(), place(node));
            } finally {
                openSubcircuits.remove(name);
                ignored.clear();
                ignored.addAll(outerIgnored);
            }
            writtenSubcircuits.put(name, inner);
        }
        String inner = writtenSubcircuits.get(name);
        if (inner == null) {
            throw new Unsupported("subcircuit '" + clip(name) + "' could not be loaded");
        }
        return inner;
    }

    private String subcircuitLine(String name, XmlNode node) {
        StringBuilder pins = new StringBuilder();
        StringBuilder nodes = new StringBuilder();
        StringBuilder elements = new StringBuilder();
        // the labels that expressions name, with their nodes
        Map<String, String> namedNodes = new LinkedHashMap<>();
        CompositeLayout sheet = new CompositeLayout();
        List<XmlNode> labels = new ArrayList<>();
        boolean placed = true; // every part has its place on the sheet
        int pinCount = 0;
        for (XmlNode child : node.children()) {
            String tag = child.tag();
            if (tag.equals("ext")) {
                if (!isNeutral(child.attribute("bw"), "1")) {
                    throw new Unsupported("bus pins are not available");
                }
                pinCount++;
                pins.append(' ').append(escape(string(child, "nm", ""))).append(' ').append(intValue(child, "nd", "0"))
                        .append(' ').append(intValue(child, "ps", "0")).append(' ').append(intValue(child, "sd", "0"));
                continue;
            }
            if (isReserved(tag)) {
                continue;
            }
            String nn = string(child, "nn", "").trim();
            if (isDrawing(tag) || (tag.equals("w") || tag.equals("rw")) && joinsNothing(nn)) {
                if (tag.equals("ln")) {
                    labels.add(child);
                } else {
                    addToSheet(sheet, child);
                }
                continue;
            }
            String[] posts = nn.split(" +");
            for (String post : posts) {
                if (!isWhole(post)) {
                    throw new Unsupported("the nodes of " + place(child) + " are missing");
                }
            }
            if (tag.equals("nor") && posts.length > 1) {
                // its first pin is the other input
                String plus = posts[0];
                posts[0] = posts[1];
                posts[1] = plus;
            }
            String simple = tag.equals("rw") ? "w" : tag;
            XmlElementTable.Row row = XmlElementTable.row(simple);
            if (row == null) {
                throw new Unsupported(XmlElementTable.unknownName(tag) + " is not available");
            }
            Fields fields = simple.equals("w") ? new Fields() : fields(row, child);
            addInner(nodes, elements, row.className, String.join(" ", posts), fields.toString());
            placed = placed && addPlace(sheet, child);
            findNamedNodes(node, child, namedNodes);
            if (elements.length() > MAX_SUBCIRCUIT_LENGTH) {
                throw new Unsupported("it is too large");
            }
        }
        for (Map.Entry<String, String> label : namedNodes.entrySet()) {
            addInner(nodes, elements, "LabeledNodeElm", label.getValue(), "4 " + escape(label.getKey()));
            XmlNode source = null;
            for (XmlNode child : labels) {
                if (source == null && label.getKey().equals(string(child, "te", "label"))) {
                    source = child;
                }
            }
            labels.remove(source);
            placed = placed && source != null && addPlace(sheet, source);
        }
        for (XmlNode child : labels) {
            addToSheet(sheet, child);
        }
        if (pinCount == 0 || nodes.length() == 0) {
            throw new Unsupported("it has no pins or no elements");
        }
        line(". " + escape(name) + " " + intValue(node, "f", "0") + " " + intValue(node, "sx", "2") + " " + intValue(node, "sy", "2")
                + " " + pinCount + pins + " " + escape(nodes.toString()) + " " + escape(elements.toString())
                + (placed ? " " + escape(sheet.toString()) : ""), place(node));
        return elements.toString();
    }

    /** [SP_ELB_02_08] The place of a part. @return false when the file does not tell it */
    private static boolean addPlace(CompositeLayout sheet, XmlNode part) {
        if (part.attribute("x") == null) {
            return false;
        }
        try {
            sheet.addPart("part " + String.join(" ", endPoints(part, position(part))));
            return true;
        } catch (Unsupported e) {
            return false;
        }
    }

    /** [SP_ELB_02_08] What only the sheet of a subcircuit shows; one that cannot be read is not missed in the calculation. */
    private void addToSheet(CompositeLayout sheet, XmlNode drawing) {
        if (drawing.attribute("x") == null) {
            return;
        }
        List<String> before = new ArrayList<>(ignored);
        try {
            for (String line : elementLines(drawing)) {
                sheet.addOther(line);
            }
        } catch (Unsupported e) {
            // the subcircuit works without it
        }
        ignored.clear();
        ignored.addAll(before);
    }

    private static void addInner(StringBuilder nodes, StringBuilder elements, String className, String posts, String text) {
        if (nodes.length() > 0) {
            nodes.append('\r');
            elements.append(' ');
        }
        nodes.append(className).append(' ').append(posts);
        elements.append(escape(text));
    }

    /**
     * An expression in a subcircuit has two node numbers for each name it reads ({@code rn}). The
     * names of meters are found by their labels; a name of a node becomes a label.
     */
    private static void findNamedNodes(XmlNode subcircuit, XmlNode source, Map<String, String> namedNodes) {
        String numbers = string(source, "rn", "").trim();
        if (numbers.isEmpty()) {
            return;
        }
        ExprParser parser = new ExprParser(string(source, "ex", ""));
        parser.parseExpression();
        String[] rn = numbers.split(" +");
        int i = 0;
        for (ExprReference ref : parser.getReferences()) {
            if (i + 1 >= rn.length || !isWhole(rn[i])) {
                return;
            }
            if (!ref.current && !isMeterBetween(subcircuit, ref.name, rn[i], rn[i + 1])) {
                namedNodes.put(ref.name, rn[i]);
            }
            i += 2;
        }
    }

    private static boolean isMeterBetween(XmlNode subcircuit, String label, String node1, String node2) {
        for (XmlNode child : subcircuit.children()) {
            if (child.tag().equals("p") && label.equals(string(child, "lb", ""))
                    && (node1 + " " + node2).equals(string(child, "nn", "").trim())) {
                return true;
            }
        }
        return false;
    }

    /** Elements a subcircuit does not need: the pins name their nodes, node 0 is the ground. */
    private static boolean isDrawing(String tag) {
        return tag.equals("ln") || tag.equals("g") || tag.equals("x") || tag.equals("b") || tag.equals("Line")
                || tag.equals("Link") || tag.equals("Scope");
    }

    private static boolean joinsNothing(String nn) {
        String[] posts = nn.split(" +");
        for (String post : posts) {
            if (!post.equals(posts[0])) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ elements

    /** Translates every element once to learn which are kept, and numbers them as the text will. */
    private void numberElements(XmlNode root) {
        for (XmlNode node : root.children()) {
            if (!isElement(node)) {
                continue;
            }
            tags.add(node.tag());
            int count;
            try {
                position(node);
                count = node.tag().equals("Scope") ? 1 : elementLines(node).size();
            } catch (Unsupported e) {
                count = 0;
            }
            numbers.add(count == 0 ? -1 : elementCount);
            elementCount += count;
        }
        ignored.clear();
        // a scope element without a trace to show is left out: the numbers after it move
        int index = 0;
        for (XmlNode node : root.children()) {
            if (isElement(node)) {
                if (node.tag().equals("Scope") && numbers.get(index) >= 0 && !hasTrace(scopeOf(node))) {
                    dropNumber(index);
                }
                index++;
            }
        }
    }

    private boolean hasTrace(XmlNode scope) {
        try {
            return scopeLine(scope) != null;
        } catch (Unsupported e) {
            return false;
        }
    }

    private void dropNumber(int index) {
        numbers.set(index, -1);
        for (int i = index + 1; i < numbers.size(); i++) {
            if (numbers.get(i) > 0) {
                numbers.set(i, numbers.get(i) - 1);
            }
        }
        elementCount--;
    }

    private void elements(XmlNode root, boolean linkPots) {
        int index = -1;
        for (XmlNode node : root.children()) {
            if (!isElement(node)) {
                if (!isReserved(node.tag())) {
                    problem(true, XmlElementTable.unknownName(node.tag()) + " has no position", place(node));
                }
                continue;
            }
            index++;
            ignored.clear();
            try {
                for (String line : elementLines(node)) {
                    line(line, place(node));
                }
                if (linkPots && ignored.removeIf(option -> option.contains(XmlElementTable.LINKED_POTS))) {
                    result.linkedPots.computeIfAbsent(node.attribute("li").trim(), k -> new ArrayList<>())
                            .add(numbers.get(index));
                }
                reportIgnored(place(node));
            } catch (Unsupported e) {
                problem(true, e.getMessage(), place(node));
            }
        }
        ignored.clear();
    }

    private void reportIgnored(String place) {
        for (String option : ignored) {
            problem(false, option, place);
        }
        ignored.clear();
    }

    /** @return the four coordinates of an element */
    private static String[] position(XmlNode node) {
        String[] c = node.attribute("x").trim().split(" +");
        boolean whole = c.length == 4;
        for (int i = 0; whole && i < 4; i++) {
            whole = isWhole(c[i]);
        }
        if (!whole) {
            throw new Unsupported(XmlElementTable.unknownName(node.tag()) + " has no position");
        }
        return c;
    }

    /** @return the lines of one element: one, or a wire for each segment of a routed wire */
    private List<String> elementLines(XmlNode node) {
        List<String> lines = new ArrayList<>();
        String tag = node.tag();
        String[] c = position(node);
        if (tag.equals("rw")) {
            routedWire(node, c, lines);
            return lines;
        }
        XmlElementTable.Row row = XmlElementTable.row(tag);
        if (row == null) {
            throw new Unsupported(XmlElementTable.unknownName(tag) + " is not available");
        }
        Fields fields = fields(row, node);
        endPoints(node, c);
        lines.add(row.dumpType + " " + c[0] + " " + c[1] + " " + c[2] + " " + c[3] + " " + fields);
        return lines;
    }

    private static String[] endPoints(XmlNode node, String[] c) {
        if (node.tag().equals("T") && c[1].equals(c[3])) {
            // the height was in the attribute alone
            c[3] = String.valueOf(Integer.parseInt(c[1]) + Math.abs(Integer.parseInt(intValue(node, "wi", "32"))));
        }
        return c;
    }

    private void routedWire(XmlNode node, String[] c, List<String> lines) {
        int flags = Integer.parseInt(intValue(node, "f", "0")) & 3;
        List<String> points = new ArrayList<>();
        for (String point : node.text().split(";")) {
            String[] xy = point.trim().split(",");
            if (xy.length == 2 && isWhole(xy[0].trim()) && isWhole(xy[1].trim())) {
                points.add(xy[0].trim() + " " + xy[1].trim());
            }
        }
        if (points.size() < 2) {
            points.clear();
            points.add(c[0] + " " + c[1]);
            points.add(c[2] + " " + c[3]);
        }
        for (int i = 1; i < points.size(); i++) {
            if (!points.get(i).equals(points.get(i - 1))) {
                // the current or voltage is shown once, not at every segment
                lines.add("w " + points.get(i - 1) + " " + points.get(i) + " " + (lines.isEmpty() ? flags : 0));
            }
        }
    }

    // ------------------------------------------------------------------ fields

    private Fields fields(XmlElementTable.Row row, XmlNode node) {
        Fields out = new Fields();
        int flags = Integer.parseInt(intValue(node, "f", "0"));
        checkOptions(row, node, flags);
        out.flags = flags & ~row.clearFlags | row.setFlags;
        Set<String> used = new HashSet<>();
        for (String field : row.fields) {
            field(field, node, out, used);
        }
        if (used.contains("ex")) {
            checkExpression(row.className.replace("Elm", ""), string(node, "ex", ""));
        }
        special(row, node, out, used);
        for (String name : node.attributeNames()) {
            if (!used.contains(name) && !row.warnAttributes.containsKey(name) && !row.skipAttributes.containsKey(name)
                    && !XmlElementTable.isSilent(name) && !isPinVoltage(name) && !name.equals("bo") && !name.equals("pl")
                    && !name.equals("wi") && !name.equals("hv")) {
                ignored.add("<" + row.tag + ">: the attribute \"" + clip(name) + "\" is ignored");
            }
        }
        return out;
    }

    private void checkOptions(XmlElementTable.Row row, XmlNode node, int flags) {
        String name = row.className.replace("Elm", "");
        if (!isNeutral(node.attribute("bo"), "0")) {
            throw new Unsupported(name + ("2".equals(node.attribute("bo")) ? " with a bus is not available"
                    : " with a reversed bit order is not available"));
        }
        if (node.attribute("pl") != null && !node.attribute("pl").isEmpty()) {
            throw new Unsupported(name + " with its own pin layout is not available");
        }
        for (Map.Entry<Integer, String> e : row.skipFlags.entrySet()) {
            if ((flags & e.getKey()) != 0) {
                throw new Unsupported(name + " with " + e.getValue() + " is not available");
            }
        }
        for (Map.Entry<String, String[]> e : row.skipAttributes.entrySet()) {
            if (!isNeutral(node.attribute(e.getKey()), e.getValue()[0])) {
                throw new Unsupported(name + " with " + e.getValue()[1] + " is not available");
            }
        }
        for (Map.Entry<Integer, String> e : row.warnFlags.entrySet()) {
            if ((flags & e.getKey()) != 0) {
                ignored.add(name + ": the " + e.getValue() + " is ignored");
            }
        }
        for (Map.Entry<String, String[]> e : row.warnAttributes.entrySet()) {
            if (!isNeutral(node.attribute(e.getKey()), e.getValue()[0])) {
                ignored.add(name + ": the " + e.getValue()[1] + " is ignored");
            }
        }
    }

    /** Newer versions have more functions, such as {@code a>>b}; an unread one would count as zero. */
    private void checkExpression(String name, String expression) {
        ExprParser parser = new ExprParser(expression);
        parser.parseExpression();
        if (parser.gotError() != null) {
            ignored.add(name + ": the expression \"" + clip(expression) + "\" cannot be read here");
        }
    }

    private void field(String field, XmlNode node, Fields out, Set<String> used) {
        char kind = field.charAt(0);
        if (kind == '#') {
            out.add(field.substring(1));
            return;
        }
        int eq = field.indexOf('=');
        String def = eq < 0 ? "" : field.substring(eq + 1);
        if (kind == '@') {
            chipField(eq < 0 ? field : field.substring(0, eq), def, node, out, used);
            return;
        }
        String name = field.substring(kind == '$' || kind == '%' || kind == '*' ? 1 : 0, eq);
        used.add(name);
        if (kind == '$') {
            out.add(escape(string(node, name, def)));
        } else if (kind == '%') {
            String text = oneLine(string(node, name, def)).replace("+", "%2B").trim();
            out.add(text.isEmpty() ? def : text);
        } else if (kind == '*') {
            for (String part : string(node, name, def).trim().split("\\s+")) {
                if (!isNumber(part)) {
                    throw new Unsupported("<" + node.tag() + ">: \"" + name + "\" is not a list of numbers");
                }
                out.add(plain(part));
            }
        } else {
            out.add(word(node, name, def));
        }
    }

    private void chipField(String kind, String def, XmlNode node, Fields out, Set<String> used) {
        if (kind.equals("@bits") || kind.equals("@bits2")) {
            used.add("bi");
            if (kind.equals("@bits") || (out.flags & 2) != 0) {
                out.add(String.valueOf(chipBits(intValue(node, "bi", def))));
            }
        } else if (kind.equals("@hv")) {
            used.add("hv");
            out.flags &= ~CHIP_CUSTOM_VOLTAGE;
            if (!isNeutral(node.attribute("hv"), "5")) {
                out.flags |= CHIP_CUSTOM_VOLTAGE;
                out.add(number(node, "hv", "5"));
            }
        } else {
            int comma = def.indexOf(',');
            int first = pinNumber(def.substring(0, comma), node);
            int count = pinNumber(def.substring(comma + 1), node);
            for (int i = 0; i < count; i++) {
                out.add(number(node, "v" + (first + i), "0"));
            }
        }
    }

    private static int pinNumber(String s, XmlNode node) {
        return chipBits(s.equals("b") ? intValue(node, "bi", "4") : s);
    }

    private static int chipBits(String s) {
        int n = Integer.parseInt(s);
        if (n < 0 || n > MAX_CHIP_BITS) {
            throw new Unsupported("a chip of " + n + " bits is not available");
        }
        return n;
    }

    private static boolean isPinVoltage(String name) {
        return name.length() > 1 && name.charAt(0) == 'v' && isWhole(name.substring(1));
    }

    /** The elements whose fields a list cannot say. */
    private void special(XmlElementTable.Row row, XmlNode node, Fields out, Set<String> used) {
        switch (row.tag) {
            case "s": case "S": case "L": case "dpdt": case "CrossSwitch": case "MBBSwitch":
                switchFields(row.tag, node, out, used);
                break;
            // a line has these fields only when one of them says something
            case "v": case "R":
                used.add("riseTime");
                used.add("ir");
                if (!isNeutral(node.attribute("riseTime"), "0") || !isNeutral(node.attribute("ir"), "0")) {
                    out.add(number(node, "riseTime", "0"));
                    out.add(number(node, "ir", "0"));
                }
                break;
            // the voltage of a coil, which the file does not have, comes before them
            case "l":
                used.add("isat");
                used.add("sr");
                if (!isNeutral(node.attribute("isat"), "0") || !isNeutral(node.attribute("sr"), "0")) {
                    out.add("0");
                    out.add(number(node, "isat", "0"));
                    out.add(number(node, "sr", "0"));
                }
                break;
            case "T":
                used.add("isat");
                if (!isNeutral(node.attribute("isat"), "0")) {
                    out.add("0.1 0.1 0 0");
                    out.add(number(node, "isat", "0"));
                }
                break;
            case "And": case "Nand": case "Or": case "Nor": case "Xor": case "Xnor":
                used.add("pd");
                if (!isNeutral(node.attribute("pd"), "0")) {
                    out.add(number(node, "pd", "0"));
                }
                break;
            case "SevenSegDecoder": {
                used.add("sgt");
                int kind = Integer.parseInt(intValue(node, "sgt", "0"));
                if (kind < 0 || kind > 2) {
                    throw new Unsupported("SevenSegDecoder with sgt=" + kind + " is not available");
                }
                out.flags |= kind == 0 ? 0 : kind == 1 ? 1 << 5 : 1 << 6;
                break;
            }
            case "Battery":
                used.add("soc");
                out.add(number(node, "soc", number(node, "isoc", "1")));
                out.add("0");
                if (intValue(node, "bt", "1").equals("-1") && !node.text().trim().isEmpty()) {
                    for (String pair : node.text().trim().replaceAll("\\s*=\\s*", "=").split("\\s+")) {
                        if (!pair.matches("[+-]?" + DIGITS + "=[+]?" + DIGITS)) {
                            throw new Unsupported("Battery: \"" + clip(pair) + "\" is no point of the voltage table");
                        }
                        out.add(pair);
                    }
                }
                break;
            case "i":
                used.add("mv");
                if (!isNeutral(node.attribute("mv"), "0")) {
                    out.add(number(node, "mv", "0"));
                }
                break;
            case "TestPoint": {
                String label = string(node, "lb", "TP");
                used.add("me");
                out.add(intValue(node, "me", "0"));
                out.flags = label.equals("TP") ? out.flags & ~1 : out.flags | 1;
                if (!label.equals("TP")) {
                    out.add(escape(label));
                }
                break;
            }
            case "t":
                used.add("pn");
                used.add("be");
                used.add("mo");
                used.add("vBC");
                used.add("vBE");
                used.add("vbc");
                used.add("vbe");
                out.add(intValue(node, "pn", "1"));
                // the lower-case names of the first releases are swapped
                out.add(number(node, "vBC", number(node, "vbe", "0")));
                out.add(number(node, "vBE", number(node, "vbc", "0")));
                out.add(number(node, "be", "100"));
                out.add(escape(string(node, "mo", "default")));
                break;
            case "f": case "j":
                mosfet(row.tag.equals("j"), node, out, used);
                break;
            case "rl":
                relay(node, out, used);
                break;
            case "dar": {
                String pnp = intValue(node, "pnp", "1");
                used.add("pnp");
                String inner = escape("0 " + pnp + " 0 0 100");
                out.flags |= 1;
                out.add(inner);
                out.add(inner);
                out.add(pnp);
                break;
            }
            case "nor":
                // the plain one has + at the top, that of this program -
                out.flags ^= 1;
                break;
            case "Gyrator": {
                // the vertical one is flagged, and so is the one with its second line at the other side
                boolean other = (out.flags & 8) != 0 != ((out.flags & 16) != 0);
                out.flags &= ~(8 | 16);
                out.add(other ? "-32" : "32");
                out.add("1000");
                break;
            }
            case "OTA": {
                used.add("pv");
                used.add("nv");
                out.flags |= 1;
                out.add(escape("0 0 40 " + number(node, "nv", "-9") + " 0 0 0.5"));
                out.add(escape("0 0 40 " + number(node, "pv", "9") + " 0 0 0.5"));
                for (int pnp : new int[] { 1, 1, 1, 1, 1, -1, -1, -1, -1, -1, -1, 1, 1, 1, 1, 1 }) {
                    out.add(escape("0 " + pnp + " 0 0 100"));
                }
                break;
            }
            case "Comparator":
                out.flags |= 1;
                out.add(escape("8 15 -15 1000000 0 0 100000"));
                out.add(escape("0 20 10000000000 2.5"));
                out.add(escape("0 0"));
                break;
            case "cr":
                used.add("pc");
                used.add("sc");
                used.add("in");
                used.add("r");
                out.flags |= 1;
                out.add(escape("4 " + number(node, "pc", "2.87e-11") + " 0 0 0"));
                out.add(escape("4 " + number(node, "sc", "1e-13") + " 0 0 0"));
                out.add(escape("0 " + number(node, "in", "0.0025") + " 0 0"));
                out.add(escape("0 " + number(node, "r", "6.4")));
                break;
            case "CustomTransformer": {
                used.add("in");
                used.add("cc");
                used.add("ds");
                used.add("nc");
                used.add("ci");
                int coils = Integer.parseInt(intValue(node, "nc", "2"));
                if (coils < 0 || coils > MAX_COILS) {
                    throw new Unsupported("a transformer of " + coils + " coils is not available");
                }
                out.add(number(node, "in", "4"));
                out.add(number(node, "cc", "0.999"));
                out.add(escape(string(node, "ds", "1,1:1")));
                out.add(String.valueOf(coils));
                String[] currents = string(node, "ci", "").trim().split(" +");
                for (int i = 0; i < coils; i++) {
                    out.add(i < currents.length && isNumber(currents[i]) ? plain(currents[i]) : "0");
                }
                break;
            }
            // the place of its outputs depends on the pins before them
            case "ctr177": {
                int bits = chipBits(intValue(node, "bi", "4"));
                int first = bits + (bits > 1 && (out.flags & 2) == 0 ? 4 : 3);
                for (int i = 0; i < bits; i++) {
                    out.add(number(node, "v" + (first + i), "0"));
                }
                break;
            }
            case "SRAM": case "ROM":
                contents(node, (out.flags & 4) != 0, out);
                break;
            case "dd": {
                boolean wide = (out.flags & CHIP_WIDE_DISPLAY) != 0
                        && (Integer.parseInt(intValue(node, "bc", "4")) > 10 || !isNeutral(node.attribute("dm"), "0"));
                if (wide && (out.flags & (CHIP_FLIP_X | CHIP_FLIP_XY)) != 0) {
                    // the pins are on the far side of a wider body
                    throw new Unsupported("DecimalDisplay that is wide and mirrored is not available");
                }
                break;
            }
            case "cl": {
                XmlNode model = logicModels.get(string(node, "mo", "default"));
                if (model == null) {
                    throw new Unsupported("logic model '" + clip(string(node, "mo", "default")) + "' is not in the file");
                }
                for (int i = string(model, "o", "").split(",").length; i > 0; i--) {
                    out.add("0");
                }
                break;
            }
            case "cc":
                used.add("mo");
                out.flags |= 1;
                String name = string(node, "mo", "default");
                String inner = subcircuit(name);
                out.add(escape(name));
                out.add(inner);
                break;
            case "Scope": {
                String scope = scopeLine(scopeOf(node));
                if (scope == null) {
                    throw new Unsupported("scope of an element that is left out");
                }
                out.add(scope.substring(2).replace(' ', '_'));
                break;
            }
            default:
                break;
        }
    }

    private void switchFields(String tag, XmlNode node, Fields out, Set<String> used) {
        used.add("p");
        out.add(intValue(node, "p", "0"));
        out.add("true".equals(node.attribute("mm")) ? "true" : "false");
        String label = node.attribute("lab");
        used.add("lab");
        out.flags = label == null ? out.flags & ~4 : out.flags | 4;
        if (label != null) {
            out.add(escape(string(node, "lab", "")));
        }
        used.add("key");
        String key = node.attribute("key") == null ? "" : string(node, "key", "");
        out.flags = key.isEmpty() ? out.flags & ~16 : out.flags | 16;
        used.add("r");
        if (!isNeutral(node.attribute("r"), "0")) {
            ignored.add("Switch: the resistance is ignored");
        }
        switch (tag) {
            case "L":
                field("hi=5", node, out, used);
                field("lo=0", node, out, used);
                break;
            case "S":
                field("li=0", node, out, used);
                field("th=2", node, out, used);
                break;
            case "MBBSwitch":
                field("li=0", node, out, used);
                break;
            case "dpdt":
                field("po=2", node, out, used);
                break;
            default:
                break;
        }
        // [SP_ESW_02_04] the last token of the line
        if (!key.isEmpty()) {
            out.add(escape(key));
        }
    }

    /** A MOSFET or JFET: this program keeps the values of upstream's model in the element. */
    private void mosfet(boolean jfet, XmlNode node, Fields out, Set<String> used) {
        used.add("mo");
        used.add("vt");
        used.add("be");
        String name = node.attribute("mo") == null ? null : string(node, "mo", "");
        String vt = jfet ? "-4" : "1.5";
        String beta = jfet ? "0.00125" : "0.02";
        String[] dynamic = {};
        if (name == null) {
            // written before 4.1: values and drawing options are in the element, as here
            out.add(number(node, "vt", vt));
            out.add(number(node, "be", beta));
        } else {
            boolean bulk = !jfet;
            boolean digital = false;
            boolean diode = !jfet;
            boolean terminal = false;
            XmlNode model = mosfetModels.get(name);
            if (model != null) {
                vt = number(model, "vt", vt);
                beta = number(model, "be", beta);
                bulk = !"0".equals(model.attribute("sb"));
                digital = isSet(model, "dsy");
                diode = isSet(model, "bd");
                terminal = isSet(model, "bt");
                if (!isNeutral(model.attribute("la"), "0") || !isNeutral(model.attribute("cgs"), "0")
                        || !isNeutral(model.attribute("cgd"), "0")) {
                    dynamic = new String[] { number(model, "la", "0"), number(model, "cgs", "0"), number(model, "cgd", "0") };
                }
            } else if (name.equals("default-nodiode")) {
                diode = false;
            } else if (name.equals("default-body")) {
                terminal = true;
            } else if (name.equals("default-digital")) {
                bulk = diode = false;
                digital = true;
            } else if (name.equals("~lm317-jfet")) {
                vt = "-7";
                beta = "0.0001";
            } else if (!name.equals("default") && !name.equals("default-jfet")) {
                throw new Unsupported("transistor model '" + clip(name) + "' is not in the file");
            }
            out.flags &= 1 | 2 | 8;
            if (!jfet) {
                // as upstream: without the bulk there is no body diode, without the diode no terminal
                out.flags |= bulk ? 0 : digital ? 4 : 16;
                out.flags |= bulk && diode ? 32 : 0;
                out.flags |= bulk && diode && terminal ? 64 : 0;
            }
            out.add(vt);
            out.add(beta);
        }
        if (jfet && (out.flags & 8) != 0) {
            // another bit here: old files had this one without an effect
            out.flags = out.flags & ~8 | 128;
        }
        if (dynamic.length > 0) {
            // these values stand behind beta
            out.flags |= 256;
            for (String value : dynamic) {
                out.add(value);
            }
        }
        if (node.attribute("vG") != null || node.attribute("vS") != null || node.attribute("vD") != null) {
            // the saved state: a latch keeps its side
            out.add(number(node, "vG", "0"));
            out.add(number(node, "vS", "0"));
            out.add(number(node, "vD", "0"));
        }
    }

    private void relay(XmlNode node, Fields out, Set<String> used) {
        for (String name : "mo i ip po in ron roff on coR of sw".split(" ")) {
            used.add(name);
        }
        XmlNode values = node;
        String off = "roff";
        String poles = "1";
        if (node.attribute("mo") != null) {
            String name = string(node, "mo", "");
            values = relayModels.get(name);
            off = "rof";
            int coil = 4;
            int box = 2;
            int pulldown = RELAY_PULLDOWN;
            if (values != null) {
                String style = intValue(values, "cs", "0");
                coil = style.equals("0") ? 4 : style.equals("2") ? 1 : 0;
                box = isSet(values, "sb") ? 2 : 0;
                pulldown = isSet(values, "pd") ? RELAY_PULLDOWN : 0;
            } else if (name.equals("default-2-poles")) {
                poles = "2";
            } else if (name.equals("default-3-poles")) {
                poles = "3";
            } else if (!name.equals("default")) {
                throw new Unsupported("relay model '" + clip(name) + "' is not in the file");
            }
            out.flags = out.flags & 8 | coil | box | pulldown;
        }
        out.add(intValue(values, "po", poles));
        out.add(number(values, "in", "0.2"));
        out.add(number(node, "i", "0"));
        out.add(number(values, "ron", "0.05"));
        out.add(number(values, off, "1000000"));
        out.add(number(values, "on", "0.02"));
        out.add(number(values, "coR", "20"));
        out.add(number(values, "of", "0.015"));
        out.add(number(values, "sw", "0.005"));
        out.add(intValue(node, "ip", "0"));
    }

    /** Memory contents, {@code address: value value …} in each line. */
    private void contents(XmlNode node, boolean hex, Fields out) {
        for (String line : node.text().split("\n")) {
            int colon = line.indexOf(':');
            if (colon < 0) {
                continue;
            }
            try {
                StringBuilder values = new StringBuilder();
                values.append(' ').append(memoryNumber(line.substring(0, colon).trim(), hex));
                for (String value : line.substring(colon + 1).trim().split("\\s+")) {
                    values.append(' ').append(memoryNumber(value, hex));
                }
                out.text.append(values).append(" -1");
            } catch (NumberFormatException e) {
                ignored.add(node.tag() + ": a line of the contents is not readable");
            }
        }
        out.add("-2");
    }

    private static int memoryNumber(String s, boolean hex) {
        int n = s.startsWith("0x") || s.startsWith("0X") ? Integer.parseInt(s.substring(2), 16) : Integer.parseInt(s, hex ? 16 : 10);
        if (n < 0) {
            throw new NumberFormatException(s);
        }
        return n;
    }

    // ------------------------------------------------------------------ scopes, sliders, hint

    private void references(XmlNode root) {
        for (XmlNode node : root.children()) {
            try {
                reference(node);
            } catch (Unsupported e) {
                problem(false, e.getMessage(), place(node));
            }
        }
        ignored.clear();
    }

    private void reference(XmlNode node) {
        String tag = node.tag();
        if (tag.equals("o")) {
            ignored.clear();
            String line = scopeLine(node);
            if (line == null) {
                problem(false, "scope of an element that is left out", "scope");
                ignored.clear();
            } else {
                line(line, "scope");
            }
            reportIgnored("scope");
        } else if (tag.equals("adj")) {
            int element = mapped(node, "e", "-1");
            result.sliders.add(new Slider(element, string(node, "en", ""), Integer.parseInt(intValue(node, "ei", "0")),
                    number(node, "mn", "1"), number(node, "mx", "1000"), string(node, "st", ""),
                    Integer.parseInt(intValue(node, "ss", "-1")), isSet(node, "log"), number(node, "stp", "0")));
            if (element < 0) {
                problem(false, "slider of an element that is left out", "slider '" + clip(string(node, "st", "")) + "'");
            }
        } else if (tag.equals("h")) {
            int first = mapped(node, "i1", "0");
            int second = mapped(node, "i2", "0");
            if (first < 0 || second < 0) {
                problem(false, "hint about an element that is left out", "hint");
            } else {
                line("h " + intValue(node, "t", "-1") + " " + first + " " + second, "hint");
            }
        }
    }

    /** @return the number in the text of the element an attribute names, or -1 */
    private int mapped(XmlNode node, String attribute, String def) {
        int n = Integer.parseInt(intValue(node, attribute, def));
        return n < 0 || n >= numbers.size() ? -1 : numbers.get(n);
    }

    private static XmlNode scopeOf(XmlNode element) {
        for (XmlNode child : element.children()) {
            if (child.tag().equals("o")) {
                return child;
            }
        }
        return null;
    }

    /** @return the {@code o} line, or null when no trace of the scope is left */
    private String scopeLine(XmlNode node) {
        if (node == null) {
            return null;
        }
        int flags = scopeFlags(node.attribute("f"));
        boolean manual = (flags & SCOPE_MAN_SCALE) != 0;
        String[] scale = { "5", "0.1" };
        String[] axes = { "5", "5" };
        StringBuilder traces = new StringBuilder();
        int count = 0;
        int firstElement = -1;
        String firstValue = "0";
        String self = intValue(node, "en", "-1");
        List<XmlNode> plots = plots(node, (flags & SCOPE_2D) != 0);
        for (int i = 0; i < plots.size(); i++) {
            XmlNode plot = plots.get(i);
            int number = Integer.parseInt(intValue(plot, "e", self));
            int element = number < 0 || number >= numbers.size() ? -1 : numbers.get(number);
            String value = intValue(plot, "v", "0");
            int unit = element < 0 ? UNIT_NONE : unit(tags.get(number), Integer.parseInt(value));
            if (unit == UNIT_NONE) {
                ignored.add(element < 0 ? "scope: a trace of an element that is left out" : "scope: a trace of a value that is not available");
                if (i < 2 && (flags & SCOPE_2D) != 0) {
                    // without one of its axes the plot would show an unrelated pair: the other traces go over time,
                    // where a voltage or a current is drawn only when its flag is set
                    flags = flags & ~(SCOPE_2D | SCOPE_XY) | SCOPE_SHOW_V | SCOPE_SHOW_I;
                }
                continue;
            }
            String sc = number(plot, "sc", "5");
            if (unit != UNIT_OTHER) {
                scale[unit] = sc;
            }
            if (count < 2) {
                axes[count] = sc;
            }
            if (count == 0) {
                firstElement = element;
                firstValue = value;
            }
            traces.append(' ').append(plotFlags(plot.attribute("f")));
            if (count > 0) {
                traces.append(' ').append(element).append(' ').append(value);
            }
            if (unit == UNIT_OTHER) {
                traces.append(' ').append(sc);
            }
            if (manual) {
                traces.append(' ').append(number(plot, "ms", sc)).append(' ').append(intValue(plot, "mp", "0"));
            }
            count++;
        }
        if (count == 0) {
            return null;
        }
        if ((flags & SCOPE_2D) != 0) {
            // the two fields are the scales of the axes there, whatever their units
            scale = axes;
        }
        flags = flags & ~SCOPE_FOREIGN | (flags & SCOPE_READINGS) << 2 | SCOPE_PLOTS | SCOPE_PLOT_FLAGS;
        String divisions = "";
        if (manual) {
            flags |= SCOPE_PLOT_MAN_SCALE | SCOPE_DIVISIONS;
            divisions = " " + intValue(node, "md", "8");
        }
        String trigger = "";
        String mode = intValue(node, "triggerMode", "0");
        if (!mode.equals("0")) {
            flags |= SCOPE_TRIGGER;
            // upstream: 1 normal, 2 auto; here: 0 auto, 1 normal
            trigger = " 1 " + (mode.equals("2") ? 0 : 1) + " " + intValue(node, "triggerEdge", "0") + " "
                    + number(node, "triggerLevel", "0") + " 0 0.5 " + intValue(node, "triggerSource", "0");
        }
        String text = node.attribute("x");
        // a scope inside an element is one field, its parts joined by "_"
        return "o " + firstElement + " " + intValue(node, "sp", "64") + " " + firstValue + " x" + Integer.toHexString(flags) + " "
                + scale[UNIT_V] + " " + scale[UNIT_A] + " " + intValue(node, "p", "0") + " " + count + divisions + traces + trigger
                + (text == null || text.trim().isEmpty() ? "" : " " + escape(string(node, "x", "")));
    }

    /** The traces of a scope. A 2-D plot draws its second trace over its first one here, so the ones of its axes go first. */
    private List<XmlNode> plots(XmlNode scope, boolean plot2d) {
        List<XmlNode> plots = new ArrayList<>();
        for (XmlNode child : scope.children()) {
            if (child.tag().equals("p")) {
                plots.add(child);
            }
        }
        if (!plot2d) {
            return plots;
        }
        for (String channel : new String[] { "xy2br", "xy2r", "xy2g", "xy2b" }) {
            if (Integer.parseInt(intValue(scope, channel, "-1")) >= 0) {
                ignored.add("scope: the brightness and colour of the 2-D plot are ignored");
            }
        }
        int x = Integer.parseInt(intValue(scope, "xy2x", "0"));
        int y = Integer.parseInt(intValue(scope, "xy2y", "1"));
        if (x < 0 || y < 0 || x >= plots.size() || y >= plots.size()) {
            return plots;
        }
        XmlNode first = plots.get(x);
        XmlNode second = plots.get(y);
        plots.remove(first);
        plots.remove(second);
        plots.add(0, first);
        plots.add(1, second);
        return plots;
    }

    private static int scopeFlags(String f) {
        try {
            if (f == null) {
                return 0;
            }
            return f.startsWith("0x") ? Integer.parseInt(f.substring(2), 16)
                    : f.startsWith("x") ? Integer.parseInt(f.substring(1), 16) : Integer.parseInt(f);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String plotFlags(String f) {
        try {
            return f == null ? "0" : Integer.toHexString(Integer.parseInt(f, 16));
        } catch (NumberFormatException e) {
            return "0";
        }
    }

    /** The unit of a scope value, as the elements of this program give it. */
    private static int unit(String tag, int value) {
        if (tag.equals("t")) {
            return value == 7 ? UNIT_OTHER : value >= 1 && value <= 3 ? UNIT_A : value >= 0 && value <= 6 ? UNIT_V : UNIT_NONE;
        }
        switch (value) {
            case 0:
                return UNIT_V;
            case 3:
                return UNIT_A;
            case 7:
                return UNIT_OTHER;
            case 2:
                return tag.equals("Lamp") || tag.equals("m") || tag.equals("OhmMeter") ? UNIT_OTHER : UNIT_NONE;
            default:
                return UNIT_NONE;
        }
    }

    // ------------------------------------------------------------------ values

    private static String escape(String s) {
        return CustomLogicModel.escape(s.replace('\t', ' ').replace('\f', ' '));
    }

    /** A text that the line has as it is: nothing in it may start another line. */
    private static String oneLine(String s) {
        return s.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').replace('\f', ' ');
    }

    /** A number as one field: the text format separates fields by "+" too, and 1e+21 has one. */
    private static String plain(String number) {
        return number.trim().replace("+", "");
    }

    /** A text attribute: the writer escapes it once more than XML needs. */
    static String string(XmlNode node, String name, String def) {
        String s = node.attribute(name);
        if (s == null) {
            return def;
        }
        return s.replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }

    private static boolean isSet(XmlNode node, String name) {
        String s = node.attribute(name);
        return s != null && !s.equals("0") && !s.equals("false");
    }

    /** @return true when an attribute is absent or says the same as its neutral value */
    private static boolean isNeutral(String value, String neutral) {
        if (value == null || value.equals(neutral)) {
            return true;
        }
        return isNumber(value) && isNumber(neutral) && Double.parseDouble(value) == Double.parseDouble(neutral);
    }

    private static boolean isNumber(String s) {
        try {
            Double.parseDouble(s);
            return !s.trim().isEmpty();
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isWhole(String s) {
        if (s.startsWith("+")) {
            return false;
        }
        try {
            Integer.parseInt(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String number(XmlNode node, String name, String def) {
        String s = node == null ? null : node.attribute(name);
        if (s == null) {
            return def;
        }
        s = s.trim();
        if (!isNumber(s)) {
            throw new Unsupported("<" + node.tag() + ">: \"" + name + "\" is not a number");
        }
        return plain(s);
    }

    private static String intValue(XmlNode node, String name, String def) {
        String s = node == null ? null : node.attribute(name);
        if (s == null) {
            return def;
        }
        s = s.trim();
        if (!isWhole(s)) {
            throw new Unsupported("<" + node.tag() + ">: \"" + name + "\" is not a whole number");
        }
        return s;
    }

    /** A number or a truth value. */
    private static String word(XmlNode node, String name, String def) {
        String s = node.attribute(name);
        if (s != null && (s.trim().equals("true") || s.trim().equals("false"))) {
            return s.trim();
        }
        return number(node, name, def);
    }
}
