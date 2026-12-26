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

import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

// much of this was adapted from Bill Collis's code in TestPointElm.java

public class ProbeElm extends CircuitElm {
    static final int FLAG_SHOWVOLTAGE = 1;
    static final int FLAG_CIRCLE = 2;
    int meter;
    int units;
    int scale;
    double resistance;
    /** Optional name: drawn before the reading, v(label) in the expressions of controlled sources. */
    String label = "";
    private final VoltageReadings readings = new VoltageReadings();

    public ProbeElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        meter = VoltageReadings.VOLTAGE;

        // default for new elements
        flags = FLAG_SHOWVOLTAGE | FLAG_CIRCLE;
        scale = SCALE_AUTO;
        resistance = 1e7;
    }

    public ProbeElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        meter = VoltageReadings.VOLTAGE;
        scale = SCALE_AUTO;
        resistance = 0;
        try {
            meter = VoltageReadings.savedMode(Integer.parseInt(st.nextToken())); // get meter type from saved dump
            scale = Integer.parseInt(st.nextToken());
            resistance = Double.parseDouble(st.nextToken());
            if (st.hasMoreTokens())
                label = unescape(st.nextToken());
        } catch (Exception e) {
        }
    }

    int getDumpType() {
        return 'p';
    }

    public String dump() {
        String s = dumpValues(super.dump(), meter, scale, resistance);
        return label.isEmpty() ? s : dumpValues(s, escape(label));
    }

    Point center;

    public void setPoints() {
        super.setPoints();
        center = interpPoint(geom().getPoint1(), geom().getPoint2(), .5);
    }

    /**
     * [SP_AGA_03_13] group 0: "X"/"Y" in the middle while it is a plot axis, and the reading
     * (live) beside it with "Show Voltage"; group 1: the "+" mark beside the red lead (its place
     * depends on the drawn lead length, which grows while highlighted); group 2: "V" in the
     * circle.
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        Font f = new Font("SansSerif", Font.BOLD, 14);
        if (center != null) {
            if (this == circuitEditor().plotXElm)
                layoutCentered(out, "X", center.x, center.y, true, f, 0);
            if (this == circuitEditor().plotYElm)
                layoutCentered(out, "Y", center.x, center.y, true, f, 0);
        }
        String reading = mustShowVoltage() ? readings.text(meter, getVoltageDiff(), scale) : "";
        if (!label.isEmpty())
            reading = (label + " " + reading).trim();
        if (!reading.isEmpty())
            layoutValue(out, reading, drawAsCircle() ? circleSize + 3 : 4, 0, mustShowVoltage());
        double len = (highlighted || mustShowVoltage()) ? 16 : (getDn() - 32);
        if (drawAsCircle())
            len = circleSize * 2;
        Font units = unitsFont();
        Point plusPoint = new Point();
        double dn = getDn();
        int dsign = getDsign();
        interpPoint(geom().getPoint1(), geom().getPoint2(), plusPoint, (dn / 2 - len / 2 - 4) / dn, -10 * dsign);
        if (geom().getY2() > geom().getY1())
            plusPoint.y += 4;
        if (geom().getY1() > geom().getY2())
            plusPoint.y += 3;
        int w = (int) out.measureWidth("+", units);
        out.add(new TextPlacement("+", units, plusPoint.x - w / 2, plusPoint.y).group(1));
        if (drawAsCircle() && center != null)
            layoutCentered(out, "V", center.x, center.y, true, units, 2);
    }

    public void draw(Graphics g) {
        g.save();
        int hs = (drawAsCircle()) ? circleSize : 8;
        setBbox(geom().getPoint1(), geom().getPoint2(), hs);
        boolean selected = needsHighlight();
        double len = (selected || circuitEditor().dragElm == this || mustShowVoltage()) ? 16 : (getDn() - 32);
        if (drawAsCircle())
            len = circleSize * 2;
        calcLeads((int) len);
        setVoltageColor(g, getNodeVoltage(0));
        if (selected)
            g.setColor(selectColor());
        drawThickLine(g, geom().getPoint1(), geom().getLead1());
        setVoltageColor(g, getNodeVoltage(1));
        if (selected)
            g.setColor(selectColor());
        drawThickLine(g, geom().getLead2(), geom().getPoint2());
        PaintingTextLayout t = paintTexts(g);
        t.paint(0);
        g.setColor(foregroundColor());
        t.paint(1);
        if (drawAsCircle()) {
            g.setColor(elementColor());
            drawThickCircle(g, center.x, center.y, circleSize);
            t.paint(2);
        }
        drawPosts(g);
        g.restore();
    }

    final int circleSize = 12;

    boolean mustShowVoltage() {
        return (flags & FLAG_SHOWVOLTAGE) != 0;
    }

    boolean drawAsCircle() {
        return (flags & FLAG_CIRCLE) != 0;
    }

    @Override
    public void reset() {
        super.reset();
        readings.reset();
    }

    public void stepFinished() {
        if (!isDcAnalysis())
            readings.step(getVoltageDiff(), simulator().t);
    }

    void calculateCurrent() {
        current = (resistance == 0) ? 0 : (getNodeVoltage(0) - getNodeVoltage(1)) / resistance;
    }

    public void stamp() {
        if (resistance != 0)
            simulator().stampResistor(getNode(0), getNode(1), resistance);
    }

    public void getInfo(String arr[]) {
        arr[0] = "voltmeter";
        arr[1] = "Vd = " + getVoltageText(getVoltageDiff());
        if (meter != VoltageReadings.VOLTAGE)
            arr[2] = readings.infoLine(meter, getVoltageDiff());
    }

    public boolean getConnection(int n1, int n2) {
        return (resistance != 0);
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Show Value", mustShowVoltage());
            return ei;
        }
        if (n == 1) {
            EditInfo ei = new EditInfo("Value", 0, -1, -1);
            ei.choice = VoltageReadings.createChoice(meter);
            return ei;
        }
        if (n == 2) {
            EditInfo ei = new EditInfo("Scale", 0);
            ei.choice = new Choice();
            ei.choice.add("Auto");
            ei.choice.add("V");
            ei.choice.add("mV");
            ei.choice.add(Locale.muString + "V");
            ei.choice.select(scale);
            return ei;
        }
        if (n == 3) {
            EditInfo ei = EditInfo.createCheckbox("Use Circle Symbol", drawAsCircle());
            return ei;
        }
        if (n == 4)
            return new EditInfo("Series Resistance (0 = infinite)", resistance);
        if (n == 5) {
            EditInfo ei = new EditInfo("Label", 0, -1, -1);
            ei.text = label;
            return ei;
        }

        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0) {
            if (ei.checkbox.getState())
                flags = FLAG_SHOWVOLTAGE;
            else
                flags &= ~FLAG_SHOWVOLTAGE;
        }
        if (n == 1) {
            meter = ei.choice.getSelectedIndex();
        }
        if (n == 2)
            scale = ei.choice.getSelectedIndex();
        if (n == 3)
            flags = ei.changeFlag(flags, FLAG_CIRCLE);
        if (n == 4)
            resistance = ei.value;
        if (n == 5)
            label = ei.textf.getText().trim();
    }

    @Override
    public String getJsonTypeName() {
        return "Probe";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("mode", VoltageReadings.jsonMode(meter));
        props.put("scale", scale == SCALE_AUTO ? "auto" : scale == 1 ? "V" : scale == 2 ? "mV" : "uV");
        props.put("show_voltage", mustShowVoltage());
        props.put("circular_symbol", drawAsCircle());
        if (resistance != 0)
            props.put("series_resistance", getJsonUnitText(resistance, "Ohm"));
        if (!label.isEmpty())
            props.put("label", label);
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("series_resistance", getJsonUnitText(0, "Ohm"));
        props.put("label", "");
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        meter = VoltageReadings.jsonModeIndex(getJsonString(properties, "mode", null), meter);
        String sc = getJsonString(properties, "scale", null);
        if ("auto".equals(sc))
            scale = SCALE_AUTO;
        else if ("V".equals(sc))
            scale = SCALE_1;
        else if ("mV".equals(sc))
            scale = SCALE_M;
        else if ("uV".equals(sc))
            scale = SCALE_MU;
        boolean show = getJsonBoolean(properties, "show_voltage", mustShowVoltage());
        flags = show ? (flags | FLAG_SHOWVOLTAGE) : (flags & ~FLAG_SHOWVOLTAGE);
        boolean circle = getJsonBoolean(properties, "circular_symbol", drawAsCircle());
        flags = circle ? (flags | FLAG_CIRCLE) : (flags & ~FLAG_CIRCLE);
        // series_resistance is only exported when non-zero, so an absent key means 0 (= infinite),
        // which is also the text-format default
        resistance = getJsonDouble(properties, "series_resistance", 0);
        label = getJsonString(properties, "label", "").trim();
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "+", "-" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        if (resistance != 0) {
            sheet.resistor(sheet.net(0), sheet.net(1), resistance);
        }
        return true;
    }
}
