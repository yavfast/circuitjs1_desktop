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

import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class TransformerElm extends CircuitElm {
    double inductance, ratio, couplingCoef;
    double primaryResistance, secondaryResistance;
    /** [SP_EMG_02_05] the magnetizing current, seen from the primary, that halves the inductance of the core; 0: none */
    private double saturationCurrent;
    Point ptEnds[], ptCoil[], ptCore[];
    double current[], curcount[];
    Point dots[];
    int width, polarity, flip;
    // direction sign of the rendered winding axis, set by setPoints(); the geometry's own
    // dsign follows the diagonal handle corner (x2, y2) and differs when the box is flipped
    int axisDsign = 1;
    public static final int FLAG_REVERSE = 4;
    public static final int FLAG_VERTICAL = 8;
    public static final int FLAG_FLIP = 16;

    public TransformerElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        inductance = 4;
        ratio = polarity = 1;
        width = 32;
        noDiagonal = true;
        couplingCoef = .99;
        primaryResistance = 0.1;
        secondaryResistance = 0.1;
        current = new double[2];
        curcount = new double[2];
    }

    /** The size comes from the end points alone. */
    private void takeSize(int xa, int ya, int xb, int yb) {
        if (hasFlag(FLAG_VERTICAL))
            width = -max(32, abs(xb - xa));
        else
            width = max(32, abs(yb - ya));

        // If the saved endpoints are axis-aligned (no diagonal), synthesize the
        // diagonal corner used by resize handles from the spacing.
        if (hasFlag(FLAG_VERTICAL)) {
            if (getX2() == getX())
                setEndpoints(getX(), getY(), getX() + abs(width), getY2());
        } else {
            if (getY2() == getY())
                setEndpoints(getX(), getY(), getX2(), getY() + abs(width));
        }
    }

    @Override
    void takePlace(int x, int y, int x2, int y2) {
        setEndpoints(x, y, x2, y2);
        takeSize(x, y, x2, y2);
        setPoints();
    }

    // ... constructor 2 ...
    public TransformerElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        takeSize(xa, ya, xb, yb);

        inductance = parseDouble(st.nextToken());
        ratio = parseDouble(st.nextToken());
        current = new double[2];
        curcount = new double[2];
        current[0] = parseDouble(st.nextToken());
        current[1] = parseDouble(st.nextToken());
        // the coupling coefficient is optional in legacy lines (the original reader caught its
        // absence; eb72ca5 lost that and dropped such a transformer on load)
        couplingCoef = .99;
        if (hasMoreValues(st))
            couplingCoef = parseDouble(st.nextToken(), .99);
        primaryResistance = 0.1;
        secondaryResistance = 0.1;
        if (hasMoreValues(st)) {
            primaryResistance = parseDouble(st.nextToken(), primaryResistance);
        }
        if (hasMoreValues(st)) {
            secondaryResistance = parseDouble(st.nextToken(), secondaryResistance);
        }
        coilMemory.read(st, 2);
        if (hasMoreValues(st))
            saturationCurrent = SaturableCore.readLimit(parseDouble(st.nextToken(), 0));
        noDiagonal = true;
        polarity = (hasFlag(FLAG_REVERSE)) ? -1 : 1;
    }

    @Override
    public int getInternalNodeCount() {
        // One internal node per winding to model series winding resistance.
        return 2;
    }

    @Override
    public String getIdPrefix() {
        return "T";
    }

    // the end is the corner of the resize box, not a point on the drawing axis
    @Override
    public boolean isAxisBound() {
        return false;
    }

    @Override
    public boolean isFixedSizeOnCreate() {
        return false;
    }

    @Override
    public int getNumHandles() {
        return 4;
    }

    // ... handle points ...
    @Override
    public Point getHandlePoint(int n) {
        // Handles are the 4 rectangle corners. The underlying data for this element
        // stores (x,y) and (x2,y2) as diagonal corners (used for length + spacing).
        if (hasFlag(FLAG_VERTICAL)) {
            switch (n) {
                case 0:
                    return new Point(getX(), getY());
                case 1:
                    return new Point(getX(), getY2());
                case 2:
                    return new Point(getX2(), getY2());
                case 3:
                    return new Point(getX2(), getY());
                default:
                    return super.getHandlePoint(n);
            }
        }

        switch (n) {
            case 0:
                return new Point(getX(), getY());
            case 1:
                return new Point(getX2(), getY());
            case 2:
                return new Point(getX2(), getY2());
            case 3:
                return new Point(getX(), getY2());
            default:
                return super.getHandlePoint(n);
        }
    }

    public void drag(int xx, int yy) {
        int sx = circuitEditor().snapGrid(xx);
        int sy = circuitEditor().snapGrid(yy);

        // Keep the end point diagonal:
        // - major axis chooses orientation
        // - minor axis controls winding spacing (width)
        if (abs(sx - getX()) > abs(sy - getY())) {
            flags &= ~FLAG_VERTICAL;
        } else {
            flags |= FLAG_VERTICAL;
        }

        if (hasFlag(FLAG_VERTICAL))
            width = -max(32, abs(sx - getX()));
        else
            width = max(32, abs(sy - getY()));

        setEndpoints(getX(), getY(), sx, sy);
        setPoints();
    }

    @Override
    public void movePoint(int n, int dx, int dy) {
        // 4-corner resizing with minimum nominal size. Do not change orientation.
        int minLen = 32;
        int minWidth = 32;

        Point moved = getHandlePoint(n);
        if (moved == null) {
            return;
        }

        int opp;
        switch (n) {
            case 0:
                opp = 2;
                break;
            case 1:
                opp = 3;
                break;
            case 2:
                opp = 0;
                break;
            case 3:
                opp = 1;
                break;
            default:
                super.movePoint(n, dx, dy);
                return;
        }

        Point fixed = getHandlePoint(opp);
        if (fixed == null) {
            return;
        }

        int mx = circuitEditor().snapGrid(moved.x + dx);
        int my = circuitEditor().snapGrid(moved.y + dy);
        int fx = fixed.x;
        int fy = fixed.y;

        if (hasFlag(FLAG_VERTICAL)) {
            // Keep rectangle ordered: x <= x2, y <= y2
            if (n == 0 || n == 1) {
                if (fx - mx < minWidth)
                    mx = fx - minWidth;
            } else {
                if (mx - fx < minWidth)
                    mx = fx + minWidth;
            }
            if (n == 0 || n == 3) {
                if (fy - my < minLen)
                    my = fy - minLen;
            } else {
                if (my - fy < minLen)
                    my = fy + minLen;
            }

            int nx1 = (n == 0 || n == 1) ? mx : fx;
            int nx2 = (n == 0 || n == 1) ? fx : mx;
            int ny1 = (n == 0 || n == 3) ? my : fy;
            int ny2 = (n == 0 || n == 3) ? fy : my;

            width = -max(minWidth, abs(nx2 - nx1));
            setEndpoints(nx1, ny1, nx2, ny2);
        } else {
            // Horizontal
            if (n == 0 || n == 3) {
                if (fx - mx < minLen)
                    mx = fx - minLen;
            } else {
                if (mx - fx < minLen)
                    mx = fx + minLen;
            }
            if (n == 0 || n == 1) {
                if (fy - my < minWidth)
                    my = fy - minWidth;
            } else {
                if (my - fy < minWidth)
                    my = fy + minWidth;
            }

            int nx1 = (n == 0 || n == 3) ? mx : fx;
            int nx2 = (n == 0 || n == 3) ? fx : mx;
            int ny1 = (n == 0 || n == 1) ? my : fy;
            int ny2 = (n == 0 || n == 1) ? fy : my;

            width = max(minWidth, abs(ny2 - ny1));
            setEndpoints(nx1, ny1, nx2, ny2);
        }

        setPoints();
    }

    int getDumpType() {
        return 'T';
    }

    public String dump() {
        String line = dumpValues(super.dump(), inductance, ratio, current[0], current[1], couplingCoef,
                primaryResistance, secondaryResistance);
        double[] last = lastVoltages();
        // the voltages of the windings hold their places before the value that older files do not have
        if (saturationCurrent > 0) {
            boolean known = isTrapezoidal() && CoilMemory.areKnown(last);
            return dumpValues(line, known ? last[0] : 0, known ? last[1] : 0, saturationCurrent);
        }
        return isTrapezoidal() && CoilMemory.areKnown(last) ? line + CoilMemory.dump(last) : line;
    }

    private final CoilMemory coilMemory = new CoilMemory();

    private double[] lastVoltages() {
        return coilMemory.orElse(new double[] {
                getNodeVoltage(4) - getNodeVoltage(2), getNodeVoltage(5) - getNodeVoltage(3) });
    }

    @Override
    public void stepFinished() {
        coilMemory.stepFinished();
    }

    @Override
    public void stepFailed() {
        coilMemory.stepFailed(current);
    }

    boolean isTrapezoidal() {
        return (flags & Inductor.FLAG_BACK_EULER) == 0;
    }

    /** [SP_AGA_03_13] the winding turns ("1T", "nT") outside each coil, away from the core */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (ptCoil == null || ptCore == null)
            return;
        Font f = unitsFont();
        int i;
        double coreCx = 0, coreCy = 0;
        for (i = 0; i != 4; i++) {
            coreCx += ptCore[i].x;
            coreCy += ptCore[i].y;
        }
        coreCx /= 4;
        coreCy /= 4;
        String[] turnsLabels = new String[] { "1T", shortFormat(Math.abs(ratio)) + "T" };
        for (i = 0; i != 2; i++) {
            Point a = ptCoil[i];
            Point b = ptCoil[i + 2];
            double mx = (a.x + b.x) / 2.0;
            double my = (a.y + b.y) / 2.0;
            double dxl = b.x - a.x;
            double dyl = b.y - a.y;
            double len = Math.sqrt(dxl * dxl + dyl * dyl);
            if (len < 1) {
                dxl = 1;
                dyl = 0;
                len = 1;
            }

            // unit perpendicular to coil segment
            double px = -dyl / len;
            double py = dxl / len;

            // choose side that points away from the core center
            double toCoreX = coreCx - mx;
            double toCoreY = coreCy - my;
            if (px * toCoreX + py * toCoreY > 0) {
                px = -px;
                py = -py;
            }

            int lx = (int) Math.round(mx + px * 12);
            int ly = (int) Math.round(my + py * 12);
            layoutCentered(out, turnsLabels[i], lx, ly, true, f, 0);
        }
    }

    public void draw(Graphics g) {
        int i;
        // the coils bulge relative to the axis setPoints() laid them out on (see axisDsign)
        int dsign = axisDsign;
        for (i = 0; i != 4; i++) {
            setVoltageColor(g, getNodeVoltage(i));
            drawThickLine(g, ptEnds[i], ptCoil[i]);
        }
        for (i = 0; i != 2; i++) {
            setPowerColor(g, current[i] * (getNodeVoltage(i) - getNodeVoltage(i + 2)));
            int csign = dsign * (i == 1 ? -6 * polarity : 6) * flip;
            if (hasFlag(FLAG_VERTICAL))
                csign *= -1;
            drawCoil(g, csign, ptCoil[i], ptCoil[i + 2], getNodeVoltage(i), getNodeVoltage(i + 2));
        }

        // winding labels (turns)
        g.save();
        g.setColor(needsHighlight() ? selectColor() : foregroundColor());
        paintTexts(g).paint(0);
        g.restore();

        g.setColor(needsHighlight() ? selectColor() : elementColor());
        for (i = 0; i != 2; i++) {
            drawThickLine(g, ptCore[i], ptCore[i + 2]);
            if (dots != null)
                g.fillOval(dots[i].x - 2, dots[i].y - 2, 5, 5);
            curcount[i] = updateDotCount(current[i], curcount[i]);
        }
        for (i = 0; i != 2; i++) {
            drawDots(g, ptEnds[i], ptCoil[i], curcount[i]);
            drawDots(g, ptCoil[i], ptCoil[i + 2], curcount[i]);
            drawDots(g, ptEnds[i + 2], ptCoil[i + 2], -curcount[i]);
        }

        drawPosts(g);
        setBbox(ptEnds[0], ptEnds[polarity == 1 ? 3 : 1], 0);
        adjustBbox(new Point(getX(), getY()), new Point(getX2(), getY2()));
    }

    public void setPoints() {
        super.setPoints();

        // Transformer uses (x,y)-(x2,y2) as a diagonal corner pair for resizing handles,
        // but the rendered/stamped winding axis must be axis-aligned.
        final boolean vertical = hasFlag(FLAG_VERTICAL);
        final int ax1 = getX();
        final int ay1 = getY();
        final int ax2 = vertical ? getX() : getX2();
        final int ay2 = vertical ? getY2() : getY();
        final Point axisP1 = new Point(ax1, ay1);
        final Point axisP2 = new Point(ax2, ay2);

        int adx = ax2 - ax1;
        int ady = ay2 - ay1;
        double dn = Math.sqrt((double) adx * (double) adx + (double) ady * (double) ady);
        if (dn < 1) {
            dn = 1;
        }
        int dsign = (ady == 0) ? sign(adx) : sign(ady);
        axisDsign = dsign;

        if (ptEnds == null)
            ptEnds = newPointArray(4);
        if (ptCoil == null)
            ptCoil = newPointArray(4);
        if (ptCore == null)
            ptCore = newPointArray(4);

        // Primary winding endpoints (axis-aligned)
        ptEnds[0].x = axisP1.x;
        ptEnds[0].y = axisP1.y;
        ptEnds[1].x = axisP2.x;
        ptEnds[1].y = axisP2.y;

        flip = hasFlag(FLAG_FLIP) ? -1 : 1;

        // Secondary winding endpoints (offset from the primary axis by winding spacing)
        interpPoint(axisP1, axisP2, ptEnds[2], 0, -dsign * width * flip);
        interpPoint(axisP1, axisP2, ptEnds[3], 1, -dsign * width * flip);
        double ce = .5 - 12 / dn;
        double cd = .5 - 2 / dn;
        for (int i = 0; i != 4; i += 2) {
            interpPoint(ptEnds[i], ptEnds[i + 1], ptCoil[i], ce);
            interpPoint(ptEnds[i], ptEnds[i + 1], ptCoil[i + 1], 1 - ce);
            interpPoint(ptEnds[i], ptEnds[i + 1], ptCore[i], cd);
            interpPoint(ptEnds[i], ptEnds[i + 1], ptCore[i + 1], 1 - cd);
        }
        if (polarity == -1) {
            int vsign = vertical ? -1 : 1;
            double dotp = Math.abs(7. / width);
            if (dots == null || dots.length != 2)
                dots = newPointArray(2);
            interpPoint(ptCoil[0], ptCoil[2], dots[0], dotp, -7 * dsign * vsign * flip);
            interpPoint(ptCoil[3], ptCoil[1], dots[1], dotp, -7 * dsign * vsign * flip);
            Point x = ptEnds[1];
            ptEnds[1] = ptEnds[3];
            ptEnds[3] = x;
            x = ptCoil[1];
            ptCoil[1] = ptCoil[3];
            ptCoil[3] = x;
        } else
            dots = null;
    }

    @Override
    protected void adjustDerivedGeometry(ElmGeometry geom) {
        // For transformer, rely on ElmGeometry helper to recompute derived geometry
        // and enforce a minimum dn of 1.
        geom.recomputeDerivedWithMinDn(1);
    }

    public Point getPost(int n) {
        return ptEnds[n];
    }

    public int getPostCount() {
        return 4;
    }

    public void reset() {
        // need to set current-source values here in case one of the nodes is node 0. In
        // that case
        // calculateCurrent() may get called (from setNodeVoltage()) when analyzing
        // circuit, before
        // startIteration() gets called
        current[0] = current[1] = 0;
        coilMemory.restart();
        setNodeVoltageDirect(0, 0);
        setNodeVoltageDirect(1, 0);
        setNodeVoltageDirect(2, 0);
        setNodeVoltageDirect(3, 0);
        setNodeVoltageDirect(4, 0);
        setNodeVoltageDirect(5, 0);
        curcount[0] = curcount[1] = 0;
        curSourceValue1 = curSourceValue2 = 0;
    }

    double a1, a2, a3, a4;

    public void stamp() {
        // equations for transformer:
        // v1 = L1 di1/dt + M di2/dt
        // v2 = M di1/dt + L2 di2/dt
        // we invert that to get:
        // di1/dt = a1 v1 + a2 v2
        // di2/dt = a3 v1 + a4 v2
        // integrate di1/dt using trapezoidal approx and we get:
        // i1(t2) = i1(t1) + dt/2 (i1(t1) + i1(t2))
        // = i1(t1) + a1 dt/2 v1(t1) + a2 dt/2 v2(t1) +
        // a1 dt/2 v1(t2) + a2 dt/2 v2(t2)
        // the norton equivalent of this for i1 is:
        // a. current source, I = i1(t1) + a1 dt/2 v1(t1) + a2 dt/2 v2(t1)
        // b. resistor, G = a1 dt/2
        // c. current source controlled by voltage v2, G = a2 dt/2
        // and for i2:
        // a. current source, I = i2(t1) + a3 dt/2 v1(t1) + a4 dt/2 v2(t1)
        // b. resistor, G = a3 dt/2
        // c. current source controlled by voltage v2, G = a4 dt/2
        //
        // For backward euler,
        //
        // i1(t2) = i1(t1) + a1 dt v1(t2) + a2 dt v2(t2)
        //
        // So the current source value is just i1(t1) and we use
        // dt instead of dt/2 for the resistor and VCCS.
        //
        // Model winding resistance as a series resistor placed on one end of each winding.
        // first winding: node 0 -- Rp -- int0 -- L -- node 2
        // second winding: node 1 -- Rs -- int1 -- L -- node 3
        int priInt = getNode(4);
        int secInt = getNode(5);

        CircuitSimulator simulator = simulator();
        if (primaryResistance > 0) {
            simulator.stampResistor(getNode(0), priInt, primaryResistance);
        } else {
            simulator.stampConductance(getNode(0), priInt, 1e8);
        }
        if (secondaryResistance > 0) {
            simulator.stampResistor(getNode(1), secInt, secondaryResistance);
        } else {
            simulator.stampConductance(getNode(1), secInt, 1e8);
        }

        if (isSaturable()) {
            // the coefficients change with the current: doStep() stamps them
            simulator.stampNonLinear(priInt);
            simulator.stampNonLinear(secInt);
            simulator.stampNonLinear(getNode(2));
            simulator.stampNonLinear(getNode(3));
            return;
        }
        double l1 = inductance;
        double l2 = inductance * ratio * ratio;
        invertInductances(l1, l2, couplingCoef * Math.sqrt(l1 * l2));
        if (isDcAnalysis()) {
            a1 = a4 = 1 / Inductor.DC_RESISTANCE;
            a2 = a3 = 0;
        }
        stampWindings();
        simulator.stampRightSide(getNode(0));
        simulator.stampRightSide(getNode(1));
        simulator.stampRightSide(getNode(2));
        simulator.stampRightSide(getNode(3));
        simulator.stampRightSide(priInt);
        simulator.stampRightSide(secInt);
    }

    private void invertInductances(double l1, double l2, double m) {
        double deti = 1 / (l1 * l2 - m * m);
        double ts = isTrapezoidal() ? simulator().timeStep / 2 : simulator().timeStep;
        a1 = l2 * deti * ts; // we multiply dt/2 into a1..a4 here
        a2 = -m * deti * ts;
        a3 = -m * deti * ts;
        a4 = l1 * deti * ts;
    }

    private void stampWindings() {
        CircuitSimulator simulator = simulator();
        int priInt = getNode(4);
        int secInt = getNode(5);
        simulator.stampConductance(priInt, getNode(2), a1);
        simulator.stampVCCurrentSource(priInt, getNode(2), secInt, getNode(3), a2);
        simulator.stampVCCurrentSource(secInt, getNode(3), priInt, getNode(2), a3);
        simulator.stampConductance(secInt, getNode(3), a4);
    }

    @Override
    public boolean nonLinear() {
        return saturationCurrent > 0;
    }

    private boolean isSaturable() {
        return saturationCurrent > 0 && !isDcAnalysis();
    }

    // [SP_EMG_02_05] A saturable core. The leakage flux of each winding is in air and stays linear; the core carries
    // the magnetizing current im = i1 + r i2, in which the current of a load mostly cancels out:
    //   flux1 = Lk i1 + F(im),  flux2 = r^2 Lk i2 + r F(im),  Lk = (1 - k) L,  F(im) = k L im while im is small
    // Added up, they give the one equation of a step: Lk im + 2 F(im) = flux1 + flux2 / r.
    private SaturableCore core;
    private double leakage, turns;
    // the fluxes at the start of a step with what the voltages from before it add, and the last iteration
    private double startFlux1, startFlux2, fluxPerVolt;
    // whether the last step was one of the core: the analysis after an operating point sets voltages before the next one
    private boolean coreStep;
    private double lastVoltage1, lastVoltage2;
    private final double[] lastCurrents = new double[2];

    private void startSaturable(double voltdiff1, double voltdiff2) {
        core = makeCore();
        leakage = (1 - couplingCoef) * inductance;
        turns = Math.abs(ratio);
        fluxPerVolt = isTrapezoidal() ? simulator().timeStep / 2 : simulator().timeStep;
        double coreFlux = core.flux(getMagnetizingCurrent(current));
        startFlux1 = leakage * current[0] + coreFlux;
        startFlux2 = turns * (turns * leakage * current[1] + coreFlux);
        if (isTrapezoidal()) {
            startFlux1 += fluxPerVolt * voltdiff1;
            startFlux2 += fluxPerVolt * voltdiff2;
        }
        setPoint(voltdiff1, voltdiff2);
    }

    private SaturableCore makeCore() {
        return new SaturableCore(couplingCoef * inductance, saturationCurrent, 0);
    }

    private double getMagnetizingCurrent(double[] currents) {
        return currents[0] + Math.abs(ratio) * currents[1];
    }

    private void findCurrents(double voltdiff1, double voltdiff2, double[] out) {
        double flux1 = startFlux1 + fluxPerVolt * voltdiff1;
        double flux2 = (startFlux2 + fluxPerVolt * voltdiff2) / turns;
        double coreFlux = core.flux(core.solve(leakage, 2, flux1 + flux2));
        out[0] = (flux1 - coreFlux) / leakage;
        out[1] = (flux2 - coreFlux) / (leakage * turns);
    }

    /** The currents at these voltages, and how they change with a volt (a1 .. a4). */
    private void setPoint(double voltdiff1, double voltdiff2) {
        lastVoltage1 = voltdiff1;
        lastVoltage2 = voltdiff2;
        findCurrents(voltdiff1, voltdiff2, lastCurrents);
        double magnetizing = core.inductance(getMagnetizingCurrent(lastCurrents));
        double l1 = leakage + magnetizing;
        invertInductances(l1, l1 * turns * turns, magnetizing * turns);
    }

    private void doSaturableStep() {
        CircuitSimulator simulator = simulator();
        double voltdiff1 = getNodeVoltage(4) - getNodeVoltage(2);
        double voltdiff2 = getNodeVoltage(5) - getNodeVoltage(3);
        double d1 = voltdiff1 - lastVoltage1, d2 = voltdiff2 - lastVoltage2;
        double expected1 = lastCurrents[0] + a1 * d1 + a2 * d2;
        double expected2 = lastCurrents[1] + a3 * d1 + a4 * d2;
        setPoint(voltdiff1, voltdiff2);
        double off = Math.abs(expected1 - lastCurrents[0]) + turns * Math.abs(expected2 - lastCurrents[1]);
        if (off > SaturableCore.TOLERANCE * (saturationCurrent + Math.abs(lastCurrents[0])
                + turns * Math.abs(lastCurrents[1])))
            simulator.converged = false;
        stampWindings();
        simulator.stampCurrentSource(getNode(4), getNode(2), lastCurrents[0] - a1 * voltdiff1 - a2 * voltdiff2);
        simulator.stampCurrentSource(getNode(5), getNode(3), lastCurrents[1] - a3 * voltdiff1 - a4 * voltdiff2);
    }

    public void startIteration() {
        coilMemory.startStep(current);
        coreStep = isSaturable();
        if (coreStep) {
            double[] last = lastVoltages();
            startSaturable(last[0], last[1]);
            return;
        }
        if (isDcAnalysis()) {
            curSourceValue1 = curSourceValue2 = 0;
        } else if (isTrapezoidal()) {
            double[] last = lastVoltages();
            double voltdiff1 = last[0], voltdiff2 = last[1];
            curSourceValue1 = voltdiff1 * a1 + voltdiff2 * a2 + current[0];
            curSourceValue2 = voltdiff1 * a3 + voltdiff2 * a4 + current[1];
        } else {
            curSourceValue1 = current[0];
            curSourceValue2 = current[1];
        }
    }

    double curSourceValue1, curSourceValue2;

    public void doStep() {
        if (isSaturable()) {
            doSaturableStep();
            return;
        }
        CircuitSimulator simulator = simulator();
        simulator.stampCurrentSource(getNode(4), getNode(2), curSourceValue1);
        simulator.stampCurrentSource(getNode(5), getNode(3), curSourceValue2);
    }

    void calculateCurrent() {
        if (!coilMemory.hasStepped())
            return;
        double voltdiff1 = getNodeVoltage(4) - getNodeVoltage(2);
        double voltdiff2 = getNodeVoltage(5) - getNodeVoltage(3);
        if (coreStep) {
            findCurrents(voltdiff1, voltdiff2, current);
            return;
        }
        current[0] = voltdiff1 * a1 + voltdiff2 * a2 + curSourceValue1;
        current[1] = voltdiff1 * a3 + voltdiff2 * a4 + curSourceValue2;
    }

    @Override
    public double getCurrentIntoNode(int n) {
        if (n < 2)
            return -current[n];
        return current[n - 2];
    }

    public void getInfo(String arr[]) {
        arr[0] = "transformer";
        arr[1] = "L = " + getUnitText(inductance, "H");
        arr[2] = "Ratio = 1:" + ratio;
        arr[3] = "Vd1 = " + getVoltageText(getNodeVoltage(0) - getNodeVoltage(2));
        arr[4] = "Vd2 = " + getVoltageText(getNodeVoltage(1) - getNodeVoltage(3));
        arr[5] = "I1 = " + getCurrentText(current[0]);
        arr[6] = "I2 = " + getCurrentText(current[1]);
        if (saturationCurrent > 0) {
            double magnetizing = getMagnetizingCurrent(current);
            double present = makeCore().inductance(magnetizing);
            arr[7] = "Im = " + getCurrentText(magnetizing) + ", Isat = " + getCurrentText(saturationCurrent);
            arr[8] = "L(Im) = " + getUnitText((1 - couplingCoef) * inductance + present, "H");
        }
    }

    public boolean getConnection(int n1, int n2) {
        if (comparePair(n1, n2, 0, 2))
            return true;
        if (comparePair(n1, n2, 1, 3))
            return true;
        return false;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Primary Inductance (H)", inductance, .01, 5);
        if (n == 1)
            return new EditInfo("Ratio (N1/N2)", 1 / ratio, 1, 10).setDimensionless();
        if (n == 2)
            return new EditInfo("Coupling Coefficient", couplingCoef, 0, 1).setDimensionless();
        if (n == 3)
            return new EditInfo("Primary Resistance (Ohms)", primaryResistance, 0, 0);
        if (n == 4)
            return new EditInfo("Secondary Resistance (Ohms)", secondaryResistance, 0, 0);
        if (n == 5) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Trapezoidal Approximation",
                    isTrapezoidal());
            return ei;
        }
        if (n == 6) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Swap Secondary Polarity",
                    polarity == -1);
            return ei;
        }
        if (n == 7)
            return new EditInfo("Saturation Current (A) (0 = none)", saturationCurrent, 0, 0, "A");
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value > 0)
            inductance = ei.value;
        if (n == 1 && ei.value > 0)
            ratio = 1 / ei.value;
        if (n == 2 && ei.value > 0 && ei.value < 1)
            couplingCoef = ei.value;
        if (n == 3 && ei.value >= 0)
            primaryResistance = ei.value;
        if (n == 4 && ei.value >= 0)
            secondaryResistance = ei.value;
        if (n == 5) {
            if (ei.checkbox.getState())
                flags &= ~Inductor.FLAG_BACK_EULER;
            else
                flags |= Inductor.FLAG_BACK_EULER;
        }
        if (n == 6) {
            polarity = (ei.checkbox.getState()) ? -1 : 1;
            if (ei.checkbox.getState())
                flags |= FLAG_REVERSE;
            else
                flags &= ~FLAG_REVERSE;
            setPoints();
        }
        if (n == 7 && ei.value >= 0)
            saturationCurrent = ei.value;
    }

    @Override
    public boolean setPropertyValue(String property, double value) {
        if (property == null) {
            return false;
        }
        switch (property) {
            case "primary_resistance":
                if (value < 0) return false;
                primaryResistance = value;
                return true;
            case "secondary_resistance":
                if (value < 0) return false;
                secondaryResistance = value;
                return true;
            case "saturation_current":
                if (value < 0) return false;
                saturationCurrent = value;
                return true;
            case "coupling":
                if (value <= 0 || value >= 1) return false;
                couplingCoef = value;
                return true;
            case "ratio":
                if (value <= 0) return false;
                ratio = value;
                return true;
            case "inductance":
                if (value <= 0) return false;
                inductance = value;
                return true;
            default:
                return false;
        }
    }

    public int getShortcut() {
        return 'T';
    }

    public void flipX(int c2, int count) {
        if (hasFlag(FLAG_VERTICAL))
            flags ^= FLAG_FLIP;
        super.flipX(c2, count);
    }

    public void flipY(int c2, int count) {
        if (!hasFlag(FLAG_VERTICAL))
            flags ^= FLAG_FLIP;
        super.flipY(c2, count);
    }

    public void flipXY(int xmy, int count) {
        flags ^= FLAG_VERTICAL;
        width *= -1;
        super.flipXY(xmy, count);
    }

    @Override
    public String getJsonTypeName() {
        return "Transformer";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("inductance", getJsonUnitText(inductance, "H"));
        props.put("ratio", ratio);
        props.put("coupling", couplingCoef);
        props.put("primary_resistance", getJsonUnitText(primaryResistance, "Ohm"));
        props.put("secondary_resistance", getJsonUnitText(secondaryResistance, "Ohm"));
        if (saturationCurrent > 0) {
            props.put("saturation_current", getJsonUnitText(saturationCurrent, "A"));
        }
        if (polarity == -1) {
            props.put("reverse_polarity", true);
        }
        // Orientation flags
        if (hasFlag(FLAG_VERTICAL)) {
            props.put("vertical", true);
        }
        if (hasFlag(FLAG_FLIP)) {
            props.put("flip", true);
        }
        return props;
    }

    // [SP_AGA_01_05] exported but not applied: orientation travels in _flags and the endpoints
    @Override
    public java.util.Set<String> getJsonReadOnlyProperties() {
        java.util.Set<String> keys = super.getJsonReadOnlyProperties();
        keys.add("vertical");
        keys.add("flip");
        return keys;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("saturation_current", getJsonUnitText(0, "A"));
        props.put("reverse_polarity", false);
        props.put("vertical", false);
        props.put("flip", false);
        return props;
    }

    /**
     * Pin names by post index. The windings are posts 0-2 (primary, inductance L) and 1-3
     * (secondary, L * ratio^2), so the names are p1/p2 and s1/s2; p1 and s1 are the in-phase
     * (dotted) ends: with the secondary open, V(s1) - V(s2) = coupling * ratio * (V(p1) - V(p2)).
     * reverse_polarity moves s1 and s2 in the drawing (swaps the positions of posts 1 and 3); the
     * names follow the posts, so s1 stays the in-phase end.
     */
    @Override
    public String[] getJsonPinNames() {
        return new String[] { "p1", "s1", "p2", "s2" };
    }

    // JSON 2.0 names, with the post each one placed: they named posts 0..3 in post order,
    // which put pri1/pri2 on different windings (SP_AGA_DEC_06 pattern: aliases, no reused words)
    private static final java.util.Map<String, Integer> LEGACY_PIN_ALIASES =
            jsonPinAliasMap("pri1", "pri2", "sec1", "sec2");

    @Override
    public java.util.Map<String, Integer> getJsonPinAliases() {
        return LEGACY_PIN_ALIASES;
    }

    // [SP_AGA_01_05] the dialog row shows N1/N2 (1/ratio); the stored key is N2/N1
    @Override
    public String getJsonPropertyLabel(String key) {
        if ("ratio".equals(key)) {
            return "Turns ratio N2/N1 (secondary turns per primary turn; 10 steps up 1:10)";
        }
        return super.getJsonPropertyLabel(key);
    }

    /**
     * Returns pin positions for JSON export.
     * Uses ptEnds[] which contains actual post positions.
     */
    @Override
    public Point getJsonPinPosition(int pinIndex) {
        if (pinIndex < 0 || pinIndex >= 4 || ptEnds == null) {
            return null;
        }
        return ptEnds[pinIndex];
    }

    /**
     * The winding spacing is not a JSON property: it is the distance of the two windings (p1-p2),
     * or the depth of the box when the pins are not given. The sign of the width follows the
     * orientation, as in the text constructor.
     */
    @Override
    public void applyJsonPinPositions(java.util.Map<String, java.util.Map<String, Integer>> pins) {
        super.applyJsonPinPositions(pins);
        boolean vertical = hasFlag(FLAG_VERTICAL);
        int spacing = vertical ? abs(getX2() - getX()) : abs(getY2() - getY());
        String[] names = getJsonPinNames();
        java.util.Map<String, Integer> a = jsonPinEntry(pins, 0, names[0]);
        java.util.Map<String, Integer> b = jsonPinEntry(pins, 2, names[2]);
        String axis = vertical ? "x" : "y";
        if (a != null && b != null && a.get(axis) != null && b.get(axis) != null)
            spacing = abs(b.get(axis) - a.get(axis));
        spacing = max(32, spacing);
        width = vertical ? -spacing : spacing;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        super.applyJsonProperties(props);

        // Parse inductance
        inductance = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
                getJsonString(props, "inductance", "4 H"));

        // Parse ratio
        ratio = getJsonDouble(props, "ratio", 1);

        // Parse coupling coefficient
        couplingCoef = getJsonDouble(props, "coupling", 0.99);
        if (couplingCoef <= 0 || couplingCoef >= 1)
            couplingCoef = 0.99;

        primaryResistance = getJsonDouble(props, "primary_resistance", 0.1);
        secondaryResistance = getJsonDouble(props, "secondary_resistance", 0.1);
        if (primaryResistance < 0) primaryResistance = 0.1;
        if (secondaryResistance < 0) secondaryResistance = 0.1;

        saturationCurrent = SaturableCore.readLimit(getJsonDouble(props, "saturation_current", 0));

        // Parse polarity
        if (getJsonBoolean(props, "reverse_polarity", false)) {
            polarity = -1;
            flags |= FLAG_REVERSE;
        } else {
            polarity = 1;
            flags &= ~FLAG_REVERSE;
        }

        // Note: the orientation (FLAG_VERTICAL, FLAG_FLIP) comes with _flags, the width with
        // applyJsonPinPositions()
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export winding currents
        if (Double.isFinite(current[0])) {
            state.put("current_primary", current[0]);
        }
        if (Double.isFinite(current[1])) {
            state.put("current_secondary", current[1]);
        }
        if (isTrapezoidal())
            CoilMemory.addJsonState(state, lastVoltages());
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state != null) {
            current[0] = getJsonDouble(state, "current_primary", 0);
            current[1] = getJsonDouble(state, "current_secondary", 0);
            coilMemory.applyJsonState(state, 2);
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        if (isSaturable()) {
            sheet.noteSimplified("its core does not saturate");
        }
        String first = sheet.name("L");
        String second = sheet.name("L");
        sheet.line(first, sheet.behindResistor(sheet.net(0), primaryResistance), sheet.net(2), SpiceSheet.value(inductance));
        sheet.line(second, sheet.behindResistor(sheet.net(1), secondaryResistance), sheet.net(3),
                SpiceSheet.value(inductance * ratio * ratio));
        sheet.line(sheet.name("K"), first, second, SpiceSheet.value(couplingCoef));
        return true;
    }
}
