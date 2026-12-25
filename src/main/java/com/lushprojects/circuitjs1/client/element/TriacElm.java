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

// 3 nodes, 2 internal nodes
// 1 = MT1, 0 = MT2, 2 = gate
// 3 = internal node between MT1 and MT2 (mtinode)
// 1,3 = variable resistor
// 3,0 = back-to-back diodes
// 2,1 = resistor
// MT1 and MT2 are nodes 1 and 0 (instead of 0 and 1) so that MT1 will be at the bottom when drawn bottom-to-top

import com.lushprojects.circuitjs1.client.Diode;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class TriacElm extends CircuitElm {
    final int mt1node = 1;
    final int mt2node = 0;
    final int gnode = 2;
    final int mtinode = 3;

    Diode diode03, diode30;
    boolean state;

    public TriacElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        setDefaults();
        setup();
    }

    public TriacElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        setDefaults();
        triggerI = Double.parseDouble(st.nextToken());
        holdingI = Double.parseDouble(st.nextToken());
        cresistance = Double.parseDouble(st.nextToken());
        state = keepsState = parseBool(st.nextToken());
        setup();
    }

    void setDefaults() {
        holdingI = .0082;
        triggerI = .01;
        cresistance = 100;
    }

    void setup() {
        diode03 = new Diode(simulator());
        diode03.setupForDefaultModel();
        diode30 = new Diode(simulator());
        diode30.setupForDefaultModel();
    }

    public boolean nonLinear() {
        return true;
    }

    public void reset() {
        super.reset();
        diode03.reset();
        diode30.reset();
        i1 = i2 = ig = 0;
        state = keepsState = false;
        curcount_1 = curcount_2 = curcount_g = 0;
    }

    int getDumpType() {
        return 206;
    }

    public String dump() {
        // "true"/"false" as in the original format (Boolean.parseBoolean readers); parseBool also takes 1/0
        return dumpValues(super.dump(), triggerI, holdingI, cresistance, String.valueOf(state));
    }

    /**
     * [SP_ELC_02_06] Loaded while it conducted. The first step after a load has no currents and no
     * voltages to judge by, so it keeps the state.
     */
    private boolean keepsState;

    double i1, i2, ig, curcount_1, curcount_2, curcount_g;
    double cresistance, triggerI, holdingI;

    final int hs = 8;
    Polygon poly;
    Point cathode[], gate[];

    Polygon arrows[];
    Point plate1[], plate2[];
    private Point ptemp1, ptemp2, ptemp3;

    // side of the gate, set by setPoints()
    int dir;

    @Override
    boolean hasGridPins() {
        return true;
    }

    public void setPoints() {
        super.setPoints();
        dir = 0;
        int dx = getDx();
        int dy = getDy();
        if (abs(dx) > abs(dy)) {
            dir = -sign(dx) * sign(dy);
            // point2 on the row of point1; the stored end keeps the side of the gate
            geom().setDrawnEnd(getX2(), getY());
        } else {
            dir = sign(dy) * sign(dx);
            // point2 on the column of point1
            geom().setDrawnEnd(getX(), getY2());
        }
        if (dir == 0)
            dir = 1;

        calcLeads(16);

        if (plate1 == null)
            plate1 = newPointArray(2);
        if (plate2 == null)
            plate2 = newPointArray(2);
        if (gate == null)
            gate = newPointArray(2);
        interpPoint2(geom().getLead1(), geom().getLead2(), plate1[0], plate1[1], 0, 16);
        interpPoint2(geom().getLead1(), geom().getLead2(), plate2[0], plate2[1], 1, 16);

        arrows = new Polygon[2];
        if (ptemp1 == null)
            ptemp1 = new Point();
        if (ptemp2 == null)
            ptemp2 = new Point();
        if (ptemp3 == null)
            ptemp3 = new Point();
        int i;
        for (i = 0; i != 2; i++) {
            int sgn = -1 + i * 2;
            interpPoint(geom().getLead1(), geom().getLead2(), ptemp1, i);
            interpPoint(geom().getLead1(), geom().getLead2(), ptemp2, 1 - i, 16 * sgn);
            interpPoint(geom().getLead1(), geom().getLead2(), ptemp3, 1 - i, 0 * sgn);
            arrows[i] = createPolygon(ptemp1, ptemp2, ptemp3);
        }

        double leadlen = (getDn() - 16) / 2;
        int grid = gateGrid(leadlen);
        int gatelen = grid;
        gatelen += leadlen % grid;
        if (leadlen < gatelen) {
            geom().setEndpoints(getX(), getY(), getX(), getY());
            return;
        }
        interpPoint(geom().getLead2(), geom().getPoint2(), gate[0], gatelen / leadlen, gatelen * dir);
        interpPoint(geom().getLead2(), geom().getPoint2(), gate[1], gatelen / leadlen,
                grid * 2 * dir);

    }

    /**
     * [SP_AGA_03_13] the pin letters of a vertical Triac drawn downwards, transient: only while
     * highlighted
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (highlighted && geom().getPoint1().x == geom().getPoint2().x
                && geom().getPoint2().y > geom().getPoint1().y) {
            Font f = unitsFont();
            int ds = sign(getDx());
            out.add(new TextPlacement("MT1", f, geom().getLead2().x + ((ds < 0) ? 5 : -30), geom().getLead2().y + 12).transientText(true));
            out.add(new TextPlacement("MT2", f, geom().getLead1().x + 5, geom().getLead1().y - 4).transientText(true)); // x+6 if ds=1, -12 if -1
            out.add(new TextPlacement("G", f, gate[0].x, gate[0].y + 12).transientText(true));
        }
    }

    public void draw(Graphics g) {
        double v1 = getNodeVoltage(0);
        double v2 = getNodeVoltage(1);
        setBbox(geom().getPoint1(), geom().getPoint2(), 6);
        adjustBbox(gate[0], gate[1]);

        draw2Leads(g);
        setVoltageColor(g, v1);
        setPowerColor(g, true);
        drawThickLine(g, plate1[0], plate1[1]);
        setVoltageColor(g, v2);
        setPowerColor(g, true);
        drawThickLine(g, plate2[0], plate2[1]);
        g.fillPolygon(arrows[0]);
        setVoltageColor(g, v1);
        setPowerColor(g, true);
        g.fillPolygon(arrows[1]);
        setVoltageColor(g, getNodeVoltage(gnode));

        drawThickLine(g, geom().getLead2(), gate[0]);
        drawThickLine(g, gate[0], gate[1]);

        curcount_1 = updateDotCount(i1, curcount_1);
        curcount_2 = updateDotCount(i2, curcount_2);
        curcount_g = updateDotCount(ig, curcount_g);
        if (circuitEditor().dragElm != this) {
            drawDots(g, geom().getPoint1(), geom().getLead2(), curcount_2);
            drawDots(g, geom().getPoint2(), geom().getLead2(), curcount_1);
            drawDots(g, gate[1], gate[0], curcount_g);
            drawDots(g, gate[0], geom().getLead2(), curcount_g + distance(gate[1], gate[0]));
        }

        int _dx = getDx();
        if ((needsHighlight() || circuitEditor().dragElm == this) && geom().getPoint1().x == geom().getPoint2().x
                && geom().getPoint2().y > geom().getPoint1().y) {
            g.setColor(foregroundColor());
            paintTexts(g).paint(0);
        }

        drawPosts(g);
    }

    public Point getPost(int n) {
        return (n == 0) ? geom().getPoint1() : (n == 1) ? geom().getPoint2() : gate[1];
    }

    @Override
    public double getCurrentIntoNode(int n) {
        if (n == 0)
            return -i2;
        if (n == 1)
            return -i1;
        return -ig;
    }

    public int getPostCount() {
        return 3;
    }

    public int getInternalNodeCount() {
        return 1;
    }

    double aresistance;

    public void stamp() {
        simulator().stampNonLinear(getNode(mt1node));
        simulator().stampNonLinear(getNode(mt2node));
        simulator().stampNonLinear(getNode(gnode));
        simulator().stampNonLinear(getNode(mtinode));
        simulator().stampResistor(getNode(gnode), getNode(mt1node), cresistance);
        diode03.stamp(getNode(mt2node), getNode(mtinode));
        diode30.stamp(getNode(mtinode), getNode(mt2node));
    }

    @Override
    public void stepFinished() {
        keepsState = false;
    }

    public void startIteration() {
        if (!keepsState) {
            if (Math.abs(i2) < holdingI)
                state = false;
            if (Math.abs(ig) > triggerI)
                state = true;
        }
        aresistance = (state) ? .01 : 10e5;
    }

    public void doStep() {
        diode03.doStep(getNodeVoltage(mt2node) - getNodeVoltage(mtinode));
        diode30.doStep(getNodeVoltage(mtinode) - getNodeVoltage(mt2node));
        simulator().stampResistor(getNode(mtinode), getNode(mt1node), aresistance);
    }

    public void getInfo(String arr[]) {
        arr[0] = "TRIAC";
        arr[1] = (state) ? "on" : "off";
        arr[2] = "Vmt2mt1 = " + getVoltageText(getNodeVoltage(mt2node) - getNodeVoltage(mt1node));
        arr[3] = "Imt1 = " + getCurrentText(i1);
        arr[4] = "Imt2 = " + getCurrentText(i2);
        arr[5] = "Ig = " + getCurrentText(ig);
        arr[6] = "P = " + getUnitText(getPower(), "W");
    }

    void calculateCurrent() {
        // aresistance can be 0 on startup
        if (aresistance == 0)
            i2 = 0;
        else
            i2 = (getNodeVoltage(mtinode) - getNodeVoltage(mt1node)) / aresistance;
        ig = -(getNodeVoltage(mt1node) - getNodeVoltage(gnode)) / cresistance;
        i1 = -i2 - ig;
    }

    public double getPower() {
        return (getNodeVoltage(mt2node) - getNodeVoltage(mt1node)) * i2
                + (getNodeVoltage(gnode) - getNodeVoltage(mt1node)) * ig;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Trigger Current (A)", triggerI, 0, 0);
        if (n == 1)
            return new EditInfo("Holding Current (A)", holdingI, 0, 0);
        if (n == 2)
            return new EditInfo("Gate-MT1 Resistance (ohms)", cresistance, 0, 0);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value > 0)
            triggerI = ei.value;
        if (n == 1 && ei.value > 0)
            holdingI = ei.value;
        if (n == 2 && ei.value > 0)
            cresistance = ei.value;
    }

    public boolean canViewInScope() {
        return true;
    }

    double getVoltageDiff() {
        return getNodeVoltage(mt2node) - getNodeVoltage(mt1node);
    }

    public double getCurrent() {
        return i2;
    } // for scope

    @Override
    public void setCircuitDocument(com.lushprojects.circuitjs1.client.CircuitDocument circuitDocument) {
        super.setCircuitDocument(circuitDocument);
        diode03.setSimulator(circuitDocument.simulator);
        diode30.setSimulator(circuitDocument.simulator);
    }

    // with the end on the axis the side of the gate is not in the end, and a flip would keep it
    void fixEnds() {
        Point pt = new Point();
        interpPoint(geom().getPoint1(), geom().getPoint2(), pt, 1, circuitEditor().gridSize * dir);
        setEndpoints(getX(), getY(), pt.x, pt.y);
    }

    public void flipX(int c2, int count) {
        fixEnds();
        super.flipX(c2, count);
    }

    public void flipY(int c2, int count) {
        fixEnds();
        super.flipY(c2, count);
    }

    public void flipXY(int c2, int count) {
        fixEnds();
        super.flipXY(c2, count);
    }

    @Override
    public String getJsonTypeName() {
        return "Triac";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("trigger_current", getJsonUnitText(triggerI, "A"));
        props.put("holding_current", getJsonUnitText(holdingI, "A"));
        props.put("gate_resistance", getJsonUnitText(cresistance, "Ohm"));
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // Same validation as setEditValue: only positive values are accepted.
        double v = getJsonDouble(properties, "trigger_current", triggerI);
        if (v > 0)
            triggerI = v;
        v = getJsonDouble(properties, "holding_current", holdingI);
        if (v > 0)
            holdingI = v;
        v = getJsonDouble(properties, "gate_resistance", cresistance);
        if (v > 0)
            cresistance = v;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "mt2", "mt1", "gate" };
    }

    @Override
    public void applyJsonPinPositions(java.util.Map<String, java.util.Map<String, Integer>> pins) {
        super.applyJsonPinPositions(pins);
        restoreGateSide(pins);
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export TRIAC state
        state.put("on", this.state);
        if (Double.isFinite(aresistance)) {
            state.put("aresistance", aresistance);
        }
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> stateMap) {
        super.applyJsonState(stateMap);
        if (stateMap != null) {
            this.state = keepsState = getJsonBoolean(stateMap, "on", false);
            aresistance = getJsonDouble(stateMap, "aresistance", this.state ? .01 : 10e5);
        }
    }
}
