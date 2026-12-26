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

import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class InverterElm extends CircuitElm {
    /** [SP_ELC_02_07] The circle is at the input. */
    private static final int FLAG_DEMORGAN = 1 << 3;

    double slewRate; // V/ns
    double highVoltage;

    public InverterElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        noDiagonal = true;
        slewRate = .5;

        // copy defaults from last gate edited
        highVoltage = GateElm.lastHighVoltage;
    }

    public InverterElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        noDiagonal = true;
        slewRate = .5;
        highVoltage = 5;
        try {
            slewRate = parseDouble(st.nextToken());
            highVoltage = parseDouble(st.nextToken());
        } catch (Exception e) {
        }
        double[] saved = readSavedState(st, 1);
        if (saved != null) {
            // an input that keeps the output as it is, until the first step brings the real one
            setNodeVoltageDirect(0, saved[0] > highVoltage * .5 ? 0 : highVoltage);
            setNodeVoltageDirect(1, saved[0]);
            outputKnown = true;
        }
    }

    public String dump() {
        String line = dumpValues(super.dump(), slewRate, highVoltage);
        double out = getNodeVoltage(1);
        return !outputKnown && getNodeVoltage(0) == 0 && out == 0 || !Double.isFinite(out) ? line : dumpValues(line, out);
    }

    /** [SP_ELC_02_06] The output is that of a run or of a file, not the zero of a new element. */
    private boolean outputKnown;

    @Override
    public void reset() {
        super.reset();
        outputKnown = false;
    }

    int getDumpType() {
        return 'I';
    }

    Point center;

    /** [SP_AGA_03_13] the IEC "1" inside the triangle, with euro gates */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (displaySettings().euroGates() && center != null)
            layoutCentered(out, "1", center.x, center.y - 6, true, unitsFont(), 0);
    }

    public void draw(Graphics g) {
        drawPosts(g);
        draw2Leads(g);
        g.setColor(needsHighlight() ? selectColor() : elementColor());
        drawThickPolygon(g, gatePoly);
        paintTexts(g).paint(0);
        drawThickCircle(g, pcircle.x, pcircle.y, 3);
        curcount = updateDotCount(current, curcount);
        drawDots(g, geom().getLead2(), geom().getPoint2(), curcount);
    }

    Polygon gatePoly;
    Point pcircle;

    private Point l1, l2;
    private Point[] euroGatePoints;
    private Point[] triPoints;

    public void setPoints() {
        super.setPoints();
        double dn = getDn();
        int hs = 16;
        int ww = 16;
        if (ww > dn / 2)
            ww = (int) (dn / 2);

        if (pcircle == null)
            pcircle = new Point();
        // the body stands between `back` and `front`, the circle at one of its ends
        boolean circleFirst = hasFlag(FLAG_DEMORGAN);
        double back = circleFirst ? .5 - (ww - 5) / dn : .5 - ww / dn;
        double front = circleFirst ? .5 + ww / dn : .5 + (ww - 5) / dn;
        interpPoint(geom().getPoint1(), geom().getPoint2(), geom().getLead1(), .5 - (circleFirst ? ww + 2 : ww) / dn);
        interpPoint(geom().getPoint1(), geom().getPoint2(), geom().getLead2(), .5 + (circleFirst ? ww : ww + 2) / dn);
        interpPoint(geom().getPoint1(), geom().getPoint2(), pcircle, .5 + (circleFirst ? 2 - ww : ww - 2) / dn);
        if (l1 == null)
            l1 = new Point();
        interpPoint(geom().getPoint1(), geom().getPoint2(), l1, back);

        if (displaySettings().euroGates()) {
            if (euroGatePoints == null)
                euroGatePoints = newPointArray(4);
            if (l2 == null)
                l2 = new Point();
            interpPoint(geom().getPoint1(), geom().getPoint2(), l2, front); // make room for circle
            interpPoint2(l1, l2, euroGatePoints[0], euroGatePoints[1], 0, hs);
            interpPoint2(l1, l2, euroGatePoints[3], euroGatePoints[2], 1, hs);
            gatePoly = createPolygon(euroGatePoints);
            if (center == null)
                center = new Point();
            interpPoint(l1, l2, center, .5);
        } else {
            if (triPoints == null)
                triPoints = newPointArray(3);
            interpPoint2(l1, geom().getLead2(), triPoints[0], triPoints[1], 0, hs);
            interpPoint(geom().getPoint1(), geom().getPoint2(), triPoints[2], front);
            gatePoly = createPolygon(triPoints);
        }
        setBbox(geom().getPoint1(), geom().getPoint2(), hs);
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    public void stamp() {
        simulator().stampVoltageSource(0, getNode(1), voltSource);
    }

    double lastOutputVoltage;

    public void startIteration() {
        lastOutputVoltage = getNodeVoltage(1);
        outputKnown = true;
    }

    public void doStep() {
        CircuitSimulator simulator = simulator();
        double out = getNodeVoltage(0) > highVoltage * .5 ? 0 : highVoltage;
        double maxStep = isDcAnalysis() ? Double.MAX_VALUE : slewRate * simulator.timeStep * 1e9;
        out = Math.max(Math.min(lastOutputVoltage + maxStep, out), lastOutputVoltage - maxStep);
        simulator.updateVoltageSource(0, getNode(1), voltSource, out);
    }

    double getVoltageDiff() {
        return getNodeVoltage(0);
    }

    public void getInfo(String arr[]) {
        arr[0] = "inverter";
        arr[1] = "Vi = " + getVoltageText(getNodeVoltage(0));
        arr[2] = "Vo = " + getVoltageText(getNodeVoltage(1));
    }

    @Override
    double getLogicVoltage() {
        return highVoltage;
    }

    @Override
    void setLogicVoltage(double voltage) {
        highVoltage = voltage;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Slew Rate (V/ns)", slewRate, 0, 0);
        if (n == 1)
            return new EditInfo("High Logic Voltage", highVoltage, 1, 10);
        if (n == 2)
            return EditInfo.createCheckbox("De Morgan Symbol", hasFlag(FLAG_DEMORGAN));
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            slewRate = ei.value;
        if (n == 1)
            highVoltage = GateElm.lastHighVoltage = ei.value;
        if (n == 2) {
            flags = ei.changeFlag(flags, FLAG_DEMORGAN);
            setPoints();
        }
    }

    // there is no current path through the inverter input, but there
    // is an indirect path through the output to ground.
    public boolean getConnection(int n1, int n2) {
        return false;
    }

    @Override
    public boolean needsBias(int post) {
        return post == 0;
    }

    @Override
    public boolean isIdealOutput(int n) {
        return n == 1;
    }

    public boolean hasGroundConnection(int n1) {
        return (n1 == 1);
    }

    public int getShortcut() {
        return '1';
    }

    @Override
    public double getCurrentIntoNode(int n) {
        if (n == 1)
            return current;
        return 0;
    }

    @Override
    public String getJsonTypeName() {
        return "Inverter";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("high_voltage", getJsonUnitText(highVoltage, "V"));
        props.put("slew_rate", slewRate);
        if (hasFlag(FLAG_DEMORGAN))
            props.put("de_morgan_symbol", true);
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("de_morgan_symbol", false);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        highVoltage = getJsonDouble(properties, "high_voltage", highVoltage);
        slewRate = getJsonDouble(properties, "slew_rate", slewRate);
        applyJsonFlagProperty(properties, "de_morgan_symbol", FLAG_DEMORGAN);
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "in", "out" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.instance("inverter", "inverter, " + SpiceSheet.value(highVoltage) + " V logic", new String[] { "a", "y" },
                sheet.logicOutput("y", SpiceSheet.value(highVoltage) + "*(1-"
                        + SpiceSheet.level("V(a)", SpiceSheet.value(highVoltage / 2), highVoltage) + ")", 0));
        return true;
    }
}
