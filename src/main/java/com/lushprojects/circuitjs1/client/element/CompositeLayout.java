package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.StringTokenizer;

import java.util.ArrayList;
import java.util.List;

/**
 * [SP_ELB_02_08] The sheet of a subcircuit: the circuit it was made from, less what its definition
 * says already. A text of lines, each ended by {@code \r} but the last: for every part of the node
 * list, in that order, its four coordinates ({@code x y x2 y2}); between them, as in a circuit
 * file, the lines of the elements that a definition leaves out: wires, grounds, labels, texts and
 * shapes.
 */
public final class CompositeLayout {

    private final StringBuilder text = new StringBuilder();

    /** The next part of the definition stands where its line in the circuit says. */
    public void addPart(String line) {
        String[] f = fields(line);
        add(f[1] + " " + f[2] + " " + f[3] + " " + f[4]);
    }

    /** An element that is on the sheet only; one that a sheet does not show is left out. */
    public void addOther(String line) {
        if (isDrawn(line)) {
            add(line.trim());
        }
    }

    private void add(String line) {
        if (text.length() > 0) {
            text.append('\r');
        }
        text.append(line);
    }

    @Override
    public String toString() {
        return text.toString();
    }

    // ------------------------------------------------------------------ reading

    static List<String> lines(String layout) {
        List<String> out = new ArrayList<>();
        StringTokenizer st = new StringTokenizer(layout, "\r");
        while (st.hasMoreTokens()) {
            out.add(st.nextToken());
        }
        return out;
    }

    static String[] fields(String line) {
        return line.trim().split(" +");
    }

    /** @return true for the place of a part, false for an element of the sheet itself */
    static boolean isPart(String[] fields) {
        return fields.length == 4;
    }

    /** @return true when the sheet has a place for each part of that node list and can be read */
    public static boolean fits(String layout, String nodeList) {
        int parts = 0;
        for (String line : lines(layout)) {
            String[] f = fields(line);
            boolean part = isPart(f);
            if (part) {
                parts++;
            } else if (!isDrawn(line) || f.length < fieldCount(f[0]) || !isWhole(f[5])) {
                return false;
            }
            for (int i = part ? 0 : 1; i < (part ? 4 : 5); i++) {
                if (!isWhole(f[i])) {
                    return false;
                }
            }
        }
        return parts > 0 && parts == new StringTokenizer(nodeList, "\r").countTokens();
    }

    /** The fields a line must have to be read: a text has its size and words beside the ends and flags, a label its name. */
    private static int fieldCount(String type) {
        return type.equals("x") ? 8 : type.equals("207") ? 7 : 6;
    }

    private static boolean isWhole(String s) {
        return s.matches("-?\\d{1,9}");
    }

    /** @return true for the line of an element that no definition has as a part, but its sheet shows */
    private static boolean isDrawn(String line) {
        switch (fields(line)[0]) {
            case "w":
            case "g":
            case "x":
            case "b":
            case "423":
            case "207":
                return true;
            default:
                return false;
        }
    }

    // ------------------------------------------------------------------ the circuit

    /**
     * Finds the sheet in the circuit text a subcircuit was kept with before definitions had one.
     *
     * @return null when the text is not the circuit of this definition
     */
    public static String fromCircuit(String circuit, String nodeList, String elmDump) {
        CompositeLayout sheet = new CompositeLayout();
        StringTokenizer names = new StringTokenizer(nodeList, "\r");
        StringTokenizer settings = new StringTokenizer(elmDump, " ");
        String next = settings.hasMoreTokens() ? CustomLogicModel.unescape(settings.nextToken()) : null;
        String name = names.hasMoreTokens() ? names.nextToken() : null;
        for (String line : circuit.split("[\r\n]+")) {
            String[] f = fields(line);
            if (f.length < 6 || !isWhole(f[1]) || !isWhole(f[2]) || !isWhole(f[3]) || !isWhole(f[4]) || !isElement(f[0])) {
                continue;
            }
            boolean label = f[0].equals("207");
            if (isDrawn(line) && !label) {
                sheet.addOther(line);
                continue;
            }
            boolean isNext = next != null && name != null && withoutPlace(line).trim().equals(next.trim())
                    && label == name.startsWith("LabeledNodeElm ");
            if (isNext) {
                sheet.addPart(line);
                next = settings.hasMoreTokens() ? CustomLogicModel.unescape(settings.nextToken()) : null;
                name = names.hasMoreTokens() ? names.nextToken() : null;
            } else if (label) {
                sheet.addOther(line);
            } else {
                return null;
            }
        }
        String found = sheet.toString();
        return next == null && fits(found, nodeList) ? found : null;
    }

    /** Other lines of a circuit file: options, models, docked scopes, hints, sliders; an undocked scope is no part. */
    private static boolean isElement(String type) {
        switch (type) {
            case "$":
            case ".":
            case "!":
            case "34":
            case "32":
            case "o":
            case "h":
            case "38":
            case "403":
                return false;
            default:
                return true;
        }
    }

    /** The line of an element without its type and coordinates. */
    static String withoutPlace(String line) {
        return line.replaceFirst("^[A-Za-z0-9]+ -?\\d+ -?\\d+ -?\\d+ -?\\d+ ", "");
    }
}
