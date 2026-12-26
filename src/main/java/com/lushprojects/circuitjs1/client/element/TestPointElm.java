package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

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
    
    TestPointElm by Bill Collis
    
*/

import com.google.gwt.canvas.dom.client.Context2d;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class TestPointElm extends CircuitElm {
    int meter;
    final int FLAG_LABEL = 1;
    private final VoltageReadings readings = new VoltageReadings();
    String label;

    public TestPointElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        meter = VoltageReadings.VOLTAGE;
        label = "TP";
    }

    public TestPointElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        meter = VoltageReadings.savedMode(parseInt(st.nextToken())); // get meter type from saved dump
        if ((flags & FLAG_LABEL) != 0)
            label = CustomLogicModel.unescape(st.nextToken());
        else
            label = "TP";
    }

    int getDumpType() {
        return 368;
    }

    public int getPostCount() {
        return 1;
    }

    public void setPoints() {
        super.setPoints();
        // lead1 handled by geom
    }

    @Override
    protected int getDumpFlags() {
        // the dump carries the label token only for a label other than the default "TP"
        int f = super.getDumpFlags();
        return !label.equals("TP") ? (f | FLAG_LABEL) : (f & ~FLAG_LABEL);
    }

    public String dump() {
        boolean writeLabel = (!label.equals("TP"));
        flags = getDumpFlags();
        Object[] values = new Object[2];
        values[0] = meter;
        if (writeLabel)
            values[1] = CustomLogicModel.escape(label);
        return dumpValues(super.dump(), values);
    }

    void drawText(Graphics g, String str, String str2, Point pt1, Point pt2) {
        int w1 = (int) g.measureWidth(str);
        int w2 = (int) g.measureWidth(str2);
        final int spacing = 14;
        int wmax = max(w1, w2);
        int h = g.getFontSize();
        g.save();
        g.setTextBaseline(Context2d.TextBaseline.MIDDLE);
        int x = pt2.x, y = pt2.y;
        if (pt1.y != pt2.y) {
            x -= wmax / 2;
            y += sign(pt2.y - pt1.y) * h;
            if (pt2.y < pt1.y)
                y -= spacing - 4;
        } else {
            if (pt2.x > pt1.x)
                x += 4;
            else
                x -= 4 + wmax;
        }
        g.drawString(str, x + (wmax - w1) / 2, y);
        g.drawString(str2, x + (wmax - w2) / 2, y + spacing);
        adjustBbox(x, y - h / 2, x + wmax, y + spacing + h / 2);
        g.restore();
    }

    /** [SP_AGA_03_13] Not covered yet (PL_AGA Phase 16b): this class still draws text outside layoutTexts. */
    @Override
    public boolean textLayoutCovered() {
        return false;
    }

    public void draw(Graphics g) {
        g.save();
        boolean selected = needsHighlight();
        Font f = new Font("SansSerif", selected ? Font.BOLD : 0, 14);
        g.setFont(f);
        g.setColor(selected ? selectColor() : foregroundColor());
        // depending upon flags show voltage or TP

        double dn = getDn();
        // Recalculate lead1 in draw where we have Graphics g to measure text
        interpPoint(geom().getPoint1(), geom().getPoint2(), geom().getLead1(),
                leadFraction((int) g.measureWidth("TP") / 2.0 + 8, dn));
        setBbox(geom().getPoint1(), geom().getLead1(), 0);

        // draw selected value
        double v0 = getNodeVoltage(0);
        drawText(g, label, readings.text(meter, v0, SCALE_AUTO), geom().getPoint1(), geom().getLead1());

        setVoltageColor(g, v0);
        if (selected)
            g.setColor(selectColor());
        drawThickLine(g, geom().getPoint1(), geom().getLead1());
        drawPosts(g);
        g.restore();
    }

    @Override
    public void reset() {
        super.reset();
        readings.reset();
    }

    public void stepFinished() {
        if (!isDcAnalysis())
            readings.step(getNodeVoltage(0), simulator().t);
    }

    // alert the user
    public static native void alert(String msg) /*-{
      $wnd.alert(msg);
    }-*/;

    public double getScopeValue(int x) {
        return readings.value(meter, getNodeVoltage(0));
    }

    double getVoltageDiff() {
        return getNodeVoltage(0);
    }

    public void getInfo(String arr[]) {
        arr[0] = "Test Point";
        arr[1] = "V = " + getVoltageText(getNodeVoltage(0));
        if (meter != VoltageReadings.VOLTAGE)
            arr[2] = readings.infoLine(meter, getNodeVoltage(0));
    }

    // void drawHandles(Graphics g, Color c) {
    // g.setColor(c);
    // g.fillRect(x-3, y-3, 7, 7);
    // }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("Value", 0, -1, -1);
            ei.choice = VoltageReadings.createChoice(meter);
            return ei;
        }
        if (n == 1) {
            EditInfo ei = new EditInfo("Label", 0, -1, -1);
            ei.text = label;
            return ei;
        }

        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0) {
            meter = ei.choice.getSelectedIndex();
        }
        if (n == 1)
            label = ei.textf.getText();
    }

    @Override
    public String getJsonTypeName() {
        return "TestPoint";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("mode", VoltageReadings.jsonMode(meter));
        props.put("label", label);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        meter = VoltageReadings.jsonModeIndex(getJsonString(properties, "mode", null), meter);
        // raw string in JSON; FLAG_LABEL is recomputed by dump()
        label = getJsonString(properties, "label", label);
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "probe" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        return true;
    }
}
