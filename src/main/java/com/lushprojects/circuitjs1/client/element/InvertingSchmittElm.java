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

import java.util.List;
import java.util.ArrayList;
import com.lushprojects.circuitjs1.client.CircuitDocument;

// contributed by Edward Calver

import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class InvertingSchmittElm extends CircuitElm {
    double slewRate; // V/ns
    double lowerTrigger;
    double upperTrigger;
    boolean state;
    double logicOnLevel;
    double logicOffLevel;

    public InvertingSchmittElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        noDiagonal = true;
        slewRate = .5;
        state = false;
        lowerTrigger = 1.66;
        upperTrigger = 3.33;
        logicOnLevel = 5;
        logicOffLevel = 0;
    }

    public InvertingSchmittElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        noDiagonal = true;
        slewRate = .5;
        lowerTrigger = 1.66;
        upperTrigger = 3.33;
        logicOnLevel = 5;
        logicOffLevel = 0;
        try {
            slewRate = parseDouble(st.nextToken());
            lowerTrigger = parseDouble(st.nextToken());
            upperTrigger = parseDouble(st.nextToken());
            logicOnLevel = parseDouble(st.nextToken());
            logicOffLevel = parseDouble(st.nextToken());
        } catch (Exception e) {
        }
        double[] saved = readSavedState(st, 2);
        if (saved != null) {
            // between the triggers the input leaves the state as it is
            setNodeVoltageDirect(0, (lowerTrigger + upperTrigger) / 2);
            setNodeVoltageDirect(1, saved[0]);
            state = saved[1] != 0;
            outputKnown = true;
        }
    }

    public String dump() {
        String line = dumpValues(super.dump(), slewRate, lowerTrigger, upperTrigger, logicOnLevel, logicOffLevel);
        double out = getNodeVoltage(1);
        return !outputKnown && getNodeVoltage(0) == 0 && out == 0 || !Double.isFinite(out) ? line : dumpValues(line, out, state ? 1 : 0);
    }

    /** [SP_ELC_02_06] The output is that of a run or of a file, not the zero of a new element. */
    private boolean outputKnown;

    // that of the last finished step: an iteration of a step given up may have crossed a trigger
    private boolean startState;

    @Override
    public void stepFailed() {
        state = startState;
    }

    @Override
    public void startIteration() {
        startState = state;
        outputKnown = true;
    }

    int getDumpType() {
        return 183;
    }// Trying to find unused type

    public void draw(Graphics g) {
        drawPosts(g);
        draw2Leads(g);
        g.setColor(needsHighlight() ? selectColor() : elementColor());
        drawThickPolygon(g, gatePoly);
        g.setLineWidth(2);
        drawPolygon(g, symbolPoly);
        g.setLineWidth(1);
        ;
        drawThickCircle(g, pcircle.x, pcircle.y, 3);
        curcount = updateDotCount(current, curcount);
        drawDots(g, geom().getLead2(), geom().getPoint2(), curcount);
    }

    Polygon gatePoly;
    Polygon symbolPoly;
    Point pcircle;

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
        interpPoint(geom().getPoint1(), geom().getPoint2(), geom().getLead1(), .5 - ww / dn);
        interpPoint(geom().getPoint1(), geom().getPoint2(), geom().getLead2(), .5 + (ww + 2) / dn);
        interpPoint(geom().getPoint1(), geom().getPoint2(), pcircle, .5 + (ww - 2) / dn);
        if (triPoints == null)
            triPoints = newPointArray(3);
        interpPoint2(geom().getLead1(), geom().getLead2(), triPoints[0], triPoints[1], 0, hs);
        interpPoint(geom().getPoint1(), geom().getPoint2(), triPoints[2], .5 + (ww - 5) / dn);

        gatePoly = createPolygon(triPoints);
        symbolPoly = getSchmittPolygon(1, .3f);
        setBbox(geom().getPoint1(), geom().getPoint2(), hs);
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    public void stamp() {
        simulator().stampVoltageSource(0, getNode(1), voltSource);
    }

    public void doStep() {
        double v0 = getNodeVoltage(1);
        double out;
        if (state) {// Output is high
            if (getNodeVoltage(0) > upperTrigger)// Input voltage high enough to set output low
            {
                state = false;
                out = logicOffLevel;
            } else {
                out = logicOnLevel;
            }
        } else {// Output is low
            if (getNodeVoltage(0) < lowerTrigger)// Input voltage low enough to set output high
            {
                state = true;
                out = logicOnLevel;
            } else {
                out = logicOffLevel;
            }
        }

        CircuitSimulator simulator = simulator();
        double maxStep = isDcAnalysis() ? Double.MAX_VALUE : slewRate * simulator.timeStep * 1e9;
        out = Math.max(Math.min(v0 + maxStep, out), v0 - maxStep);
        simulator.updateVoltageSource(0, getNode(1), voltSource, out);
    }

    double getVoltageDiff() {
        return getNodeVoltage(0);
    }

    public void getInfo(String arr[]) {
        arr[0] = "inverting Schmitt trigger";
        arr[1] = "Vi = " + getVoltageText(getNodeVoltage(0));
        arr[2] = "Vo = " + getVoltageText(getNodeVoltage(1));
    }

    @Override
    double getLogicVoltage() {
        return logicOnLevel;
    }

    @Override
    void setLogicVoltage(double voltage) {
        if (logicOnLevel > 0) {
            lowerTrigger *= voltage / logicOnLevel;
            upperTrigger *= voltage / logicOnLevel;
        }
        logicOnLevel = voltage;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            dlt = lowerTrigger;
            return new EditInfo("Lower threshold (V)", lowerTrigger, 0.01, 5);
        }
        if (n == 1) {
            dut = upperTrigger;
            return new EditInfo("Upper threshold (V)", upperTrigger, 0.01, 5);
        }
        if (n == 2)
            return new EditInfo("Slew Rate (V/ns)", slewRate, 0, 0);
        if (n == 3)
            return new EditInfo("High Logic Voltage", logicOnLevel, 0, 0);
        if (n == 4)
            return new EditInfo("Low Voltage (V)", logicOffLevel, 0, 0);

        return null;
    }

    double dlt;
    double dut;

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            dlt = ei.value;
        if (n == 1)
            dut = ei.value;
        if (n == 2)
            slewRate = ei.value;
        if (n == 3)
            logicOnLevel = ei.value;
        if (n == 4)
            logicOffLevel = ei.value;

        if (dlt > dut) {
            upperTrigger = dlt;
            lowerTrigger = dut;
        } else {
            upperTrigger = dut;
            lowerTrigger = dlt;
        }

    }

    // there is no current path through the InvertingSchmitt input, but there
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

    @Override
    public double getCurrentIntoNode(int n) {
        if (n == 1)
            return current;
        return 0;
    }

    @Override
    public String getJsonTypeName() {
        return "InvertingSchmitt";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("lower_trigger", getJsonUnitText(lowerTrigger, "V"));
        props.put("upper_trigger", getJsonUnitText(upperTrigger, "V"));
        props.put("slew_rate", slewRate);
        props.put("logic_on_level", getJsonUnitText(logicOnLevel, "V"));
        props.put("logic_off_level", getJsonUnitText(logicOffLevel, "V"));
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        double lt = getJsonDouble(properties, "lower_trigger", lowerTrigger);
        double ut = getJsonDouble(properties, "upper_trigger", upperTrigger);
        // keep lower <= upper, as setEditValue does
        if (lt > ut) {
            upperTrigger = lt;
            lowerTrigger = ut;
        } else {
            upperTrigger = ut;
            lowerTrigger = lt;
        }
        slewRate = getJsonDouble(properties, "slew_rate", slewRate);
        logicOnLevel = getJsonDouble(properties, "logic_on_level", logicOnLevel);
        logicOffLevel = getJsonDouble(properties, "logic_off_level", logicOffLevel);
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> map = super.getJsonState();
        map.put("state", state);
        return map;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> map) {
        super.applyJsonState(map);
        state = getJsonBoolean(map, "state", state);
        outputKnown |= state;
    }

    @Override
    public void reset() {
        super.reset();
        state = outputKnown = false;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "in", "out" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        writeSpiceTrigger(sheet, "schmitt_inv", logicOffLevel, logicOnLevel);
        return true;
    }

    /** @param above the output while the input is high */
    void writeSpiceTrigger(SpiceSheet sheet, String name, double above, double below) {
        List<String> body = new ArrayList<>();
        String state = sheet.hysteresisInput("a", lowerTrigger, upperTrigger, upperTrigger - lowerTrigger, body);
        body.addAll(sheet.logicOutput("y", SpiceSheet.value(below) + "+(" + SpiceSheet.value(above - below) + ")*" + state, 0));
        sheet.instance(name, "Schmitt trigger, " + SpiceSheet.value(lowerTrigger) + " V and " + SpiceSheet.value(upperTrigger) + " V",
                new String[] { "a", "y" }, body);
    }
}
