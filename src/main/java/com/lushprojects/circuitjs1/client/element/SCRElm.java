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

// Silicon-Controlled Rectifier
// 3 nodes, 1 internal node
// 0 = anode, 1 = cathode, 2 = gate
// 0, 3 = variable resistor
// 3, 1 = diode
// 2, 1 = 50 ohm resistor
//
// The original model switches the variable resistor between two values in every iteration. That
// does not converge when neither is consistent (a load on the cathode: turning on takes away the
// gate current). The second model (FLAG_V2) has a gate junction and one more internal node:
// 2, 4 = gate series resistance
// 4, 1 = diode
// 0, 4 = junction capacitance
// Its resistor is a ThyristorSwitch, which can settle part way on.

import com.lushprojects.circuitjs1.client.Diode;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.JunctionCapacitor;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.ThyristorSwitch;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class SCRElm extends CircuitElm {
    final int anode = 0;
    final int cnode = 1;
    final int gnode = 2;
    final int inode = 3;
    final int gjnode = 4;
    final int FLAG_GATE_FIX = 1;
    final int FLAG_V2 = 2;
    // the text line has the junction capacitance
    final int FLAG_CAPACITANCE = 4;
    private static final double ON_RESISTANCE = .0105;
    static final double GATE_SERIES_RESISTANCE = 5;
    Diode diode, gateDiode;
    private final ThyristorSwitch v2switch = new ThyristorSwitch(simulator());
    private final JunctionCapacitor junction = new JunctionCapacitor(simulator());
    int dir;

    public SCRElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        setDefaults();
        setup();
    }

    @Override
    int getDefaultFlags() {
        return FLAG_GATE_FIX | FLAG_V2;
    }

    private boolean isV2() {
        return (flags & FLAG_V2) != 0;
    }

    public SCRElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        setDefaults();
        try {
            lastvac = parseDouble(st.nextToken());
            lastvag = parseDouble(st.nextToken());
            setNodeVoltageDirect(anode, 0);
            setNodeVoltageDirect(cnode, -lastvac);
            setNodeVoltageDirect(gnode, -lastvag);
            triggerI = parseDouble(st.nextToken());
            holdingI = parseDouble(st.nextToken());
            gresistance = parseDouble(st.nextToken());
            if ((f & FLAG_CAPACITANCE) != 0)
                junction.setCapacitance(parseDouble(st.nextToken()));
        } catch (Exception e) {
        }
        setup();
        double[] saved = readSavedState(st, 1);
        if (!isV2()) {
            setConducting(saved != null && saved[0] != 0);
        } else if (saved != null) {
            v2switch.setState(saved[0]);
            saved = readSavedState(st, 1);
            if (saved != null)
                junction.setVoltage(saved[0]);
        }
    }

    void setDefaults() {
        gresistance = 50;
        holdingI = .0082;
        triggerI = .01;
    }

    void setup() {
        diode = new Diode(simulator());
        diode.setupForDefaultModel();
        gateDiode = new Diode(simulator());
        gateDiode.setupForDefaultModel();
        aresistance = 1; // to avoid divide by zero
    }

    /** Another model in the running circuit: what conducts goes on conducting. */
    private void setV2(boolean v2) {
        if (v2 == isV2())
            return;
        if (v2) {
            v2switch.setState(isConducting() ? ThyristorSwitch.X_MAX : 0);
            junction.reset();
        } else {
            aresistance = 1;
            setConducting(v2switch.isOn());
        }
        flags = v2 ? (flags | FLAG_V2) : (flags & ~FLAG_V2);
        allocNodes();
    }

    public boolean nonLinear() {
        return true;
    }

    public void reset() {
        super.reset();
        diode.reset();
        gateDiode.reset();
        v2switch.setState(0);
        junction.reset();
        ia = ic = ig = 0;
        aresistance = 1;
        keepsState = false;
        lastvag = lastvac = curcount_a = curcount_c = curcount_g = 0;
    }

    int getDumpType() {
        return 177;
    }

    @Override
    protected int getDumpFlags() {
        int f = super.getDumpFlags();
        return junction.getCapacitance() > 0 ? f | FLAG_CAPACITANCE : f & ~FLAG_CAPACITANCE;
    }

    public String dump() {
        flags = getDumpFlags();
        String line = dumpValues(super.dump(), (getNodeVoltage(anode) - getNodeVoltage(cnode)),
                (getNodeVoltage(anode) - getNodeVoltage(gnode)), triggerI, holdingI, gresistance);
        if (junction.getCapacitance() > 0)
            line = dumpValues(line, junction.getCapacitance());
        if (isV2())
            return dumpSwitchState(line, v2switch, junction);
        return isConducting() ? dumpValues(line, 1) : line;
    }

    /**
     * [SP_ELC_02_06] Adds what the second model of an SCR or a triac keeps between steps: the state
     * of its switch and, with a junction capacitance, the voltage across it.
     */
    static String dumpSwitchState(String line, ThyristorSwitch v2switch, JunctionCapacitor junction) {
        if (junction.getCapacitance() > 0 && !Double.isNaN(junction.getVoltage()))
            return dumpValues(line, v2switch.getState(), junction.getVoltage());
        return v2switch.getState() > 0 ? dumpValues(line, v2switch.getState()) : line;
    }

    /**
     * [SP_ELC_02_06] Loaded while it conducted. The first step after a load has no currents and no
     * voltages to judge by, so it keeps the state.
     */
    private boolean keepsState;

    private boolean isConducting() {
        return aresistance == ON_RESISTANCE;
    }

    private void setConducting(boolean on) {
        keepsState = on;
        if (on)
            aresistance = ON_RESISTANCE;
    }

    @Override
    public void stepFinished() {
        keepsState = false;
        if (isV2()) {
            v2switch.stepFinished();
            junction.stepFinished(getJunctionVoltage());
        }
    }

    private double getJunctionVoltage() {
        return getNodeVoltage(anode) - getNodeVoltage(gjnode);
    }

    // that of the last finished step; the latch reads the currents, which are computed with it
    private double startResistance = 1;

    @Override
    public void startIteration() {
        if (isV2()) {
            v2switch.startIteration();
            aresistance = v2switch.getResistance();
        }
        startResistance = aresistance;
    }

    @Override
    public void stepFailed() {
        v2switch.startIteration();
        aresistance = startResistance;
        calculateCurrent();
    }

    double ia, ic, ig, curcount_a, curcount_c, curcount_g;
    double lastvac, lastvag;
    double gresistance, triggerI, holdingI;

    final int hs = 8;
    Polygon poly;
    Point cathode[], gate[];

    boolean applyGateFix() {
        return (flags & FLAG_GATE_FIX) != 0;
    }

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

            // If gate-fix is enabled, dn follows the drawn line; the stored end keeps the side of
            // the gate. Otherwise, keep light-touch behavior
            if (applyGateFix()) {
                geom().setDrawnEnd(getX2(), getY());
            } else {
                geom().getPoint2().y = geom().getPoint1().y;
            }
        } else {
            dir = sign(dy) * sign(dx);
            if (applyGateFix()) {
                geom().setDrawnEnd(getX(), getY2());
            } else {
                geom().getPoint2().x = geom().getPoint1().x;
            }
        }
        if (dir == 0)
            dir = 1;
        calcLeads(16);
        cathode = newPointArray(2);
        Point pa[] = newPointArray(2);
        interpPoint2(geom().getLead1(), geom().getLead2(), pa[0], pa[1], 0, hs);
        interpPoint2(geom().getLead1(), geom().getLead2(), cathode[0], cathode[1], 1, hs);
        poly = createPolygon(pa[0], pa[1], geom().getLead2());

        gate = newPointArray(2);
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
        gate[1].x = snapPin(gate[1].x, geom().getPoint2().x, grid);
        gate[1].y = snapPin(gate[1].y, geom().getPoint2().y, grid);
    }

    /**
     * [SP_AGA_03_13] the pin letters of a vertical SCR drawn downwards, transient: only while
     * highlighted
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (highlighted && geom().getPoint1().x == geom().getPoint2().x
                && geom().getPoint2().y > geom().getPoint1().y) {
            Font f = unitsFont();
            int ds = sign(getDx());
            out.add(new TextPlacement("C", f, geom().getLead2().x + ((ds < 0) ? 5 : -15), geom().getLead2().y + 12).transientText(true));
            out.add(new TextPlacement("A", f, geom().getLead1().x + 5, geom().getLead1().y - 4).transientText(true)); // x+6 if ds=1, -12 if -1
            out.add(new TextPlacement("G", f, gate[0].x, gate[0].y + 12).transientText(true));
        }
    }

    public void draw(Graphics g) {
        setBbox(geom().getPoint1(), geom().getPoint2(), hs);
        adjustBbox(gate[0], gate[1]);

        double v1 = getNodeVoltage(anode);
        double v2 = getNodeVoltage(cnode);

        draw2Leads(g);

        // draw arrow thingy
        setVoltageColor(g, v1);
        setPowerColor(g, true);
        g.fillPolygon(poly);

        setVoltageColor(g, getNodeVoltage(gnode));
        drawThickLine(g, geom().getLead2(), gate[0]);
        drawThickLine(g, gate[0], gate[1]);

        // draw thing arrow is pointing to
        setVoltageColor(g, v2);
        setPowerColor(g, true);
        drawThickLine(g, cathode[0], cathode[1]);

        curcount_a = updateDotCount(ia, curcount_a);
        curcount_c = updateDotCount(ic, curcount_c);
        curcount_g = updateDotCount(ig, curcount_g);
        if (circuitEditor().dragElm != this) {
            drawDots(g, geom().getPoint1(), geom().getLead2(), curcount_a);
            drawDots(g, geom().getPoint2(), geom().getLead2(), curcount_c);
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

    /** [SP_SCP_02_06] The voltage from anode to cathode with {@link #getCurrent()}. */
    @Override
    public boolean canViewInScope() {
        return true;
    }

    /** The current of the anode. */
    public double getCurrent() {
        return ia;
    }

    public double getCurrentIntoNode(int n) {
        if (n == anode)
            return -ia;
        if (n == cnode)
            return -ic;
        return -ig;
    }

    public Point getPost(int n) {
        return (n == 0) ? geom().getPoint1() : (n == 1) ? geom().getPoint2() : gate[1];
    }

    // ...
    // if point1 and point2 are in line, then we don't know which way the gate
    // is pointed and flip won't work. fix this

    public int getPostCount() {
        return 3;
    }

    public int getInternalNodeCount() {
        return isV2() ? 2 : 1;
    }

    public double getPower() {
        return (getNodeVoltage(anode) - getNodeVoltage(gnode)) * ia
                + (getNodeVoltage(cnode) - getNodeVoltage(gnode)) * ic;
    }

    double aresistance;

    public void stamp() {
        simulator().stampNonLinear(getNode(anode));
        simulator().stampNonLinear(getNode(cnode));
        simulator().stampNonLinear(getNode(gnode));
        simulator().stampNonLinear(getNode(inode));
        simulator().stampResistor(getNode(gnode), getNode(cnode), gresistance);
        diode.stamp(getNode(inode), getNode(cnode));
        if (isV2()) {
            simulator().stampResistor(getNode(gnode), getNode(gjnode), GATE_SERIES_RESISTANCE);
            gateDiode.stamp(getNode(gjnode), getNode(cnode));
            junction.stamp(getNode(anode), getNode(gjnode));
        }
    }

    private void doStepV2() {
        double vd = getNodeVoltage(inode) - getNodeVoltage(cnode);
        double vgd = getNodeVoltage(gjnode) - getNodeVoltage(cnode);
        diode.doStep(vd);
        gateDiode.doStep(vgd);
        junction.doStep(getNode(anode), getNode(gjnode), getJunctionVoltage());
        // the current of the junction capacitance triggers it as the gate current does
        double icap = junction.getCurrent();
        v2switch.doStep((ig + icap) / triggerI + (ia - icap) / holdingI,
                diode.isSettled(vd) && gateDiode.isSettled(vgd));
        aresistance = v2switch.getResistance();
        simulator().stampResistor(getNode(anode), getNode(inode), aresistance);
    }

    public void doStep() {
        if (isV2()) {
            doStepV2();
            return;
        }
        double vac = getNodeVoltage(anode) - getNodeVoltage(cnode); // typically negative
        double vag = getNodeVoltage(anode) - getNodeVoltage(gnode); // typically positive
        if (Math.abs(vac - lastvac) > .01 ||
                Math.abs(vag - lastvag) > .01)
            simulator().converged = false;
        lastvac = vac;
        lastvag = vag;
        diode.doStep(getNodeVoltage(inode) - getNodeVoltage(cnode));
        double trig = triggerI;
        double hold = holdingI;
        if (!Double.isFinite(trig) || trig <= 0) {
            simulator().converged = false;
            trig = 1e-12;
        }
        if (!Double.isFinite(hold) || hold <= 0) {
            simulator().converged = false;
            hold = 1e-12;
        }

        double icmult = 1 / trig;
        double iamult = 1 / hold - icmult;
        // System.out.println(icmult + " " + iamult);
        aresistance = keepsState || -icmult * ic + ia * iamult > 1 ? ON_RESISTANCE : 10e5;
        // System.out.println(vac + " " + vag + " " + sim.converged + " " + ic + " " +
        // ia + " " + aresistance + " " + getNodeVoltage(inode) + " " +
        // getNodeVoltage(gnode) + " " + getNodeVoltage(anode));
        simulator().stampResistor(getNode(anode), getNode(inode), aresistance);
    }

    public void getInfo(String arr[]) {
        arr[0] = "SCR";
        double vac = getNodeVoltage(anode) - getNodeVoltage(cnode);
        double vag = getNodeVoltage(anode) - getNodeVoltage(gnode);
        double vgc = getNodeVoltage(gnode) - getNodeVoltage(cnode);
        arr[1] = "Ia = " + getCurrentText(ia);
        arr[2] = "Ig = " + getCurrentText(ig);
        arr[3] = "Vac = " + getVoltageText(vac);
        arr[4] = "Vag = " + getVoltageText(vag);
        arr[5] = "Vgc = " + getVoltageText(vgc);
        arr[6] = "P = " + getUnitText(getPower(), "W");
    }

    void calculateCurrent() {
        double gr = gresistance;
        if (!Double.isFinite(gr) || gr == 0) {
            simulator().converged = false;
            gr = (gr < 0) ? -1e-12 : 1e-12;
        }
        double ar = aresistance;
        if (!Double.isFinite(ar) || ar == 0) {
            simulator().converged = false;
            ar = (ar < 0) ? -1e-12 : 1e-12;
        }
        ig = (getNodeVoltage(gnode) - getNodeVoltage(cnode)) / gr;
        ia = (getNodeVoltage(anode) - getNodeVoltage(inode)) / ar;
        if (isV2()) {
            ig += (getNodeVoltage(gnode) - getNodeVoltage(gjnode)) / GATE_SERIES_RESISTANCE;
            junction.calculateCurrent(getJunctionVoltage());
            ia += junction.getCurrent();
        }
        ic = -ig - ia;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Trigger Current (A)", triggerI, 0, 0);
        if (n == 1)
            return new EditInfo("Holding Current (A)", holdingI, 0, 0);
        if (n == 2)
            return new EditInfo("Gate Resistance (ohms)", gresistance, 0, 0);
        if (n == 3)
            return EditInfo.createCheckbox("V2 Model", isV2());
        if (n == 4 && isV2())
            return new EditInfo("Junction Capacitance (F)", junction.getCapacitance(), 0, 0);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value > 0)
            triggerI = ei.value;
        if (n == 1 && ei.value > 0)
            holdingI = ei.value;
        if (n == 2 && ei.value > 0)
            gresistance = ei.value;
        if (n == 3) {
            setV2(ei.checkbox.getState());
            ei.newDialog = true;
        }
        if (n == 4)
            junction.setCapacitance(ei.value);
    }

    // if point1 and point2 are in line, then we don't know which way the gate
    // is pointed and flip won't work. fix this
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
    public void setCircuitDocument(com.lushprojects.circuitjs1.client.CircuitDocument circuitDocument) {
        super.setCircuitDocument(circuitDocument);
        diode.setSimulator(circuitDocument.simulator);
        gateDiode.setSimulator(circuitDocument.simulator);
        v2switch.setSimulator(circuitDocument.simulator);
        junction.setSimulator(circuitDocument.simulator);
    }

    @Override
    public void applyJsonFlags(int jsonFlags) {
        setV2((jsonFlags & FLAG_V2) != 0);
        super.applyJsonFlags(jsonFlags);
    }

    @Override
    public String getJsonTypeName() {
        return "SCR";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("trigger_current", getJsonUnitText(triggerI, "A"));
        props.put("holding_current", getJsonUnitText(holdingI, "A"));
        props.put("gate_resistance", getJsonUnitText(gresistance, "Ohm"));
        props.put("v2_model", isV2());
        if (isV2() || junction.getCapacitance() > 0)
            props.put("junction_capacitance", getJsonUnitText(junction.getCapacitance(), "F"));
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
        v = getJsonDouble(properties, "gate_resistance", gresistance);
        if (v > 0)
            gresistance = v;
        setV2(getJsonBoolean(properties, "v2_model", isV2()));
        junction.setCapacitance(getJsonDouble(properties, "junction_capacitance", junction.getCapacitance()));
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "anode", "cathode", "gate" };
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
        // Export SCR state
        if (Double.isFinite(lastvac)) {
            state.put("lastvac", lastvac);
        }
        if (Double.isFinite(lastvag)) {
            state.put("lastvag", lastvag);
        }
        if (isV2()) {
            putSwitchState(state, v2switch, junction);
        } else if (Double.isFinite(aresistance)) {
            state.put("aresistance", aresistance);
        }
        return state;
    }

    static void putSwitchState(java.util.Map<String, Object> state, ThyristorSwitch v2switch,
            JunctionCapacitor junction) {
        state.put("switch_state", v2switch.getState());
        if (junction.getCapacitance() > 0 && !Double.isNaN(junction.getVoltage()))
            state.put("junction_voltage", junction.getVoltage());
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state != null) {
            lastvac = getJsonDouble(state, "lastvac", 0);
            lastvag = getJsonDouble(state, "lastvag", 0);
            if (isV2()) {
                v2switch.setState(getJsonDouble(state, "switch_state", 0));
                junction.setVoltage(getJsonDouble(state, "junction_voltage", Double.NaN));
            } else {
                aresistance = getJsonDouble(state, "aresistance", 1);
                setConducting(isConducting());
            }
        }
    }
}
