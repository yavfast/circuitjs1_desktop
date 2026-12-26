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

import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

/** [SP_EGR_01_04] What a box and a line have in common: colour, thickness and style of the stroke. */
public abstract class ShapeElm extends GraphicElm {

    static final int SOLID = 0;
    static final int DASHED = 1;
    static final int MAX_THICKNESS = 10;

    private static final String[] STYLE_NAMES = { "Solid", "Dashed", "Dotted", "Long Dash", "Dash-Dot", "Dash-Dot-Dot" };
    private static final String[] JSON_STYLES = { "solid", "dashed", "dotted", "long_dash", "dash_dot", "dash_dot_dot" };

    /** Dash and gap of each style for a thin line; the ends are round, so a dash of almost no length is a dot. */
    private static final double DOT = .01;
    private static final double[][] DASHES = { {}, { 16, 6 }, { DOT, 4 }, { 32, 10 }, { 16, 5, DOT, 5 },
            { 16, 5, DOT, 5, DOT, 5 } };

    /** "#rrggbb", or null for the colour every shape has. */
    private String color;
    int thickness = 1;
    private int lineStyle = getDefaultStyle();

    ShapeElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    ShapeElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        if (st.hasMoreTokens()) {
            color = readColor(st);
            thickness = readInt(st, 1, 1, MAX_THICKNESS);
            lineStyle = readInt(st, getDefaultStyle(), 0, DASHES.length - 1);
        }
    }

    /** The style of a shape whose file line names none. */
    abstract int getDefaultStyle();

    /** Whether something the shape has beside these three differs from the default. */
    abstract boolean hasOwnLook();

    /** The fields after the style, or "". */
    abstract String dumpLook();

    /** A number of the line, or the default when it is missing or no number. */
    static int readInt(StringTokenizer st, int def, int min, int max) {
        if (!st.hasMoreTokens()) {
            return def;
        }
        try {
            double v = Double.parseDouble(st.nextToken());
            return Double.isNaN(v) ? def : clamp(v, min, max);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** The nearest whole number within the limits. */
    static int clamp(double v, int min, int max) {
        return (int) Math.floor(Math.max(min, Math.min(max, v)) + 0.5);
    }

    @Override
    public String dump() {
        // a shape that looks as it always did keeps the line it always had
        if (color == null && thickness == 1 && lineStyle == getDefaultStyle() && !hasOwnLook()) {
            return super.dump();
        }
        return dumpValues(super.dump(), dumpColor(color), thickness, lineStyle) + " " + dumpLook();
    }

    @Override
    public void drag(int xx, int yy) {
        setEndpoints(getX(), getY(), xx, yy);
    }

    Color getShapeColor() {
        return color != null ? new Color(color) : neutralColor();
    }

    /** Sets the colour, the width and the dashes; {@link #endStroke} takes them back. */
    void beginStroke(Graphics g) {
        g.setColor(needsHighlight() ? selectColor() : getShapeColor());
        g.setLineWidth(thickness);
        double[] pattern = DASHES[lineStyle];
        if (pattern.length > 0) {
            // the dashes grow with every second pixel of the thickness
            int step = (thickness + 1) / 2;
            double[] dashes = new double[pattern.length];
            for (int i = 0; i < dashes.length; i++) {
                dashes[i] = pattern[i] * step;
            }
            g.setLineDash(dashes);
        }
    }

    void endStroke(Graphics g) {
        g.setLineDash(0, 0);
        g.setLineWidth(1);
    }

    /** How far from the stroke a click still means the shape. */
    static final int CLICK_DISTANCE = 10;

    // The colour comes last, so that no row changes its number when it appears.

    /** Number of the rows a shape adds after the style. */
    abstract int getLookRowCount();

    abstract EditInfo getLookRow(int n);

    abstract void setLookRow(int n, EditInfo ei);

    static EditInfo createIntRow(String name, int value, int min, int max) {
        return new EditInfo(name, value, min, max).setDimensionless().disallowSliders();
    }

    static EditInfo createChoiceRow(String name, String[] entries, int selected) {
        EditInfo ei = new EditInfo(name, 0, -1, -1);
        ei.choice = new Choice();
        for (String entry : entries) {
            ei.choice.add(Locale.LS(entry));
        }
        ei.choice.select(selected);
        return ei;
    }

    @Override
    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            return createIntRow("Thickness", thickness, 1, MAX_THICKNESS);
        }
        if (n == 1) {
            return createChoiceRow("Line Style", STYLE_NAMES, lineStyle);
        }
        n -= 2;
        if (n < getLookRowCount()) {
            return getLookRow(n);
        }
        return getColorRow(n - getLookRowCount(), color, neutralColor());
    }

    @Override
    public void setEditValue(int n, EditInfo ei) {
        if (n == 0) {
            thickness = clamp(ei.value, 1, MAX_THICKNESS);
        } else if (n == 1) {
            lineStyle = ei.choice.getSelectedIndex();
        } else if (n - 2 < getLookRowCount()) {
            setLookRow(n - 2, ei);
        } else {
            color = readColorRow(n - 2 - getLookRowCount(), ei, color, neutralColor());
        }
    }

    @Override
    public void getInfo(String arr[]) {
    }

    @Override
    public int getShortcut() {
        return 0;
    }

    static int getJsonIndex(java.util.Map<String, Object> properties, String key, String[] names, int current) {
        String name = getJsonString(properties, key, null);
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(name)) {
                return i;
            }
        }
        return current;
    }

    static int getJsonNumber(java.util.Map<String, Object> properties, String key, int current, int min, int max) {
        Object v = properties.get(key);
        return v instanceof Number ? clamp(((Number) v).doubleValue(), min, max) : current;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        color = getJsonColor(properties, color);
        thickness = getJsonNumber(properties, "thickness", thickness, 1, MAX_THICKNESS);
        lineStyle = getJsonIndex(properties, "line_style", JSON_STYLES, lineStyle);
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("x", getX());
        props.put("y", getY());
        props.put("x2", getX2());
        props.put("y2", getY2());
        props.put("color", color == null ? DEFAULT_COLOR : color);
        props.put("thickness", thickness);
        props.put("line_style", JSON_STYLES[lineStyle]);
        return props;
    }

    // [SP_AGA_01_05] exported but not applied: they are the element's endpoints
    @Override
    public java.util.Set<String> getJsonReadOnlyProperties() {
        java.util.Set<String> keys = super.getJsonReadOnlyProperties();
        keys.add("x");
        keys.add("y");
        keys.add("x2");
        keys.add("y2");
        return keys;
    }
}
