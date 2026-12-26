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
import com.lushprojects.circuitjs1.client.StringTokenizer;

/**
 * [SP_EIO_02_05] A wattmeter as a real one: a current path to put in series with the load, and a voltage input of
 * 10 MOhm to put across it. {@link WattmeterElm} measures between two lines that both pass through it.
 */
public class PowerMeterElm extends WattmeterElm {
    private static final double INPUT_RESISTANCE = 1e7;
    private static final String[] LABELS = { "V-", "V+", "I+", "I-" };
    /** The labels of the terminals need a box of this width and this distance between them along it. */
    private static final int LABEL_WIDTH = 32, LABEL_DISTANCE = 24;
    /** Where a label stands, in lengths of the stub from the post. */
    private static final double LABEL_PLACE = 1.75;

    public PowerMeterElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        meter = AVERAGE;
    }

    public PowerMeterElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    public int getDumpType() {
        return 437;
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    /** Room for the labels of the terminals. */
    @Override
    int minWidth() {
        return max(super.minWidth(), LABEL_WIDTH);
    }

    /** V+ lies beside I+: the posts of the voltage input are 0 = V-, 1 = V+. */
    @Override
    void orderPosts() {
        swap(posts);
        swap(inner);
    }

    private static void swap(Point[] points) {
        Point p = points[0];
        points[0] = points[1];
        points[1] = p;
    }

    public void stamp() {
        simulator().stampResistor(getNode(0), getNode(1), INPUT_RESISTANCE);
        stampContact(getNode(2), getNode(3), voltSources[1]);
    }

    /** The one voltage source is that of the current path. */
    public void setVoltageSource(int j, int vs) {
        voltSources[1] = vs;
    }

    public void setCurrent(int vn, double c) {
        currents[1] = c;
    }

    void calculateCurrent() {
        currents[0] = (getNodeVoltage(0) - getNodeVoltage(1)) / INPUT_RESISTANCE;
    }

    @Override
    public boolean isContact(int n1, int n2) {
        return n1 == 2 && n2 == 3;
    }

    double getVoltageDiff() {
        return getNodeVoltage(1) - getNodeVoltage(0);
    }

    @Override
    void drawLabels(Graphics g) {
        double distance = getDn() - 2 * LABEL_PLACE * distance(posts[0], inner[0]);
        if (abs(width) < LABEL_WIDTH || distance < LABEL_DISTANCE)
            return;
        g.save();
        g.setFont(unitsFont());
        g.setColor(needsHighlight() ? selectColor() : foregroundColor());
        for (int i = 0; i != 4; i++) {
            Point p = interpPoint(posts[i], inner[i], LABEL_PLACE);
            g.drawString(LABELS[i], p.x - (int) g.measureWidth(LABELS[i]) / 2, p.y + 4);
        }
        g.restore();
    }

    @Override
    public String getJsonTypeName() {
        return "PowerMeter";
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "V-", "V+", "I+", "I-" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.resistor(sheet.net(0), sheet.net(1), INPUT_RESISTANCE);
        return true;
    }
}
