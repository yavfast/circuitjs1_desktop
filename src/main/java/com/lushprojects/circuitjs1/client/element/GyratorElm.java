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
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

/**
 * [SP_EOA_02_09] An ideal gyrator: the voltage of each port makes the current of the other one, {@code I1 = V2 / R},
 * {@code I2 = -V1 / R}. A capacitor C at one port looks like an inductor of {@code R*R*C} from the other one.
 */
public class GyratorElm extends CircuitElm {
    /**
     * Each port has this many times the resistance across it. A voltage source at one port and nothing at the other
     * has no solution otherwise.
     */
    private static final double PORT_RESISTANCE = 1e6;
    private static final int MIN_WIDTH = 32;
    /** Half of the box along the element, and what it is higher than the ports to each side. */
    private static final int BOX_HALF = 14, BOX_MARGIN = 8;

    private double resistance = 1000;
    /** Distance of the second line; negative above or to the left of the first one. */
    private int width = MIN_WIDTH;
    private final double[] currents = new double[2];
    private final double[] curcounts = new double[2];

    /** 0 and 2 are the plus and minus of port 1, 1 and 3 those of port 2. */
    private Point[] posts, stubs;
    private Point[] box;
    private Point center;
    private Font symbolFont;

    public GyratorElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        noDiagonal = true;
    }

    public GyratorElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        noDiagonal = true;
        try {
            setWidth(Integer.parseInt(st.nextToken()));
            setResistance(parseDouble(st.nextToken()));
        } catch (Exception e) {
        }
    }

    private void setWidth(int w) {
        if (w != 0)
            width = w;
    }

    private void setResistance(double r) {
        if (r > 0 && Double.isFinite(r))
            resistance = r;
    }

    @Override
    public String getIdPrefix() {
        return "GY";
    }

    @Override
    int getDumpType() {
        return 441;
    }

    @Override
    public String dump() {
        return dumpValues(super.dump(), width, resistance);
    }

    @Override
    public void drag(int xx, int yy) {
        xx = circuitEditor().snapGrid(xx);
        yy = circuitEditor().snapGrid(yy);
        int w = abs(xx - getX());
        int h = abs(yy - getY());
        if (h > w) {
            xx = getX();
            width = max(MIN_WIDTH, w);
        } else {
            yy = getY();
            width = max(MIN_WIDTH, h);
        }
        setEndpoints(getX(), getY(), xx, yy);
        setPoints();
    }

    @Override
    public void setPoints() {
        super.setPoints();
        double dn = getDn();
        int dx = getDx();
        int dy = getDy();
        // the second line is on the same side for both directions of the first one
        int ds = (dy == 0) ? sign(dx) : -sign(dy);
        Point point1 = geom().getPoint1();
        Point point2 = geom().getPoint2();
        posts = new Point[] { point1, point2, new Point(), new Point() };
        interpPoint(point1, point2, posts[2], 0, -width * ds);
        interpPoint(point1, point2, posts[3], 1, -width * ds);

        double edge = dn == 0 ? .5 : max(0, .5 - BOX_HALF / dn);
        stubs = newPointArray(4);
        for (int i = 0; i != 4; i += 2) {
            interpPoint(posts[i], posts[i + 1], stubs[i], edge);
            interpPoint(posts[i], posts[i + 1], stubs[i + 1], 1 - edge);
        }
        int out = (width < 0 ? -ds : ds) * BOX_MARGIN;
        box = newPointArray(4);
        interpPoint(point1, point2, box[0], edge, out);
        interpPoint(point1, point2, box[1], 1 - edge, out);
        interpPoint(point1, point2, box[2], 1 - edge, -width * ds - out);
        interpPoint(point1, point2, box[3], edge, -width * ds - out);
        center = interpPoint(box[0], box[2], .5);
        symbolFont = new Font("SansSerif", 0, 14);
    }

    private static double max(double a, double b) {
        return Math.max(a, b);
    }

    /** [SP_AGA_03_13] the letter for the phase shift of 180 degrees of one direction */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (center != null)
            layoutCentered(out, "\u03c0", center.x, center.y - 6, true, symbolFont, 0);
    }

    @Override
    public void draw(Graphics g) {
        for (int i = 0; i != 2; i++)
            curcounts[i] = updateDotCount(currents[i], curcounts[i]);
        for (int i = 0; i != 4; i++) {
            setVoltageColor(g, getNodeVoltage(i));
            drawThickLine(g, posts[i], stubs[i]);
            drawDots(g, posts[i], stubs[i], i < 2 ? curcounts[i] : -curcounts[i - 2]);
        }
        g.setColor(needsHighlight() ? selectColor() : elementColor());
        for (int i = 0; i != 4; i++)
            drawThickLine(g, box[i], box[(i + 1) % 4]);
        // from port 1 to port 2
        Point tail = new Point(center.x - sign(getDx()) * 8, center.y + 8 - sign(getDy()) * 4);
        Point head = new Point(center.x + sign(getDx()) * 8, center.y + 8 + sign(getDy()) * 4);
        g.drawLine(tail.x, tail.y, head.x, head.y);
        g.fillPolygon(calcArrow(tail, head, 5, 3));
        g.save();
        paintTexts(g).paint(0);
        g.restore();
        setBbox(posts[0], posts[3], 0);
        adjustBbox(box[0], box[2]);
        drawPosts(g);
    }

    @Override
    public int getPostCount() {
        return 4;
    }

    @Override
    public Point getPost(int n) {
        return posts[n];
    }

    @Override
    public void stamp() {
        CircuitSimulator simulator = simulator();
        double g = 1 / resistance;
        simulator.stampVCCurrentSource(getNode(0), getNode(2), getNode(1), getNode(3), g);
        simulator.stampVCCurrentSource(getNode(1), getNode(3), getNode(0), getNode(2), -g);
        simulator.stampResistor(getNode(0), getNode(2), resistance * PORT_RESISTANCE);
        simulator.stampResistor(getNode(1), getNode(3), resistance * PORT_RESISTANCE);
    }

    private double getPortVoltage(int port) {
        return getNodeVoltage(port) - getNodeVoltage(port + 2);
    }

    @Override
    void calculateCurrent() {
        double v1 = getPortVoltage(0);
        double v2 = getPortVoltage(1);
        currents[0] = (v2 + v1 / PORT_RESISTANCE) / resistance;
        currents[1] = (-v1 + v2 / PORT_RESISTANCE) / resistance;
    }

    @Override
    public void reset() {
        super.reset();
        currents[0] = currents[1] = curcounts[0] = curcounts[1] = 0;
    }

    @Override
    public double getCurrentIntoNode(int n) {
        return n < 2 ? -currents[n] : currents[n - 2];
    }

    @Override
    public double getCurrent() {
        return currents[0];
    }

    @Override
    double getVoltageDiff() {
        return getPortVoltage(0);
    }

    @Override
    public double getPower() {
        return getPortVoltage(0) * currents[0] + getPortVoltage(1) * currents[1];
    }

    @Override
    public boolean getConnection(int n1, int n2) {
        return n1 % 2 == n2 % 2;
    }

    @Override
    public void getInfo(String arr[]) {
        arr[0] = "gyrator";
        arr[1] = "R = " + getUnitText(resistance, Locale.ohmString);
        arr[2] = "V1 = " + getVoltageText(getPortVoltage(0));
        arr[3] = "I1 = " + getCurrentText(currents[0]);
        arr[4] = "V2 = " + getVoltageText(getPortVoltage(1));
        arr[5] = "I2 = " + getCurrentText(currents[1]);
    }

    @Override
    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Gyration Resistance (ohms)", resistance, 0, 0);
        return null;
    }

    @Override
    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            setResistance(ei.value);
    }

    @Override
    public void flipX(int c2, int count) {
        if (getDx() == 0)
            width = -width;
        super.flipX(c2, count);
    }

    @Override
    public void flipY(int c2, int count) {
        if (getDy() == 0)
            width = -width;
        super.flipY(c2, count);
    }

    @Override
    public String getJsonTypeName() {
        return "Gyrator";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("resistance", getJsonUnitText(resistance, "Ohm"));
        props.put("width", width);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        setResistance(getJsonDouble(properties, "resistance", 1000));
        setWidth(getJsonInt(properties, "width", width));
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "P1+", "P2+", "P1-", "P2-" };
    }
}
