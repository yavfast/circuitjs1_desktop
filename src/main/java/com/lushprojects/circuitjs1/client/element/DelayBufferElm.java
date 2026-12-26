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
import com.lushprojects.circuitjs1.client.util.Locale;

public class DelayBufferElm extends CircuitElm {
    double delay, threshold, highVoltage;

    public DelayBufferElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        noDiagonal = true;
        threshold = 2.5;
        highVoltage = 5;
    }

    public DelayBufferElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        noDiagonal = true;
        delay = Double.parseDouble(st.nextToken());
        threshold = 2.5;
        highVoltage = 5;
        try {
            threshold = Double.parseDouble(st.nextToken());
            highVoltage = Double.parseDouble(st.nextToken());
        } catch (Exception e) {
        }
        double[] saved = readSavedState(st, 2);
        if (saved != null) {
            loadedRemaining = saved[1];
            boolean in = (saved[0] > threshold) != (loadedRemaining >= 0);
            setNodeVoltageDirect(0, threshold + (in ? highVoltage : -highVoltage) / 2);
            setNodeVoltageDirect(1, saved[0]);
            outputKnown = true;
        }
    }

    public String dump() {
        String line = dumpValues(super.dump(), delay, threshold, highVoltage);
        double out = getNodeVoltage(1);
        return !outputKnown && getNodeVoltage(0) == 0 && out == 0 || !Double.isFinite(out) ? line : dumpValues(line, out, getRemaining());
    }

    /** [SP_ELC_02_06] The output is that of a run or of a file, not the zero of a new element. */
    private boolean outputKnown;

    /** From a load to the first step: what {@link #getRemaining} was when the circuit was saved. */
    private double loadedRemaining = -1;

    /** @return the time until the output follows the input, -1 when it has followed already */
    private double getRemaining() {
        if (loadedRemaining >= 0) {
            return loadedRemaining;
        }
        boolean pending = getNodeVoltage(0) > threshold != getNodeVoltage(1) > threshold;
        return pending ? Math.max(0, delayEndTime - simulator().t) : -1;
    }

    @Override
    public void startIteration() {
        outputKnown = true;
        if (loadedRemaining >= 0) {
            delayEndTime = simulator().t + loadedRemaining;
            loadedRemaining = -1;
        }
        startEndTime = delayEndTime;
    }

    // that of the last finished step: an iteration of a step given up may have started the delay anew
    private double startEndTime;

    @Override
    public void stepFailed() {
        delayEndTime = startEndTime;
    }

    @Override
    public void reset() {
        super.reset();
        loadedRemaining = -1;
        outputKnown = false;
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("remaining", getRemaining());
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        loadedRemaining = getJsonDouble(state, "remaining", -1);
    }

    int getDumpType() {
        return 422;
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
        curcount = updateDotCount(current, curcount);
        drawDots(g, geom().getLead2(), geom().getPoint2(), curcount);
    }

    Polygon gatePoly;

    private Point l2;
    private Point[] euroGatePoints;
    private Point[] triPoints;

    public void setPoints() {
        super.setPoints();
        double dn = getDn();
        int hs = 16;
        int ww = 16 - 2;
        if (ww > dn / 2)
            ww = (int) (dn / 2);

        interpPoint(geom().getPoint1(), geom().getPoint2(), geom().getLead1(), .5 - ww / dn);
        interpPoint(geom().getPoint1(), geom().getPoint2(), geom().getLead2(), .5 + ww / dn);

        if (displaySettings().euroGates()) {
            if (euroGatePoints == null)
                euroGatePoints = newPointArray(4);
            if (l2 == null)
                l2 = new Point();
            interpPoint(geom().getPoint1(), geom().getPoint2(), l2, .5 + (ww - 5) / dn);
            interpPoint2(geom().getLead1(), l2, euroGatePoints[0], euroGatePoints[1], 0, hs);
            interpPoint2(geom().getLead1(), l2, euroGatePoints[3], euroGatePoints[2], 1, hs);
            gatePoly = createPolygon(euroGatePoints);
            if (center == null)
                center = new Point();
            interpPoint(geom().getLead1(), l2, center, .5);
        } else {
            if (triPoints == null)
                triPoints = newPointArray(3);
            interpPoint2(geom().getLead1(), geom().getLead2(), triPoints[0], triPoints[1], 0, hs);
            interpPoint(geom().getPoint1(), geom().getPoint2(), triPoints[2], .5 + ww / dn);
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

    double delayEndTime;

    public void doStep() {
        CircuitSimulator simulator = simulator();
        boolean inState = getNodeVoltage(0) > threshold;
        boolean outState = getNodeVoltage(1) > threshold;
        if (inState != outState) {
            if (simulator.t >= delayEndTime || isDcAnalysis())
                outState = inState;
        } else
            delayEndTime = simulator.t + delay;
        simulator.updateVoltageSource(0, getNode(1), voltSource, outState ? highVoltage : 0);
    }

    double getVoltageDiff() {
        return getNodeVoltage(0);
    }

    public void getInfo(String arr[]) {
        arr[0] = Locale.LS("buffer");
        arr[1] = Locale.LS("delay = ") + getUnitText(delay, "s");
        arr[2] = "Vi = " + getVoltageText(getNodeVoltage(0));
        arr[3] = "Vo = " + getVoltageText(getNodeVoltage(1));
    }

    @Override
    double getLogicVoltage() {
        return highVoltage;
    }

    @Override
    void setLogicVoltage(double voltage) {
        if (highVoltage > 0)
            threshold *= voltage / highVoltage;
        highVoltage = voltage;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Delay (s)", delay, 0, 0);
        if (n == 1)
            return new EditInfo("Threshold (V)", threshold, 0, 0);
        if (n == 2)
            return new EditInfo("High Logic Voltage", highVoltage, 0, 0);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            delay = ei.value;
        if (n == 1)
            threshold = ei.value;
        if (n == 2)
            highVoltage = ei.value;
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

    @Override
    public double getCurrentIntoNode(int n) {
        if (n == 1)
            return current;
        return 0;
    }

    @Override
    public String getJsonTypeName() {
        return "DelayBuffer";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("delay", getJsonUnitText(delay, "s"));
        props.put("threshold", getJsonUnitText(threshold, "V"));
        props.put("high_voltage", getJsonUnitText(highVoltage, "V"));
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        delay = getJsonDouble(properties, "delay", delay);
        threshold = getJsonDouble(properties, "threshold", threshold);
        highVoltage = getJsonDouble(properties, "high_voltage", highVoltage);
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "in", "out" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.instance("delay", "buffer with a delay of " + SpiceSheet.value(delay) + " s", new String[] { "a", "y" },
                sheet.logicOutput("y", SpiceSheet.value(highVoltage) + "*"
                        + SpiceSheet.level("V(a)", SpiceSheet.value(threshold), highVoltage), delay));
        return true;
    }
}
