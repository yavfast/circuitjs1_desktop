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

import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;

import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public class OutputElm extends CircuitElm {
    final int FLAG_VALUE = 1;
    final int FLAG_FIXED = 2;
    int scale;

    public OutputElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        scale = SCALE_AUTO;
    }

    public OutputElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        scale = SCALE_AUTO;
        try {
            scale = Integer.parseInt(st.nextToken());
        } catch (Exception e) {
        }
    }

    public String dump() {
        return dumpValues(super.dump(), scale);
    }

    int getDumpType() {
        return 'O';
    }

    public int getPostCount() {
        return 1;
    }

    public void setPoints() {
        super.setPoints();
        // lead1 handled by geom
    }

    /** The caption: the voltage (Show Voltage), "out", or X/Y while it is a plot axis. */
    private String outputText() {
        String s = showVoltage() ? getUnitTextWithScale(getNodeVoltage(0), "V", scale, isFixed()) : Locale.LS("out");
        if (this == circuitEditor().plotXElm)
            s = "X";
        if (this == circuitEditor().plotYElm)
            s = "Y";
        return s;
    }

    /**
     * [SP_AGA_03_13] the caption, centred at the end point; bold while highlighted; live when it
     * shows the voltage
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        String s = outputText();
        layoutCentered(out, s, geom().getX2(), geom().getY2(), true, new Font("SansSerif", highlighted ? Font.BOLD : 0, 14), 0)
                .live(showVoltage() && !"X".equals(s) && !"Y".equals(s));
    }

    public void draw(Graphics g) {
        g.save();
        boolean selected = needsHighlight();
        // the lead ends before the label in the font layoutTexts gives it (bold while highlighted)
        Font f = new Font("SansSerif", isLayoutHighlighted() ? Font.BOLD : 0, 14);
        g.setFont(f);
        g.setColor(selected ? selectColor() : foregroundColor());
        String s = outputText();
        double dn = getDn();

        Point p1 = geom().getPoint1();
        Point p2 = geom().getPoint2();
        Point lead1 = geom().getLead1();
        if (lead1 == p1) {
            lead1 = new Point();
            geom().setLead1(lead1);
        }

        if (dn != 0) {
            interpPoint(p1, p2, lead1, leadFraction((int) g.measureWidth(s) / 2.0 + 8, dn));
        } else {
            lead1.x = p1.x;
            lead1.y = p1.y;
        }
        setBbox(p1, lead1, 0);
        paintTexts(g).paint(0);
        setVoltageColor(g, getNodeVoltage(0));
        if (selected)
            g.setColor(selectColor());
        drawThickLine(g, p1, lead1);
        drawPosts(g);
        g.restore();
    }

    double getVoltageDiff() {
        return getNodeVoltage(0);
    }

    public void getInfo(String arr[]) {
        arr[0] = "output";
        arr[1] = "V = " + getVoltageText(getNodeVoltage(0));
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return EditInfo.createCheckbox("Show Voltage", showVoltage());
        if (!showVoltage())
            return null;
        if (n == 1) {
            EditInfo ei = new EditInfo("Scale", 0);
            ei.choice = new Choice();
            ei.choice.add("Auto");
            ei.choice.add("V");
            ei.choice.add("mV");
            ei.choice.add(Locale.muString + "V");
            ei.choice.select(scale);
            return ei;
        }
        if (scale == SCALE_AUTO)
            return null;
        if (n == 2)
            return EditInfo.createCheckbox("Fixed Precision", isFixed());
        return null;
    }

    boolean isFixed() {
        return (flags & FLAG_FIXED) != 0;
    }

    boolean showVoltage() {
        return (flags & FLAG_VALUE) != 0;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0) {
            flags = ei.changeFlag(flags, FLAG_VALUE);
            ei.newDialog = true;
        }
        if (n == 1) {
            scale = ei.choice.getSelectedIndex();
            ei.newDialog = true;
        }
        if (n == 2)
            flags = ei.changeFlag(flags, FLAG_FIXED);
    }

    @Override
    public String getJsonTypeName() {
        return "Output";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("show_voltage", showVoltage());
        props.put("scale", scale == SCALE_AUTO ? "auto" : scale == 1 ? "V" : scale == 2 ? "mV" : "uV");
        props.put("fixed_precision", isFixed());
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);

        if (properties.containsKey("show_voltage")) {
            Object val = properties.get("show_voltage");
            if (val instanceof Boolean && (Boolean) val) {
                flags |= FLAG_VALUE;
            } else {
                flags &= ~FLAG_VALUE;
            }
        }
        if (properties.containsKey("scale")) {
            Object val = properties.get("scale");
            if (val != null) {
                String scaleStr = String.valueOf(val);
                if ("auto".equals(scaleStr)) {
                    scale = SCALE_AUTO;
                } else if ("V".equals(scaleStr)) {
                    scale = 1;
                } else if ("mV".equals(scaleStr)) {
                    scale = 2;
                } else if ("uV".equals(scaleStr)) {
                    scale = 3;
                }
            }
        }
        if (properties.containsKey("fixed_precision")) {
            Object val = properties.get("fixed_precision");
            if (val instanceof Boolean && (Boolean) val) {
                flags |= FLAG_FIXED;
            } else {
                flags &= ~FLAG_FIXED;
            }
        }
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "output" };
    }

    // void drawHandles(Graphics g, Color c) {
    // g.setColor(c);
    // g.fillRect(x-3, y-3, 7, 7);
    // }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        return true;
    }
}
