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
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class LineElm extends ShapeElm {

    // the arrowheads: 0 none, 3 at both ends
    private static final int ARROW_END = 1;
    private static final int ARROW_START = 2;
    private static final String[] ARROW_NAMES = { "None", "At the End", "At the Start", "At Both Ends" };
    private static final String[] JSON_ARROWS = { "none", "end", "start", "both" };

    private int arrows;

    public LineElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        // x2/y2 already set by super constructor to xx/yy
        setBbox(getX(), getY(), getX2(), getY2());
    }

    public LineElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        arrows = readInt(st, 0, 0, 3);
        // super constructor sets endpoints to xa,ya,xb,yb
        setBbox(getX(), getY(), getX2(), getY2());
    }

    @Override
    int getDefaultStyle() {
        return SOLID;
    }

    @Override
    boolean hasOwnLook() {
        return arrows != 0;
    }

    @Override
    String dumpLook() {
        return Integer.toString(arrows);
    }

    int getDumpType() {
        return 423;
    }

    public boolean creationFailed() {
        return Math.hypot(getX() - getX2(), getY() - getY2()) < 16;
    }

    public void draw(Graphics g) {
        int x1 = getX(), y1 = getY(), x2 = getX2(), y2 = getY2();
        setBbox(x1, y1, x2, y2);
        double length = Math.hypot(x2 - x1, y2 - y1);
        double head = Math.min(6 + 3 * thickness, length / 2);
        // a thick line ends inside its arrowhead, so that it does not stand out at the tip
        double cut = length == 0 ? 0 : head * .8 / length;
        double from = (arrows & ARROW_START) != 0 ? cut : 0;
        double to = (arrows & ARROW_END) != 0 ? 1 - cut : 1;
        beginStroke(g);
        g.beginPath();
        g.moveTo(x1 + (x2 - x1) * from, y1 + (y2 - y1) * from);
        g.lineTo(x1 + (x2 - x1) * to, y1 + (y2 - y1) * to);
        g.stroke();
        endStroke(g);
        if (length == 0) {
            return;
        }
        double ux = (x2 - x1) / length * head, uy = (y2 - y1) / length * head;
        if ((arrows & ARROW_START) != 0) {
            drawArrowhead(g, x1, y1, -ux, -uy);
        }
        if ((arrows & ARROW_END) != 0) {
            drawArrowhead(g, x2, y2, ux, uy);
        }
    }

    /** @param ux, uy the arrow from the middle of its back to its tip */
    private void drawArrowhead(Graphics g, int tipX, int tipY, double ux, double uy) {
        double half = .45;
        Polygon p = new Polygon();
        p.addPoint(tipX, tipY);
        p.addPoint((int) Math.round(tipX - ux - uy * half), (int) Math.round(tipY - uy + ux * half));
        p.addPoint((int) Math.round(tipX - ux + uy * half), (int) Math.round(tipY - uy - ux * half));
        g.fillPolygon(p);
        for (int i = 0; i < p.npoints; i++) {
            adjustBbox(p.xpoints[i], p.ypoints[i], p.xpoints[i], p.ypoints[i]);
        }
    }

    @Override
    int getLookRowCount() {
        return 1;
    }

    @Override
    EditInfo getLookRow(int n) {
        return createChoiceRow("Arrowheads", ARROW_NAMES, arrows);
    }

    @Override
    void setLookRow(int n, EditInfo ei) {
        arrows = ei.choice.getSelectedIndex();
    }

    public int getMouseDistance(int gx, int gy) {
        int thresh = CLICK_DISTANCE;
        int d2 = lineDistanceSq(getX(), getY(), getX2(), getY2(), gx, gy);
        if (d2 <= thresh * thresh)
            return d2;
        return -1;
    }

    @Override
    public String getJsonTypeName() {
        return "Line";
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        arrows = getJsonIndex(properties, "arrows", JSON_ARROWS, arrows);
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("arrows", JSON_ARROWS[arrows]);
        return props;
    }
}
