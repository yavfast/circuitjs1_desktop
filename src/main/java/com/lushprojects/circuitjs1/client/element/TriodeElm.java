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
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class TriodeElm extends CircuitElm {
    /** The plate and the cathode have changed sides. */
    static final int FLAG_FLIP = 1;
    /** The plate is on the same side whichever way the triode was drawn; older files do not have it. */
    static final int FLAG_DSIGN_FIX = 2;

    double mu, kg1;
    double curcountp, curcountc, curcountg, currentp, currentg, currentc;
    final double gridCurrentR = 6000;

    public TriodeElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        mu = 93;
        kg1 = 680;
        flags |= FLAG_DSIGN_FIX;
        setup();
    }

    public TriodeElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        mu = parseDouble(st.nextToken());
        kg1 = parseDouble(st.nextToken());
        setup();
    }

    void setup() {
        noDiagonal = true;
    }

    public boolean nonLinear() {
        return true;
    }

    public void reset() {
        setNodeVoltageDirect(0, 0);
        setNodeVoltageDirect(1, 0);
        setNodeVoltageDirect(2, 0);
        lastv0 = lastv1 = lastv2 = 0;
        curcount = 0;
    }

    public String dump() {
        return dumpValues(super.dump(), mu, kg1);
    }

    int getDumpType() {
        return 173;
    }

    Point plate[], grid[], cath[], midgrid, midcath;
    int circler;

    public void setPoints() {
        super.setPoints();
        double dn = getDn();
        int side = hasFlag(FLAG_DSIGN_FIX) ? getDsign() : 1;
        if (hasFlag(FLAG_FLIP))
            side = -side;
        plate = newPointArray(4);
        grid = newPointArray(8);
        cath = newPointArray(4);
        grid[0] = geom().getPoint1();
        int nearw = 8 * side;
        interpPoint(geom().getPoint1(), geom().getPoint2(), plate[1], 1, nearw);
        int farw = 32 * side;
        interpPoint(geom().getPoint1(), geom().getPoint2(), plate[0], 1, farw);
        int platew = 18;
        interpPoint2(geom().getPoint2(), plate[1], plate[2], plate[3], 1, platew);

        circler = 24;
        interpPoint(geom().getPoint1(), geom().getPoint2(), grid[1], (dn - circler) / dn, 0);
        int i;
        for (i = 0; i != 3; i++) {
            interpPoint(grid[1], geom().getPoint2(), grid[2 + i * 2], (i * 3 + 1) / 4.5, 0);
            interpPoint(grid[1], geom().getPoint2(), grid[3 + i * 2], (i * 3 + 2) / 4.5, 0);
        }
        midgrid = geom().getPoint2();

        int cathw = 16 * side;
        midcath = interpPoint(geom().getPoint1(), geom().getPoint2(), 1, -nearw);
        interpPoint2(geom().getPoint2(), plate[1], cath[1], cath[2], -1, cathw);
        interpPoint(geom().getPoint2(), plate[1], cath[3], -1.2, -cathw);
        interpPoint(geom().getPoint2(), plate[1], cath[0], -farw / (double) nearw, cathw);
    }

    public void draw(Graphics g) {
        g.setColor(neutralColor());
        drawThickCircle(g, geom().getPoint2().x, geom().getPoint2().y, circler);
        Point center = geom().getPoint2();
        setBbox(center.x - circler, center.y - circler, center.x + circler, center.y + circler);
        adjustBbox(geom().getPoint1(), geom().getPoint1());
        adjustBbox(plate[0], cath[0]);
        // draw plate
        setVoltageColor(g, getNodeVoltage(0));
        setPowerColor(g, currentp * (getNodeVoltage(0) - getNodeVoltage(2)));
        drawThickLine(g, plate[0], plate[1]);
        drawThickLine(g, plate[2], plate[3]);
        // draw grid
        setVoltageColor(g, getNodeVoltage(1));
        setPowerColor(g, currentg * (getNodeVoltage(1) - getNodeVoltage(2)));
        int i;
        for (i = 0; i != 8; i += 2)
            drawThickLine(g, grid[i], grid[i + 1]);
        // draw cathode
        setVoltageColor(g, getNodeVoltage(2));
        setPowerColor(g, 0);
        for (i = 0; i != 3; i++)
            drawThickLine(g, cath[i], cath[i + 1]);
        // draw dots
        curcountp = updateDotCount(currentp, curcountp);
        curcountc = updateDotCount(currentc, curcountc);
        curcountg = updateDotCount(currentg, curcountg);
        if (circuitEditor().dragElm != this) {
            drawDots(g, plate[0], midgrid, curcountp);
            drawDots(g, midgrid, midcath, curcountc);
            drawDots(g, midcath, cath[1], addCurCount(curcountc, 8));
            drawDots(g, cath[1], cath[0], addCurCount(curcountc, 8));
            drawDots(g, geom().getPoint1(), midgrid, curcountg);
        }
        drawPosts(g);
    }

    public double getCurrentIntoNode(int n) {
        if (n == 2)
            return currentc;
        if (n == 0)
            return -currentp;
        return -currentg;
    }

    public Point getPost(int n) {
        return (n == 0) ? plate[0] : (n == 1) ? grid[0] : cath[0];
    }

    public int getPostCount() {
        return 3;
    }

    public double getPower() {
        return (getNodeVoltage(0) - getNodeVoltage(2)) * currentc
                + (getNodeVoltage(gridN) - getNodeVoltage(cathN)) * currentg;
    }

    public double getCurrent() {
        return currentc;
    } // for scope

    final int gridN = 1;
    final int cathN = 2;
    final int plateN = 0;

    double lastv0, lastv1, lastv2;

    public void doStep() {
        double vs[] = new double[3];
        vs[0] = getNodeVoltage(0);
        vs[1] = getNodeVoltage(1);
        vs[2] = getNodeVoltage(2);
        if (vs[1] > lastv1 + .5)
            vs[1] = lastv1 + .5;
        if (vs[1] < lastv1 - .5)
            vs[1] = lastv1 - .5;
        if (vs[2] > lastv2 + .5)
            vs[2] = lastv2 + .5;
        if (vs[2] < lastv2 - .5)
            vs[2] = lastv2 - .5;
        double vgk = vs[gridN] - vs[cathN];
        double vpk = vs[plateN] - vs[cathN];
        CircuitSimulator simulator = simulator();
        if (Math.abs(lastv0 - vs[0]) > .01 ||
                Math.abs(lastv1 - vs[1]) > .01 ||
                Math.abs(lastv2 - vs[2]) > .01)
            simulator.converged = false;
        lastv0 = vs[0];
        lastv1 = vs[1];
        lastv2 = vs[2];
        double ids = 0;
        double gm = 0;
        double Gds = 0;
        double ival = vgk + vpk / mu;
        currentg = 0;
        if (vgk > .01) {
            simulator.stampResistor(getNode(gridN), getNode(cathN), gridCurrentR);
            currentg = vgk / gridCurrentR;
        } else
            simulator.stampResistor(getNode(gridN), getNode(cathN), 1e8); // avoid singular matrix
        if (ival < 0) {
            // should be all zero, but that causes a singular matrix,
            // so instead we treat it as a large resistor
            Gds = 1e-8;
            ids = vpk * Gds;
        } else {
            ids = Math.pow(ival, 1.5) / kg1;
            double q = 1.5 * Math.sqrt(ival) / kg1;
            // gm = dids/dgk;
            // Gds = dids/dpk;
            gm = q;
            Gds = q / mu;
        }
        currentp = ids;
        currentc = ids + currentg;
        double rs = -ids + Gds * vpk + gm * vgk;
        simulator.stampMatrix(getNode(plateN), getNode(plateN), Gds);
        simulator.stampMatrix(getNode(plateN), getNode(cathN), -Gds - gm);
        simulator.stampMatrix(getNode(plateN), getNode(gridN), gm);

        simulator.stampMatrix(getNode(cathN), getNode(plateN), -Gds);
        simulator.stampMatrix(getNode(cathN), getNode(cathN), Gds + gm);
        simulator.stampMatrix(getNode(cathN), getNode(gridN), -gm);

        simulator.stampRightSide(getNode(plateN), rs);
        simulator.stampRightSide(getNode(cathN), -rs);
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        simulator.stampNonLinear(getNode(0));
        simulator.stampNonLinear(getNode(1));
        simulator.stampNonLinear(getNode(2));
    }

    public void getInfo(String arr[]) {
        arr[0] = "triode";
        double vac = getNodeVoltage(plateN) - getNodeVoltage(cathN);
        double vgc = getNodeVoltage(gridN) - getNodeVoltage(cathN);
        double vag = getNodeVoltage(plateN) - getNodeVoltage(gridN);
        arr[1] = "Vac = " + getVoltageText(vac);
        arr[2] = "Vgc = " + getVoltageText(vgc);
        arr[3] = "Vag = " + getVoltageText(vag);
        arr[4] = "Ic = " + getUnitText(currentc, "A");
        arr[5] = "Ig = " + getUnitText(currentg, "A");
    }

    // grid not connected to other terminals
    public boolean getConnection(int n1, int n2) {
        return !(n1 == 1 || n2 == 1);
    }

    @Override
    public boolean needsBias(int post) {
        return post == 1;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("mu", mu, 0, 0).setDimensionless();
        if (n == 1)
            return new EditInfo("kg1", kg1, 0, 0).setDimensionless();
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value > 0)
            mu = ei.value;
        if (n == 1 && ei.value > 0)
            kg1 = ei.value;
    }

    public boolean canViewInScope() {
        return true;
    }

    double getVoltageDiff() {
        return getNodeVoltage(plateN) - getNodeVoltage(cathN);
    }

    public void flipX(int c2, int count) {
        // without FLAG_DSIGN_FIX the plate changes sides with the direction of the triode
        if (getX() == getX2() || !hasFlag(FLAG_DSIGN_FIX))
            flags ^= FLAG_FLIP;
        super.flipX(c2, count);
    }

    public void flipY(int c2, int count) {
        if (getY() == getY2() || !hasFlag(FLAG_DSIGN_FIX))
            flags ^= FLAG_FLIP;
        super.flipY(c2, count);
    }

    public void flipXY(int xmy, int count) {
        flags ^= FLAG_FLIP;
        super.flipXY(xmy, count);
    }

    @Override
    public String getJsonTypeName() {
        return "Triode";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("mu", mu);
        props.put("kg1", kg1);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // Same validation as setEditValue: only positive values are accepted.
        double v = getJsonDouble(properties, "mu", mu);
        if (v > 0)
            mu = v;
        v = getJsonDouble(properties, "kg1", kg1);
        if (v > 0)
            kg1 = v;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "plate", "grid", "cathode" };
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("currentp", currentp);
        state.put("currentg", currentg);
        state.put("currentc", currentc);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state.containsKey("currentp"))
            currentp = ((Number) state.get("currentp")).doubleValue();
        if (state.containsKey("currentg"))
            currentg = ((Number) state.get("currentg")).doubleValue();
        if (state.containsKey("currentc"))
            currentc = ((Number) state.get("currentc")).doubleValue();
    }
}
