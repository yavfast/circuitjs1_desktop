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

import com.lushprojects.circuitjs1.client.DiodeModel;
import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.lushprojects.circuitjs1.client.Diode;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public class JfetElm extends MosfetElm {
    /** Not {@link #FLAG_FLIP}: older versions set that one in files, but drew the JFET unflipped. */
    static final int FLAG_JFET_FLIP = 128;

    // Gate-Source diode (p-n junction)
    Diode diodeGS;
    // Gate-Drain diode (p-n junction)
    Diode diodeGD;
    double gateCurrentGS, gateCurrentGD;
    /** The line has the saturation current of the gate junctions behind the values of the MOSFET. */
    private static final int FLAG_GATE_JUNCTION = 512;
    /** Above this it is no junction any more. */
    private static final double MAX_GATE_SATURATION_CURRENT = 1e-3;
    /** [SP_ETR_02_03] Saturation current of the gate junctions, A; 0: they are default diodes. No initializer: set by the constructor of the base class. */
    private double gateSaturationCurrent;

    JfetElm(CircuitDocument circuitDocument, int xx, int yy, boolean pnpflag) {
        super(circuitDocument, xx, yy, pnpflag);
        noDiagonal = true;
        diodeGS = new Diode(simulator());
        diodeGD = new Diode(simulator());
        setupGateJunctions();
    }

    public JfetElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        noDiagonal = true;
        diodeGS = new Diode(simulator());
        diodeGD = new Diode(simulator());
        setupGateJunctions();
    }

    private DiodeModel getGateModel() {
        if (gateSaturationCurrent <= 0)
            return DiodeModel.getDefaultModel();
        // an ideal junction
        return DiodeModel.createDetached("gate", 0, gateSaturationCurrent, 0, 1, 0, 0);
    }

    private void setupGateJunctions() {
        DiodeModel model = getGateModel();
        diodeGS.setup(model);
        diodeGD.setup(model);
    }

    /** A value no junction can have changes nothing. */
    private void setGateSaturationCurrent(double value) {
        if (!isGateSaturationCurrent(value))
            return;
        gateSaturationCurrent = value;
        noteGateJunction();
        setupGateJunctions();
    }

    private static boolean isGateSaturationCurrent(double value) {
        return value >= 0 && value <= MAX_GATE_SATURATION_CURRENT;
    }

    private void noteGateJunction() {
        flags = gateSaturationCurrent > 0 ? flags | FLAG_GATE_JUNCTION : flags & ~FLAG_GATE_JUNCTION;
    }

    @Override
    public void applyJsonFlags(int savedFlags) {
        super.applyJsonFlags(savedFlags);
        noteGateJunction();
    }

    @Override
    void readGateJunction(int f, StringTokenizer st) {
        if ((f & FLAG_GATE_JUNCTION) == 0)
            return;
        double value = parseDouble(st.nextToken());
        gateSaturationCurrent = isGateSaturationCurrent(value) ? value : 0;
    }

    @Override
    String dumpGateJunction(String line) {
        return (flags & FLAG_GATE_JUNCTION) != 0 ? dumpValues(line, gateSaturationCurrent) : line;
    }

    /** A JFET has neither a digital symbol nor a bulk: its flags say nothing of the MOSFETs, nor theirs of it. */
    @Override
    boolean sharesSymbolFlags() {
        return false;
    }

    public void reset() {
        super.reset();
        diodeGS.reset();
        diodeGD.reset();
        gateCurrentGS = gateCurrentGD = 0;
    }

    Polygon gatePoly;
    Polygon arrowPoly;
    Point gatePt;
    double curcountgs, curcountgd, curcounts, curcountd;

    private Point[] j_src, j_drn, raPoints;
    private Point tmpArrowPoint;

    /**
     * [SP_AGA_03_13] A JFET draws no text: draw() does not call {@link MosfetElm#draw}, so the
     * MOSFET's threshold text and pin letters are not inherited.
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
    }

    public void draw(Graphics g) {
        setBbox(geom().getPoint1(), geom().getPoint2(), hs);
        setVoltageColor(g, getNodeVoltage(1));
        drawThickLine(g, src[0], src[1]);
        drawThickLine(g, src[1], src[2]);
        setVoltageColor(g, getNodeVoltage(2));
        drawThickLine(g, drn[0], drn[1]);
        drawThickLine(g, drn[1], drn[2]);
        setVoltageColor(g, getNodeVoltage(0));
        drawThickLine(g, geom().getPoint1(), gatePt);
        g.fillPolygon(arrowPoly);
        setPowerColor(g, true);
        g.fillPolygon(gatePoly);

        // lead currents as getCurrentIntoNode: into the source lead -(Igs + ids) (drawn from
        // src[0] inwards), into the drain lead ids - Igd (drawn with -curcountd from drn[0] inwards)
        curcountd = updateDotCount(gateCurrentGD + getChargeCurrentIntoNode(2) - ids, curcountd);
        curcountgs = updateDotCount(gateCurrentGS + getChargeCurrentIntoNode(1), curcountgs);
        curcountgd = updateDotCount(gateCurrentGD + getChargeCurrentIntoNode(2), curcountgd);
        curcounts = updateDotCount(-gateCurrentGS - getChargeCurrentIntoNode(1) - ids, curcounts);
        if (curcountd != 0 || curcounts != 0) {
            drawDots(g, src[0], src[1], curcounts);
            drawDots(g, src[1], src[2], addCurCount(curcounts, 8));
            drawDots(g, drn[0], drn[1], -curcountd);
            drawDots(g, drn[1], drn[2], -addCurCount(curcountd, 8));
            drawDots(g, geom().getPoint1(), gatePt, curcountgs + curcountgd);
        }
        drawPosts(g);
    }

    public double getCurrentIntoNode(int n) {
        double charge = getChargeCurrentIntoNode(n);
        double totalGateCurrent = gateCurrentGS + gateCurrentGD;
        if (n == 0)
            return -totalGateCurrent + charge;
        if (n == 1)
            return gateCurrentGS + ids + charge; // Source: channel current + GS diode
        return -ids + gateCurrentGD + charge; // Drain: channel current + GD diode
    }

    public void setPoints() {
        super.setPoints();

        double dn = getDn();
        int dsign = getDsign();

        // find the coordinates of the various points we need to draw
        // the JFET.
        int hs2 = hasFlag(FLAG_JFET_FLIP) ? -hs * dsign : hs * dsign;
        if (j_src == null)
            j_src = newPointArray(3);
        if (j_drn == null)
            j_drn = newPointArray(3);
        src = j_src;
        drn = j_drn;
        interpPoint2(geom().getPoint1(), geom().getPoint2(), src[0], drn[0], 1, -hs2);
        interpPoint2(geom().getPoint1(), geom().getPoint2(), src[1], drn[1], 1, -hs2 / 2);
        interpPoint2(geom().getPoint1(), geom().getPoint2(), src[2], drn[2], 1 - 10 / dn, -hs2 / 2);

        if (gatePt == null)
            gatePt = new Point();
        interpPoint(geom().getPoint1(), geom().getPoint2(), gatePt, 1 - 14 / dn);

        if (raPoints == null)
            raPoints = newPointArray(4);
        interpPoint2(geom().getPoint1(), geom().getPoint2(), raPoints[0], raPoints[1], 1 - 13 / dn, hs);
        interpPoint2(geom().getPoint1(), geom().getPoint2(), raPoints[2], raPoints[3], 1 - 10 / dn, hs);
        gatePoly = createPolygon(raPoints[0], raPoints[1], raPoints[3], raPoints[2]);
        if (pnp == -1) {
            if (tmpArrowPoint == null)
                tmpArrowPoint = new Point();
            interpPoint(gatePt, geom().getPoint1(), tmpArrowPoint, 18 / dn);
            arrowPoly = calcArrow(gatePt, tmpArrowPoint, 8, 3);
        } else
            arrowPoly = calcArrow(geom().getPoint1(), gatePt, 8, 3);
    }

    public void stamp() {
        super.stamp();
        // JFET has two gate p-n junctions: Gate-Source and Gate-Drain
        // For n-JFET (pnp=1): diodes conduct when gate is positive relative to S or D
        // - Diode GS: anode=gate(0), cathode=source(1)
        // - Diode GD: anode=gate(0), cathode=drain(2)
        // For p-JFET (pnp=-1): diodes conduct when gate is negative relative to S or D
        // - Diode GS: anode=source(1), cathode=gate(0)
        // - Diode GD: anode=drain(2), cathode=gate(0)
        if (pnp == 1) {
            // n-JFET: gate positive conducts
            diodeGS.stamp(getNode(0), getNode(1));
            diodeGD.stamp(getNode(0), getNode(2));
        } else {
            // p-JFET: gate negative conducts (source/drain positive)
            diodeGS.stamp(getNode(1), getNode(0));
            diodeGD.stamp(getNode(2), getNode(0));
        }
    }

    public void doStep() {
        super.doStep();
        // Calculate gate-source and gate-drain voltages
        // For n-JFET: positive Vgs means forward bias
        // For p-JFET: negative Vgs means forward bias (multiply by pnp to normalize)
        double vgs = getNodeVoltage(0) - getNodeVoltage(1); // Gate - Source voltage
        double vgd = getNodeVoltage(0) - getNodeVoltage(2); // Gate - Drain voltage

        // Diode models expect positive voltage for forward bias
        // n-JFET (pnp=1): forward bias when Vg > Vs, so use vgs directly
        // p-JFET (pnp=-1): forward bias when Vg < Vs, so negate: -(vgs) = Vs - Vg
        diodeGS.doStep(pnp * vgs);
        diodeGD.doStep(pnp * vgd);
    }

    // the gate junction currents feed getCurrentIntoNode (pin currents, drain current, dots);
    // they were never computed, so a conducting gate junction reported no current
    @Override
    public void stepFinished() {
        super.stepFinished();
        calculateCurrent();
    }

    void calculateCurrent() {
        double vgs = getNodeVoltage(0) - getNodeVoltage(1);
        double vgd = getNodeVoltage(0) - getNodeVoltage(2);
        // Calculate diode currents (positive = current into gate)
        // For n-JFET: current flows into gate when forward biased
        // For p-JFET: current flows out of gate when forward biased, so multiply by pnp
        gateCurrentGS = pnp * diodeGS.calculateCurrent(pnp * vgs);
        gateCurrentGD = pnp * diodeGD.calculateCurrent(pnp * vgd);
    }

    boolean showBulk() {
        return false;
    }

    @Override
    int getFlipFlag() {
        return FLAG_JFET_FLIP;
    }

    int getDumpType() {
        return 'j';
    }

    // these values are taken from Hayes+Horowitz p155
    double getDefaultThreshold() {
        return -4;
    }

    double getDefaultBeta() {
        return .00125;
    }

    double getBackwardCompatibilityBeta() {
        return getDefaultBeta();
    }

    public void getInfo(String arr[]) {
        getFetInfo(arr, "JFET");
    }

    public EditInfo getEditInfo(int n) {
        if (n == GATE_JUNCTION_ROW)
            return new EditInfo("Gate Saturation Current (A) (0 = default diode)", gateSaturationCurrent, 0, 0, "A");
        // the options of a MOSFET stand between
        if (n < 2 || n > 5)
            return super.getEditInfo(n);
        return null;
    }

    /** The row after those of a MOSFET. */
    private static final int GATE_JUNCTION_ROW = 9;

    @Override
    public void setEditValue(int n, EditInfo ei) {
        if (n == GATE_JUNCTION_ROW)
            setGateSaturationCurrent(ei.value);
        else
            super.setEditValue(n, ei);
    }

    public boolean getConnection(int n1, int n2) {
        return true;
    }

    @Override
    public String getScopeText(int v) {
        return Locale.LS(((pnp == -1) ? "p-" : "n-") + "JFET");
    }

    @Override
    public void setCircuitDocument(com.lushprojects.circuitjs1.client.CircuitDocument circuitDocument) {
        super.setCircuitDocument(circuitDocument);
        diodeGS.setSimulator(circuitDocument.simulator);
        diodeGD.setSimulator(circuitDocument.simulator);
    }

    @Override
    public String getJsonTypeName() {
        return pnp == 1 ? "NJFET" : "PJFET";
    }

    @Override
    public String getIdPrefix() {
        return "M";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = new java.util.LinkedHashMap<>();
        props.put("threshold_voltage", getJsonUnitText(Math.abs(vt), "V"));
        props.put("beta", beta);
        putDynamicProperties(props);
        if (gateSaturationCurrent > 0)
            props.put(GATE_JUNCTION_KEY, getJsonUnitText(gateSaturationCurrent, "A"));
        return props;
    }

    private static final String GATE_JUNCTION_KEY = "gate_saturation_current";

    // [SP_AGA_03_03] JFET exports its own key set, without the MOSFET option keys
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = putDynamicDefaults(new java.util.LinkedHashMap<>());
        props.put(GATE_JUNCTION_KEY, getJsonUnitText(0, "A"));
        return props;
    }

    // [SP_AGA_DEC_08] as MosfetElm: post 1 is the source of an n-channel and the drain of a
    // p-channel JFET (the channel is symmetric; getFetInfo and the solver take post 2 as the
    // source of a p-channel device)
    @Override
    public String[] getJsonPinNames() {
        return pnp == -1 ? new String[] { "gate", "drain", "source" } : new String[] { "gate", "source", "drain" };
    }

    @Override
    public Point getJsonEndPoint() {
        // For JFET, point2 is not at any pin - it's a reference point
        // for calculating source and drain positions
        return new Point(getX2(), getY2());
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        // Note: Don't call super here as JFET has different property handling than
        // MOSFET
        // Parse threshold voltage
        vt = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
                getJsonString(props, "threshold_voltage", "4 V"));
        // Make negative for JFET
        vt = -Math.abs(vt);

        // Parse beta
        beta = getJsonDouble(props, "beta", getDefaultBeta());
        applyDynamicProperties(props);
        setGateSaturationCurrent(getJsonDouble(props, GATE_JUNCTION_KEY, 0));
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("gateCurrentGS", gateCurrentGS);
        state.put("gateCurrentGD", gateCurrentGD);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state.containsKey("gateCurrentGS"))
            gateCurrentGS = ((Number) state.get("gateCurrentGS")).doubleValue();
        if (state.containsKey("gateCurrentGD"))
            gateCurrentGD = ((Number) state.get("gateCurrentGD")).doubleValue();
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.line(sheet.name("J"), sheet.net(pnp == 1 ? 2 : 1), sheet.net(0), sheet.net(pnp == 1 ? 1 : 2),
                sheet.file.model("J", pnp == 1 ? "njf" : "pjf", pnp == 1 ? "NJF" : "PJF",
                        "IS=1e-20 VTO=" + SpiceSheet.value(vt) + " BETA=" + SpiceSheet.value(beta / 2)
                                + (lambda > 0 ? " LAMBDA=" + SpiceSheet.value(lambda) : "")));
        for (int post = 1; post != 3; post++) {
            sheet.diode(sheet.net(pnp == 1 ? 0 : post), sheet.net(pnp == 1 ? post : 0),
                    DiodeElm.getSpiceModel(getGateModel(), null));
        }
        writeSpiceGate(sheet);
        return true;
    }
}
