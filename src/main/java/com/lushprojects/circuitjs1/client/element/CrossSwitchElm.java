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

import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class CrossSwitchElm extends SwitchElm {
    final int poleCount = 2;

    public CrossSwitchElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy, false);
        noDiagonal = true;
        allocPoles();
    }

    public CrossSwitchElm(CircuitDocument circuitDocument, int xx, int yy, boolean mm) {
        super(circuitDocument, xx, yy, mm);
        noDiagonal = true;
        allocPoles();
    }

    public CrossSwitchElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        readKey(st);
        noDiagonal = true;
        allocPoles();
    }

    int getDumpType() {
        return 430;
    }

    final int openhs = 16;
    final int posCount = 2;
    Point poleLeads[], throwLeads[], polePosts[], throwPosts[], linePoints[];
    Point crossPoints[];
    int voltageSources[];
    double currents[], curcounts[];

    /** Also for a switch inside a subcircuit, which never gets {@link #setPoints}. */
    private void allocPoles() {
        if (voltageSources == null || voltageSources.length != poleCount) {
            voltageSources = new int[poleCount];
            currents = new double[poleCount];
            curcounts = new double[poleCount];
        }
    }

    public void setPoints() {
        super.setPoints();
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        calcLeads(32);
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        double dn = getDn();
        allocPoles();
        if (throwPosts == null || throwPosts.length != 2 * poleCount) throwPosts = newPointArray(2 * poleCount);
        if (throwLeads == null || throwLeads.length != 4 * poleCount) throwLeads = newPointArray(4 * poleCount);
        if (poleLeads == null || poleLeads.length != poleCount) poleLeads = newPointArray(poleCount);
        if (polePosts == null || polePosts.length != poleCount) polePosts = newPointArray(poleCount);
        if (linePoints == null) linePoints = newPointArray(2);
        if (crossPoints == null || crossPoints.length != 6) crossPoints = newPointArray(6);
        int i;
        for (i = 0; i != poleCount; i++) {
            int offset = -i * openhs * 3;
            interpPoint(point1, point2, polePosts[i], 0, offset);
            interpPoint(lead1, lead2, poleLeads[i], 0, offset);
            interpPoint(point1, point2, throwPosts[i * 2], 1, offset - openhs);
            interpPoint(lead1, lead2, throwLeads[i * 4], 1, offset - openhs);
            interpPoint(point1, point2, throwPosts[i * 2 + 1], 1, offset + openhs);
            interpPoint(lead1, lead2, throwLeads[i * 4 + 1], 1, offset + openhs);
            interpPoint(lead1, lead2, throwLeads[i * 4 + 2], 1, offset + openhs * .33);
            if (useIECSymbol())
                interpPoint(lead1, lead2, throwLeads[i * 4 + 3], 1.2, offset - openhs * .33);
            else
                interpPoint(lead1, lead2, throwLeads[i * 4 + 3], 1, offset - openhs);
        }
        double dp = 16 / dn;
        interpPoint(point1, point2, crossPoints[0], 1 + dp, openhs);
        interpPoint(point1, point2, crossPoints[1], 1 + dp * 2, openhs);
        interpPoint(point1, point2, crossPoints[2], 1 + dp * 3, openhs);
        interpPoint(point1, point2, crossPoints[3], 1 + dp * 2, -openhs);
        interpPoint(point1, point2, crossPoints[4], 1 + dp, -openhs * 4);
        interpPoint(point1, point2, crossPoints[5], 1 + dp * 3, -openhs * 4);
    }

    /**
     * [SP_AGA_03_13] This drawing has no label: draw() does not call {@link SwitchElm#draw}, so
     * the switch's label placement is not inherited.
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
    }

    public void draw(Graphics g) {
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        setBbox(point1, point2, 1);
        adjustBbox(crossPoints[2], crossPoints[5]);

        int i;

        setVoltageColor(g, getNodeVoltage(1));
        drawThickLine(g, crossPoints[1], crossPoints[2]);
        drawThickLine(g, crossPoints[1], crossPoints[3]);
        drawThickLine(g, crossPoints[3], throwPosts[0]);
        drawThickLine(g, throwPosts[0], throwPosts[3]);
        setVoltageColor(g, getNodeVoltage(3));
        drawThickLine(g, throwPosts[2], crossPoints[5]);
        drawThickLine(g, throwPosts[1], crossPoints[0]);
        drawThickLine(g, crossPoints[0], crossPoints[4]);

        for (i = 0; i != poleCount; i++) {
            setVoltageColor(g, getNodeVoltage(i * 2));
            drawThickLine(g, polePosts[i], poleLeads[i]);
            setVoltageColor(g, getNodeVoltage(i * 2 + 1));
            if (useIECSymbol())
                drawThickLine(g, throwLeads[i * 4], throwLeads[i * 4 + 2]);
            drawThickLine(g, throwPosts[i * 2], throwLeads[i * 4]);
            setVoltageColor(g, getNodeVoltage(3 - i * 2));
            drawThickLine(g, throwPosts[i * 2 + 1], throwLeads[i * 4 + 1]);

            // draw line
            if (!needsHighlight())
                g.setColor(Color.lightGray);

            if (i < poleCount - 1) {
                int offset = -i * openhs * 3;
                int adj = position * -3;
                interpPoint(point1, point2, linePoints[0], .5, offset - openhs * (.5 - position) + adj);
                interpPoint(point1, point2, linePoints[1], .5,
                        offset - openhs * 3 - openhs * (.5 - position) + 7 + adj);
                g.setLineDash(4, 4);
                g.drawLine(linePoints[0], linePoints[1]);
                g.setLineDash(0, 0);
            }

            // draw switch
            if (!needsHighlight())
                g.setColor(foregroundColor());
            drawThickLine(g, poleLeads[i], throwLeads[i * 4 + 3 - position * 2]);

            // current
            curcounts[i] = updateDotCount(currents[i], curcounts[i]);
            drawDots(g, polePosts[i], poleLeads[i], curcounts[i]);
            drawDots(g, throwLeads[i * 4 + position], throwPosts[i * 2 + position], curcounts[i]);
            if (i == 1 && position == 0)
                drawDots(g, throwPosts[2], crossPoints[5], curcounts[1]);
            if (i == 0 && position == 1) {
                drawDots(g, throwPosts[1], crossPoints[0], curcounts[0]);
                drawDots(g, crossPoints[0], crossPoints[4], curcounts[0]);
                drawDots(g, crossPoints[4], crossPoints[5], curcounts[0]);
            }
            if (i == 1 && position == 1)
                drawDots(g, throwPosts[3], throwPosts[0], curcounts[1]);
            drawDots(g, throwPosts[0], crossPoints[3], curcounts[position]);
            drawDots(g, crossPoints[3], crossPoints[1], curcounts[position]);
            drawDots(g, crossPoints[1], crossPoints[2], curcounts[position]);
        }

        drawPosts(g);
        drawPost(g, throwPosts[0]);
        drawPost(g, crossPoints[4]);
    }

    public double getCurrentIntoNode(int n) {
        if (n == 0 || n == 2)
            return -currents[n / 2];
        if (position == 0)
            return currents[n / 2];
        return currents[1 - n / 2];
    }

    public void setCurrent(int vn, double c) {
        if (vn == voltageSources[0])
            currents[0] = c;
        else
            currents[1] = c;
    }

    public Rectangle getSwitchRect() {
        return new Rectangle(poleLeads[0]).union(new Rectangle(throwLeads[1]))
                .union(new Rectangle(throwLeads[poleCount * 4 - 4]));
    }

    public Point getPost(int n) {
        if (n == 0 || n == 2)
            return polePosts[n / 2];
        if (n == 1)
            return crossPoints[2];
        return crossPoints[5];
    }

    public int getPostCount() {
        return 2 * poleCount;
    }

    void calculateCurrent() {
    }

    public void setVoltageSource(int j, int vs) {
        voltageSources[j] = vs;
    }

    public void stamp() {
        int i;
        if (position == 0) {
            for (i = 0; i != poleCount; i++)
                stampContact(getNode(i * 2), getNode(i * 2 + 1), voltageSources[i]);
        } else {
            for (i = 0; i != poleCount; i++)
                stampContact(getNode(i * 2), getNode(3 - i * 2), voltageSources[i]);
        }
    }

    public int getVoltageSourceCount() {
        return poleCount;
    }

    public boolean getConnection(int n1, int n2) {
        if (position == 0)
            return comparePair(n1, n2, 0, 1) || comparePair(n1, n2, 2, 3);
        else
            return comparePair(n1, n2, 0, 3) || comparePair(n1, n2, 2, 1);
    }

    public boolean isWireEquivalent() {
        return true;
    }

    // optimizing out this element is too complicated to be worth it (see #646)
    public boolean isRemovableWire() {
        return false;
    }

    public void getInfo(String arr[]) {
        arr[0] = "cross switch";
        int i;
        for (i = 0; i != poleCount; i++)
            arr[i + 1] = "I" + (i + 1) + " = " + getCurrentDText(currents[i]);
    }

    public int getShortcut() {
        return 0;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return EditInfo.createCheckbox("IEC Symbol", useIECSymbol());
        if (n == 1)
            return getKeyEditInfo();
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0) {
            flags = ei.changeFlag(flags, FLAG_IEC);
            setPoints();
        }
        if (n == 1)
            setKey(ei.textf.getText());
    }

    public void flipX(int c2, int count) {
        moveAxisForFlip(openhs * 3, getDx() == 0, count);
        super.flipX(c2, count);
    }

    public void flipY(int c2, int count) {
        moveAxisForFlip(openhs * 3, getDy() == 0, count);
        super.flipY(c2, count);
    }

    public void flipXY(int xmy, int count) {
        moveAxisForFlip(openhs * 3, false, count);
        super.flipXY(xmy, count);
    }

    @Override
    public String getJsonTypeName() {
        return "CrossSwitch";
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "pole1", "throw1", "pole2", "throw2" };
    }
}
