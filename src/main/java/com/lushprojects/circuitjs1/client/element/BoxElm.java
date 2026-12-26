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
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class BoxElm extends ShapeElm {

    private static final int MAX_RADIUS = 1000;

    /** Of the filling, in percent; 0 for a box that is not filled. */
    private int fillOpacity;
    private int cornerRadius;

    public BoxElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        setEndpoints(xx, yy, xx, yy);
        setBbox(getX(), getY(), getX2(), getY2());
    }

    public BoxElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                  StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        fillOpacity = readInt(st, 0, 0, 100);
        cornerRadius = readInt(st, 0, 0, MAX_RADIUS);
        setEndpoints(xa, ya, xb, yb);
        setBbox(getX(), getY(), getX2(), getY2());
    }

    @Override
    int getDefaultStyle() {
        return DASHED;
    }

    @Override
    boolean hasOwnLook() {
        return fillOpacity != 0 || cornerRadius != 0;
    }

    @Override
    String dumpLook() {
        return fillOpacity + " " + cornerRadius;
    }

    int getDumpType() {
        return 'b';
    }

    public boolean creationFailed() {
        return Math.abs(getX2() - getX()) < 32 || Math.abs(getY2() - getY()) < 32;
    }

    /** A filled box lies behind the elements, whatever its place in the list. */
    @Override
    public double getBackdropArea() {
        return fillOpacity == 0 ? 0 : (double) Math.abs(getX2() - getX()) * Math.abs(getY2() - getY());
    }

    public void draw(Graphics g) {
        int x = Math.min(getX(), getX2());
        int y = Math.min(getY(), getY2());
        int w = Math.abs(getX2() - getX());
        int h = Math.abs(getY2() - getY());
        int r = Math.min(cornerRadius, Math.min(w, h) / 2);
        setBbox(x, y, x + w, y + h);
        if (fillOpacity > 0) {
            g.save();
            g.setColor(getShapeColor());
            g.setAlpha(fillOpacity / 100.);
            if (r == 0) {
                g.fillRect(x, y, w, h);
            } else {
                layoutOutline(g, x, y, w, h, r);
                g.fill();
            }
            g.restore();
        }
        beginStroke(g);
        if (r == 0) {
            g.drawRect(x, y, w, h);
        } else {
            layoutOutline(g, x, y, w, h, r);
            g.stroke();
        }
        endStroke(g);
    }

    /** The path of a rectangle with round corners; of arcs, so that a picture in SVG has them too. */
    private static void layoutOutline(Graphics g, int x, int y, int w, int h, int r) {
        double quarter = Math.PI / 2;
        g.beginPath();
        g.moveTo(x + r, y);
        g.lineTo(x + w - r, y);
        g.arc(x + w - r, y + r, r, -quarter, 0);
        g.lineTo(x + w, y + h - r);
        g.arc(x + w - r, y + h - r, r, 0, quarter);
        g.lineTo(x + r, y + h);
        g.arc(x + r, y + h - r, r, quarter, 2 * quarter);
        g.lineTo(x, y + r);
        g.arc(x + r, y + r, r, 2 * quarter, 3 * quarter);
        g.closePath();
    }

    @Override
    int getLookRowCount() {
        return 2;
    }

    @Override
    EditInfo getLookRow(int n) {
        return n == 0 ? createIntRow("Fill Opacity (%)", fillOpacity, 0, 100)
                : createIntRow("Corner Radius", cornerRadius, 0, MAX_RADIUS);
    }

    @Override
    void setLookRow(int n, EditInfo ei) {
        if (n == 0) {
            fillOpacity = clamp(ei.value, 0, 100);
        } else {
            cornerRadius = clamp(ei.value, 0, MAX_RADIUS);
        }
    }

    // only the edges count, so that what lies inside can be clicked, in a filled box too
    public int getMouseDistance(int gx, int gy) {
        int thresh = CLICK_DISTANCE;
        int x = getX();
        int y = getY();
        int x2 = getX2();
        int y2 = getY2();
        int dx1 = Math.abs(gx - x);
        int dy1 = Math.abs(gy - y);
        int dx2 = Math.abs(gx - x2);
        int dy2 = Math.abs(gy - y2);
        if (Math.abs(dx1) < thresh)
            return dx1 * dx1;
        if (Math.abs(dx2) < thresh)
            return dx2 * dx2;
        if (Math.abs(dy1) < thresh)
            return dy1 * dy1;
        if (Math.abs(dy2) < thresh)
            return dy2 * dy2;
        return -1;
    }

    public void selectRect(Rectangle r, boolean add) {
        if (r.contains(getBoundingBox()))
            selected = true;
        else if (!add)
            selected = false;
    }

    @Override
    public String getJsonTypeName() {
        return "Box";
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        fillOpacity = getJsonNumber(properties, "fill_opacity", fillOpacity, 0, 100);
        cornerRadius = getJsonNumber(properties, "corner_radius", cornerRadius, 0, MAX_RADIUS);
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("fill_opacity", fillOpacity);
        props.put("corner_radius", cornerRadius);
        return props;
    }
}
