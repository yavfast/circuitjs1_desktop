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

import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class CurrentElm extends CircuitElm {
    /** The current is half at this part of the voltage limit; the width of the fall; what leaks at the limit. */
    private static final double LIMIT_MIDDLE = .975, LIMIT_WIDTH = .0025, LIMIT_LEAK = 1e-6;

    double currentValue;
    boolean broken;
    /** [SP_ESRC_02_09] The source gives its current up to this voltage; 0 = without a limit. */
    double maxVoltage;
    /** The voltage {@link #doStep} worked with last, and the current and its slope there. */
    private double lastVoltage, lastCurrent, lastSlope;

    public CurrentElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        currentValue = .01;
    }

    public CurrentElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        try {
            currentValue = parseDouble(st.nextToken());
            if (hasVoltageLimit() && st.hasMoreTokens())
                setMaxVoltage(parseDouble(st.nextToken()));
        } catch (Exception e) {
            currentValue = .01;
        }
    }

    @Override
    public String getIdPrefix() {
        return "I";
    }

    public String dump() {
        return isVoltageLimited() ? dumpValues(super.dump(), currentValue, maxVoltage) : dumpValues(super.dump(), currentValue);
    }

    /** Whether the element can have a voltage limit. */
    boolean hasVoltageLimit() {
        return true;
    }

    public boolean isVoltageLimited() {
        return maxVoltage > 0;
    }

    private void setMaxVoltage(double voltage) {
        maxVoltage = voltage > 0 && !Double.isInfinite(voltage) ? voltage : 0;
    }

    @Override
    public boolean nonLinear() {
        return isVoltageLimited();
    }

    @Override
    public void reset() {
        super.reset();
        lastVoltage = lastCurrent = lastSlope = 0;
    }

    int getDumpType() {
        return 'i';
    }

    Polygon arrow;
    Point ashaft1, ashaft2, center;
    private Point ptemp;

    public void setPoints() {
        super.setPoints();
        calcLeads(26);
        if (ashaft1 == null)
            ashaft1 = new Point();
        if (ashaft2 == null)
            ashaft2 = new Point();
        if (center == null)
            center = new Point();
        if (ptemp == null)
            ptemp = new Point();
        interpPoint(geom().getLead1(), geom().getLead2(), ashaft1, .25);
        interpPoint(geom().getLead1(), geom().getLead2(), ashaft2, .6);
        interpPoint(geom().getLead1(), geom().getLead2(), center, .5);
        interpPoint(geom().getLead1(), geom().getLead2(), ptemp, .75);
        arrow = calcArrow(center, ptemp, 4, 4);
    }

    /**
     * [SP_AGA_03_13] the source current beside the circle, when values are shown and the last
     * analysis found a current path ({@code current} is the stamped value, 0 when broken)
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (displaySettings().showValues() && current != 0) {
            String s = getShortUnitText(current, "A");
            int dx = getDx();
            int dy = getDy();
            if (dx == 0 || dy == 0)
                layoutValue(out, s, 12, 0, false);
        }
    }

    public void draw(Graphics g) {
        int cr = 12;
        draw2Leads(g);
        setVoltageColor(g, (getNodeVoltage(0) + getNodeVoltage(1)) / 2);
        setPowerColor(g, false);

        drawThickCircle(g, center.x, center.y, cr);
        drawThickLine(g, ashaft1, ashaft2);

        g.fillPolygon(arrow);
        setBbox(geom().getPoint1(), geom().getPoint2(), cr);
        doDots(g);
        paintTexts(g).paint(0);
        drawPosts(g);
    }

    // analyzeCircuit determines if current source has a path or if it's broken
    public void setBroken(boolean b) {
        // with a limit the voltage stops there, whatever the circuit is
        broken = b && !isVoltageLimited();
    }

    /** @return true when the last analysis found no current path (stamped as 100 MOhm instead) */
    public boolean isBroken() {
        return broken;
    }

    // we defer stamping current sources until we can tell if they have a current
    // path or not
    public void stamp() {
        if (broken) {
            // no current path; stamping a current source would cause a matrix error.
            simulator().stampResistor(getNode(0), getNode(1), 1e8);
            current = 0;
        } else if (isVoltageLimited()) {
            simulator().stampNonLinear(getNode(0));
            simulator().stampNonLinear(getNode(1));
        } else {
            // ok to stamp a current source
            simulator().stampCurrentSource(getNode(0), getNode(1), currentValue);
            current = currentValue;
        }
    }

    @Override
    public void applyStampedValues() {
        // what stamp() sets: 0 for a source without a current path (stamped as 100 MOhm)
        if (!isVoltageLimited())
            current = broken ? 0 : currentValue;
    }

    /**
     * [SP_ESRC_02_09] The current falls from its full value to nothing within a few percent below the limit. The
     * curve is concave before its middle and convex after it, so Newton's method finds the point from any start
     * when a step that would pass the middle stops there.
     */
    public void doStep() {
        if (!isVoltageLimited())
            return;
        double sign = currentValue < 0 ? -1 : 1;
        double full = Math.abs(currentValue);
        double middle = LIMIT_MIDDLE * maxVoltage;
        double width = LIMIT_WIDTH * maxVoltage;
        double leak = Math.max(full * LIMIT_LEAK / maxVoltage, 1e-15);

        double v = sign * getVoltageDiff();
        double expected = lastCurrent + lastSlope * (v - lastVoltage);
        if ((lastVoltage < middle && v > middle) || (lastVoltage > middle && v < middle)) {
            v = middle;
            simulator().converged = false;
        }
        double part = 1 / (1 + Math.exp((v - middle) / width));
        lastVoltage = v;
        lastCurrent = full * part - leak * v;
        lastSlope = -full * part * (1 - part) / width - leak;
        if (Math.abs(expected - lastCurrent) > full * LIMIT_LEAK)
            simulator().converged = false;

        simulator().stampConductance(getNode(0), getNode(1), -lastSlope);
        simulator().stampCurrentSource(getNode(0), getNode(1), sign * (lastCurrent - lastSlope * v));
        current = sign * lastCurrent;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Current (A)", currentValue, 0, .1, "A");
        if (n == 1 && hasVoltageLimit())
            return new EditInfo("Max Voltage (0 = unlimited)", maxVoltage, 0, 0, "V");
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            currentValue = ei.value;
        if (n == 1)
            setMaxVoltage(ei.value);
    }

    public void getInfo(String arr[]) {
        arr[0] = "current source";
        int i = getBasicInfo(arr);
        arr[i++] = "P = " + getUnitText(getPower(), "W");
        if (isVoltageLimited())
            arr[i++] = "Vmax = " + getVoltageText(maxVoltage);
    }

    double getVoltageDiff() {
        return getNodeVoltage(1) - getNodeVoltage(0);
    }

    public double getPower() {
        return -getVoltageDiff() * current;
    }

    @Override
    public String getJsonTypeName() {
        return "CurrentSource";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("current", getJsonUnitText(currentValue, "A"));
        if (isVoltageLimited())
            props.put("max_voltage", getJsonUnitText(maxVoltage, "V"));
        return props;
    }

    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        if (hasVoltageLimit())
            props.put("max_voltage", getJsonUnitText(0, "V"));
        return props;
    }

    // [SP_AGA_DEC_06] current enters the source at post 0 and leaves at post 1 (the arrow head)
    @Override
    public String[] getJsonPinNames() {
        return new String[] { "in", "out" };
    }

    // [SP_AGA_DEC_06] JSON 2.0 names, with the post each one placed
    private static final java.util.Map<String, Integer> LEGACY_PIN_ALIASES =
            jsonPinAliasMap("positive", "negative");

    @Override
    public java.util.Map<String, Integer> getJsonPinAliases() {
        return LEGACY_PIN_ALIASES;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        super.applyJsonProperties(props);

        // Parse current value
        currentValue = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
                getJsonString(props, "current", "10 mA"));
        if (hasVoltageLimit())
            setMaxVoltage(getJsonDouble(props, "max_voltage", 0));
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        if (broken) {
            // without a path for the current the simulator puts a resistor in its place
            sheet.resistor(sheet.net(0), sheet.net(1), 1e8);
            return true;
        }
        if (isVoltageLimited()) {
            sheet.noteSimplified("its voltage has no limit");
        }
        sheet.line(sheet.name("I"), sheet.net(0), sheet.net(1), "DC", SpiceSheet.value(currentValue));
        return true;
    }
}
