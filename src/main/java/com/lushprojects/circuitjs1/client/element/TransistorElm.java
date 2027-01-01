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

import jsinterop.annotations.JsMethod;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitModels;

import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.Button;
import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.CircuitMath;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.Scope;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.TransistorModel;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.Vector;

public class TransistorElm extends CircuitElm {
    // node 0 = base
    // node 1 = collector
    // node 2 = emitter
    public int pnp;
    double beta;
    //	double fgain, inv_fgain;
    double gmin;
    String modelName;
    TransistorModel model;
    static String lastModelName = "default";
    final int FLAG_FLIP = 1;
    final int FLAG_CIRCLE = 2;
    final int FLAGS_GLOBAL = FLAG_CIRCLE;

    @Override
    public void takeSymbolFlags(int savedFlags) {
        symbolFlags().transistor = savedFlags & FLAGS_GLOBAL;
    }

    int badIters;
    // iterations of the current attempt at a time step in which this transistor had not converged
    int unconvergedIters;
    /** [SP_ETR_02_04] Vbc and Vbe of a loaded circuit until its first step is finished, else null. */
    private double[] loadedVoltages;
    /** [SP_ETR_02_06] charges of the two junctions, in the direction in which the junction conducts */
    private final StoredCharge chargeBE = new StoredCharge(StoredCharge.JUNCTION),
            chargeBC = new StoredCharge(StoredCharge.JUNCTION);

    TransistorElm(CircuitDocument circuitDocument, int xx, int yy, boolean pnpflag) {
        super(circuitDocument, xx, yy);
        pnp = (pnpflag) ? -1 : 1;
        beta = 100;
        // the last used model may be another circuit's own
        modelName = TransistorModel.hasModel(lastModelName) ? lastModelName : "default";
        setup();
    }

    public TransistorElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        pnp = parseInt(st.nextToken());
        beta = 100;

        // Text-format circuits may contain the saved operating point (Vbc, Vbe) and optional model name.
        double vbc = 0;
        double vbe = 0;
        if (st.hasMoreTokens()) {
            // dump() writes (Vbase - Vcollector) then (Vbase - Vemitter)
            vbc = parseDouble(st.nextToken());
        }
        if (st.hasMoreTokens()) {
            vbe = parseDouble(st.nextToken());
        }
        setLoadedVoltages(vbc, vbe);
        if (loadedVoltages != null) {
            // relative to the base, for the JSON state of a circuit that has not run yet
            setNodeVoltageDirect(1, -vbc);
            setNodeVoltageDirect(2, -vbe);
        }
        if (st.hasMoreTokens()) {
            try {
                beta = parseDouble(st.nextToken());
            } catch (Exception e) {
                beta = 100;
            }
        }
        if (st.hasMoreTokens()) {
            try {
                modelName = CircuitModels.loadedName(ModelSpecCodec.TRANSISTOR, CustomLogicModel.unescape(st.nextToken()));
            } catch (Exception e) {
                modelName = "default";
            }
        } else {
            modelName = "default";
        }
        takeSymbolFlags(flags);
        setup();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void setup() {
        // [SP_AGA_03_03] remembered before the fallback below replaces or registers the name
        unresolvedModelName = TransistorModel.hasModel(modelName) ? null : modelName;
        model = TransistorModel.getModelWithNameOrCopy(modelName, model);
        modelName = model.name;   // in case we couldn't find that model
        vcrit = vt * Math.log(vt / (Math.sqrt(2) * model.satCur));
        noDiagonal = true;
        // the model may be another one now: the charge follows from the voltages
        forgetCharge();
    }

    private void forgetCharge() {
        chargeBE.forget();
        chargeBC.forget();
    }

    public boolean nonLinear() {
        return true;
    }

    public void reset() {
        setNodeVoltageDirect(0, 0);
        setNodeVoltageDirect(1, 0);
        setNodeVoltageDirect(2, 0);
        lastvbc = lastvbe = curcount_c = curcount_e = curcount_b = 0;
        loadedVoltages = null;
        forgetCharge();
        badIters = 0;
        unconvergedIters = 0;
    }

    int getDumpType() {
        return 't';
    }

    public String dump() {
        boolean loaded = loadedVoltages != null;
        double vbc = loaded ? loadedVoltages[0] : getNodeVoltage(0) - getNodeVoltage(1);
        double vbe = loaded ? loadedVoltages[1] : getNodeVoltage(0) - getNodeVoltage(2);
        return dumpValues(super.dump(), pnp, vbc, vbe, beta, escape(modelName));
    }

    private void setLoadedVoltages(double vbc, double vbe) {
        boolean usable = Double.isFinite(vbc) && Double.isFinite(vbe) && (vbc != 0 || vbe != 0);
        loadedVoltages = usable ? new double[] { vbc, vbe } : null;
    }

    public void updateModels() {
        setup();
    }

    public String dumpModel() {
        if (model.builtIn || model.isDumped())
            return null;
        return model.dump();
    }


    double ic, ie, ib, curcount_c, curcount_e, curcount_b;

    Polygon rectPoly, arrowPoly;
    Point circleCenter;

    boolean hasCircle() {
        return (symbolFlags().transistor & FLAG_CIRCLE) != 0;
    }

    /** [SP_AGA_03_13] the pin letters B, C, E of a horizontal transistor, transient: only while highlighted */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (highlighted && getDy() == 0) {
            Font f = unitsFont();
            int ds = sign(getDx());
            out.add(new TextPlacement("B", f, base.x - 10 * ds, base.y - 5).transientText(true));
            out.add(new TextPlacement("C", f, coll[0].x - 3 + 9 * ds, coll[0].y + 4).transientText(true)); // x+6 if ds=1, -12 if -1
            out.add(new TextPlacement("E", f, emit[0].x - 3 + 9 * ds, emit[0].y + 4).transientText(true));
        }
    }

    public void draw(Graphics g) {
        // the look of the circuit changed
        if ((flags & FLAGS_GLOBAL) != symbolFlags().transistor)
            setPoints();

        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        setBbox(point1, point2, 16);
        if (hasCircle()) {
            g.setColor(neutralColor());
            drawThickCircle(g, circleCenter.x, circleCenter.y, 20);
        }
        setPowerColor(g, true);
        // draw collector
        setVoltageColor(g, getNodeVoltage(1));
        drawThickLine(g, coll[0], coll[1]);
        // draw emitter
        setVoltageColor(g, getNodeVoltage(2));
        drawThickLine(g, emit[0], emit[1]);
        // draw arrow
        g.setColor(elementColor());
        g.fillPolygon(arrowPoly);
        // draw base
        setVoltageColor(g, getNodeVoltage(0));
        if (displaySettings().showPower()) {
            g.setColor(neutralColor());
        }
        drawThickLine(g, point1, base);
        // draw dots
        curcount_b = updateDotCount(-ib, curcount_b);
        drawDots(g, base, point1, curcount_b);
        curcount_c = updateDotCount(-ic, curcount_c);
        drawDots(g, coll[1], coll[0], curcount_c);
        curcount_e = updateDotCount(-ie, curcount_e);
        drawDots(g, emit[1], emit[0], curcount_e);
        // draw base rectangle
        setVoltageColor(g, getNodeVoltage(0));
        setPowerColor(g, true);
        g.fillPolygon(rectPoly);

        int dy = getDy();
        int dx = getDx();
        if ((needsHighlight() || circuitEditor().dragElm == this) && dy == 0) {
            g.setColor(foregroundColor());
            paintTexts(g).paint(0);
        }
        drawPosts(g);
    }

    public Point getPost(int n) {
        return (n == 0) ? geom().getPoint1() : (n == 1) ? coll[0] : emit[0];
    }

    public int getPostCount() {
        return 3;
    }

    /**
     * The element's reported current is the collector current (positive into the collector of an
     * NPN in forward-active mode, negative for a PNP), as MosfetElm reports its drain current.
     * The base current field {@code current} is never set for a transistor.
     */
    @Override
    public double getCurrent() {
        return ic;
    }

    public double getPower() {
        return (getNodeVoltage(0) - getNodeVoltage(2)) * ib + (getNodeVoltage(1) - getNodeVoltage(2)) * ic;
    }

    Point rect[], coll[], emit[], base;

    public void setPoints() {
        // these flags apply to all transistors of the circuit
        flags &= ~FLAGS_GLOBAL;
        flags |= symbolFlags().transistor;

        super.setPoints();
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        int hs = 16;
        int dsignLocal = getDsign();
        if ((flags & FLAG_FLIP) != 0)
            dsignLocal = -dsignLocal;
        int hs2 = hs * dsignLocal * pnp;
        double dn = getDn();
        // calc collector, emitter posts
        coll = newPointArray(2);
        emit = newPointArray(2);
        interpPoint2(point1, point2, coll[0], emit[0], 1, hs2);
        // calc rectangle edges
        rect = newPointArray(4);
        interpPoint2(point1, point2, rect[0], rect[1], 1 - 16 / dn, hs);
        interpPoint2(point1, point2, rect[2], rect[3], 1 - 13 / dn, hs);
        // calc points where collector/emitter leads contact rectangle
        interpPoint2(point1, point2, coll[1], emit[1], 1 - 13 / dn, 6 * dsignLocal * pnp);
        // calc point where base lead contacts rectangle
        base = new Point();
        interpPoint(point1, point2, base, 1 - 16 / dn);
        // rectangle
        rectPoly = createPolygon(rect[0], rect[2], rect[3], rect[1]);

        // arrow
        if (pnp == 1)
            arrowPoly = calcArrow(emit[1], emit[0], 8, 4);
        else {
            // For PNP, arrow points from emitter post toward the base rectangle
            // Use same position as emit[1] for proper alignment
            arrowPoly = calcArrow(emit[0], emit[1], 8, 4);
        }

        if (circleCenter == null)
            circleCenter = new Point();
        interpPoint(base, point2, circleCenter, .5);
    }

    /**
     * Hook to allow transistor-specific derived geometry tweaks in a centralized place.
     * If transistors need to adjust `dn`/`dsign` for visual/layout reasons, do it here
     * rather than directly in `setPoints()`; this aids future encapsulation into `ElmGeometry`.
     */
    @Override
    protected void adjustDerivedGeometry(ElmGeometry geom) {
        // Ensure a minimum length for visual stability (avoids negative interpolants in setPoints).
        geom.recomputeDerivedWithMinDn(16);
    }

    static final double leakage = 1e-13; // 1e-6;
    // Electron thermal voltage at SPICE's default temperature of 27 C (300.15 K):
    static final double vt = 0.025865;
    double vcrit;
    double lastvbc, lastvbe;

    double limitStep(double vnew, double vold) {
        double arg;

        // In stiff/idealized circuits, strict limiting can prevent convergence entirely.
        // When the simulator is in a recovery/panic mode, relax the limiter threshold
        // to keep the simulation running (educational UX > spike accuracy).
        double maxDelta = (simulator().getConvergencePanicLevel() > 0) ? (20 * vt) : (2 * vt);

        if (vnew > vcrit && Math.abs(vnew - vold) > maxDelta) {
            if (vold > 0) {
                arg = 1 + (vnew - vold) / vt;
                if (arg > 0) {
                    vnew = vold + vt * Math.log(arg);
                } else {
                    vnew = vcrit;
                }
            } else {
                vnew = vt * Math.log(vnew / vt);
            }
            simulator().converged = false;
            //System.out.println(vnew + " " + oo + " " + vold);
        }
        return (vnew);
    }

    public void stamp() {
        simulator().stampNonLinear(getNode(0));
        simulator().stampNonLinear(getNode(1));
        simulator().stampNonLinear(getNode(2));
    }

    public void doStep() {
        if (simulator().subIterations == 0)
            unconvergedIters = 0;
        double vbc = pnp * (getNodeVoltage(0) - getNodeVoltage(1)); // typically negative
        double vbe = pnp * (getNodeVoltage(0) - getNodeVoltage(2)); // typically positive
        if (loadedVoltages != null && simulator().subIterations == 0 && simulator().getConvergencePanicLevel() == 0) {
            // [SP_ETR_02_04] start where the saved circuit was: it may hold its state in transistors
            double highest = vcrit + 10 * vt;
            vbc = lastvbc = Math.min(pnp * loadedVoltages[0], highest);
            vbe = lastvbe = Math.min(pnp * loadedVoltages[1], highest);
        }
        if (loadedVoltages != null && simulator().subIterations < MIN_ITERATIONS_AFTER_LOAD) {
            simulator().converged = false;
        }
        boolean storesCharge = storesCharge();
        // a charge grows exponentially with the voltage, and its errors add up over the steps
        boolean settled = storesCharge && unconvergedIters < 30
                ? Math.abs(vbc - lastvbc) < CHARGE_TOLERANCE && Math.abs(vbe - lastvbe) < CHARGE_TOLERANCE
                : CircuitMath.isConverged(vbc, lastvbc) && CircuitMath.isConverged(vbe, lastvbe);
        if (!settled) {
            simulator().converged = false;
            unconvergedIters++;
        }

        // To prevent a possible singular matrix, put a tiny conductance in parallel
        // with each P-N junction.
//	    gmin = leakage * 0.01;
        gmin = 1e-12;

        // Simulator may request extra junction conductance during recovery.
        double extraGmin = simulator().getExtraConvergenceGmin();
        if (extraGmin > gmin) {
            gmin = extraGmin;
        }

        int panicLevel = simulator().getConvergencePanicLevel();
        int gminStartIters = (panicLevel > 0) ? 20 : 100;
        int badIterLimit = (panicLevel > 0) ? 1000000 : 200;

        if (unconvergedIters > gminStartIters && badIters < badIterLimit) {
            // if this transistor has trouble converging, put a conductance in parallel with its P-N junctions.
            // Gradually increase the conductance value for each such iteration. [SP_ETR_03] The count is
            // its own: slow convergence elsewhere in the circuit must not add current here.
            gmin = Math.exp(-9 * Math.log(10) * (1 - unconvergedIters / 300.));
            if (gmin > .1)
                gmin = .1;
        }

        //System.out.print("T " + vbc + " " + vbe + "\n");
        vbc = limitStep(vbc, lastvbc);
        vbe = limitStep(vbe, lastvbe);
        lastvbc = vbc;
        lastvbe = vbe;

        /*
         *   dc model paramters (from Spice 3f5, bjtload.c)
         */
        double csat = model.satCur;
        double oik = model.invRollOffF;
        double c2 = model.BEleakCur;
        double vte = model.leakBEemissionCoeff * vt;
        double oikr = model.invRollOffR;
        double c4 = model.BCleakCur;
        double vtc = model.leakBCemissionCoeff * vt;

//          double rbpr=model.minBaseResist;
//          double rbpi=model.baseResist-rbpr;
//          double xjrb=model.baseCurrentHalfResist;

        double vtn = vt * model.emissionCoeffF;
        double evbe, cbe, gbe, cben, gben, evben, evbc, cbc, gbc, cbcn, gbcn, evbcn;
        double qb, dqbdve, dqbdvc, q2, sqarg, arg;
        if (vbe > -5 * vtn) {
            evbe = Math.exp(Math.max(-700, Math.min(700, vbe / vtn)));
            cbe = csat * (evbe - 1) + gmin * vbe;
            gbe = csat * evbe / vtn + gmin;
            if (c2 == 0) {
                cben = 0;
                gben = 0;
            } else {
                evben = Math.exp(Math.max(-700, Math.min(700, vbe / vte)));
                cben = c2 * (evben - 1);
                gben = c2 * evben / vte;
            }
        } else {
            gbe = -csat / vbe + gmin;
            cbe = gbe * vbe;
            gben = -c2 / vbe;
            cben = gben * vbe;
        }
        vtn = vt * model.emissionCoeffR;
        if (vbc > -5 * vtn) {
            evbc = Math.exp(Math.max(-700, Math.min(700, vbc / vtn)));
            cbc = csat * (evbc - 1) + gmin * vbc;
            gbc = csat * evbc / vtn + gmin;
            if (c4 == 0) {
                cbcn = 0;
                gbcn = 0;
            } else {
                evbcn = Math.exp(Math.max(-700, Math.min(700, vbc / vtc)));
                cbcn = c4 * (evbcn - 1);
                gbcn = c4 * evbcn / vtc;
            }
        } else {
            gbc = -csat / vbc + gmin;
            cbc = gbc * vbc;
            gbcn = -c4 / vbc;
            cbcn = gbcn * vbc;
        }
        /*
         *   determine base charge terms
         */
        double q1 = 1 / (1 - model.invEarlyVoltF * vbc - model.invEarlyVoltR * vbe);
        if (oik == 0 && oikr == 0) {
            qb = q1;
            dqbdve = q1 * qb * model.invEarlyVoltR;
            dqbdvc = q1 * qb * model.invEarlyVoltF;
        } else {
            q2 = oik * cbe + oikr * cbc;
            arg = Math.max(0, 1 + 4 * q2);
            sqarg = 1;
            if (arg != 0) sqarg = Math.sqrt(arg);
            qb = q1 * (1 + sqarg) / 2;
            dqbdve = q1 * (qb * model.invEarlyVoltR + oik * gbe / sqarg);
            dqbdvc = q1 * (qb * model.invEarlyVoltF + oikr * gbc / sqarg);
        }

        // Numerical safety: protect against stale parameters or extreme operating points
        // causing NaNs/Infs which would corrupt the circuit matrix.
        if (Double.isNaN(qb) || Double.isInfinite(qb) || Math.abs(qb) < 1e-30) {
            qb = 1;
        }
        if (Double.isNaN(dqbdve) || Double.isInfinite(dqbdve)) {
            dqbdve = 0;
        }
        if (Double.isNaN(dqbdvc) || Double.isInfinite(dqbdvc)) {
            dqbdvc = 0;
        }

        double cc = 0;
        double cex = cbe;
        double gex = gbe;
        /*
         *   determine dc incremental conductances
         */
        cc = cc + (cex - cbc) / qb - cbc / model.betaR - cbcn;
        double cb = cbe / beta + cben + cbc / model.betaR + cbcn;

        // get currents
        ic = pnp * cc;
        ib = pnp * cb;
        ie = pnp * (-cc - cb);
	    
/*            double gx=rbpr+rbpi/qb;   // base resistance commented out for now
            if(xjrb != 0) {
                double arg1=Math.max(cb/xjrb,1e-9);
                double arg2=(-1+Math.sqrt(1+14.59025*arg1))/2.4317/Math.sqrt(arg1);
                arg1=Math.tan(arg2);
                gx=rbpr+3*rbpi*(arg1-arg2)/arg2/arg1/arg1;
            }
            if(gx != 0) gx=1/gx;*/
        double gpi = gbe / beta + gben;
        double gmu = gbc / model.betaR + gbcn;
        double go = (gbc + (cex - cbc) * dqbdvc / qb) / qb;
        double gm = (gex - (cex - cbc) * dqbdve / qb) / qb - go;

        if (Double.isNaN(gpi) || Double.isInfinite(gpi)) {
            gpi = 0;
        }
        if (Double.isNaN(gmu) || Double.isInfinite(gmu)) {
            gmu = 0;
        }
        if (Double.isNaN(go) || Double.isInfinite(go)) {
            go = 0;
        }
        if (Double.isNaN(gm) || Double.isInfinite(gm)) {
            gm = 0;
        }

        double ceqbe = pnp * (cc + cb - vbe * (gm + go + gpi) + vbc * go);
        double ceqbc = pnp * (-cc + vbe * (gm + go) - vbc * (gmu + go));

        if (Double.isNaN(ceqbe) || Double.isInfinite(ceqbe)) {
            ceqbe = 0;
        }
        if (Double.isNaN(ceqbc) || Double.isInfinite(ceqbc)) {
            ceqbc = 0;
        }

        if (!Double.isFinite(ib) || !Double.isFinite(ic) || !Double.isFinite(ie)) {
            // Don't hard-stop; mark non-convergence and clamp.
            simulator().converged = false;
            ib = 0;
            ic = 0;
            ie = 0;
        }

        // stamp matrix.
        // Node 0 is the base, node 1 the collector, node 2 the emitter.
        simulator().stampMatrix(getNode(1), getNode(1), gmu + go);
        simulator().stampMatrix(getNode(1), getNode(0), -gmu + gm);
        simulator().stampMatrix(getNode(1), getNode(2), -gm - go);
        simulator().stampMatrix(getNode(0), getNode(0), gpi + gmu);
        simulator().stampMatrix(getNode(0), getNode(2), -gpi);
        simulator().stampMatrix(getNode(0), getNode(1), -gmu);
        simulator().stampMatrix(getNode(2), getNode(0), -gpi - gm);
        simulator().stampMatrix(getNode(2), getNode(1), -go);
        simulator().stampMatrix(getNode(2), getNode(2), gpi + gm + go);

        /*
         *  load current excitation vector (right side)
         */
        simulator().stampRightSide(getNode(0), -ceqbe - ceqbc);
        simulator().stampRightSide(getNode(1), ceqbc);
        simulator().stampRightSide(getNode(2), ceqbe);

        if (storesCharge)
            stampCharge(vbe, vbc, cbe, gbe, cbc, gbc, qb, dqbdve, dqbdvc);
    }

    private static final double CHARGE_TOLERANCE = 0.001;

    /** [SP_ETR_02_06] No charge moves while the operating point is looked for. */
    private boolean storesCharge() {
        return model.storesCharge() && !isDcAnalysis();
    }

    /** [SP_ETR_02_06] The charges at the voltages of this iteration, as SPICE has them (bjtload.c). */
    private void stampCharge(double vbe, double vbc, double cbe, double gbe, double cbc, double gbc,
            double qb, double dqbdve, double dqbdvc) {
        if (!chargeBE.isStarted()) {
            boolean loaded = loadedVoltages != null;
            startCharge(pnp * (loaded ? loadedVoltages[1] : getNodeVoltage(0) - getNodeVoltage(2)),
                    pnp * (loaded ? loadedVoltages[0] : getNodeVoltage(0) - getNodeVoltage(1)));
        }
        TransistorModel m = model;
        double qbe = StoredCharge.depletionCharge(vbe, m.junctionCapBE, m.junctionPotBE, m.junctionGradBE);
        double capbe = StoredCharge.depletionCapacitance(vbe, m.junctionCapBE, m.junctionPotBE, m.junctionGradBE);
        double capcross = 0;
        if (m.transitTimeF > 0 && vbe > 0) {
            // without gmin, which is large when the step does not converge
            double cf = (cbe - gmin * vbe) / qb;
            qbe += m.transitTimeF * cf;
            capbe += m.transitTimeF * (gbe - gmin - cf * dqbdve) / qb;
            capcross = -m.transitTimeF * cf * dqbdvc / qb;
        }
        double qbc = StoredCharge.depletionCharge(vbc, m.junctionCapBC, m.junctionPotBC, m.junctionGradBC)
                + m.transitTimeR * (cbc - gmin * vbc);
        double capbc = StoredCharge.depletionCapacitance(vbc, m.junctionCapBC, m.junctionPotBC, m.junctionGradBC)
                + m.transitTimeR * (gbc - gmin);
        chargeBE.linearize(qbe, capbe, capcross, vbe, vbc, simulator().timeStep);
        chargeBC.linearize(qbc, capbc, 0, vbc, 0, simulator().timeStep);

        double gbeq = chargeBE.conductance;
        double gcross = chargeBE.crossConductance;
        double gbcq = chargeBC.conductance;
        simulator().stampMatrix(getNode(0), getNode(0), gbeq + gcross + gbcq);
        simulator().stampMatrix(getNode(0), getNode(1), -gcross - gbcq);
        simulator().stampMatrix(getNode(0), getNode(2), -gbeq);
        simulator().stampMatrix(getNode(1), getNode(0), -gbcq);
        simulator().stampMatrix(getNode(1), getNode(1), gbcq);
        simulator().stampMatrix(getNode(2), getNode(0), -gbeq - gcross);
        simulator().stampMatrix(getNode(2), getNode(1), gcross);
        simulator().stampMatrix(getNode(2), getNode(2), gbeq);
        simulator().stampRightSide(getNode(0), -pnp * (chargeBE.source + chargeBC.source));
        simulator().stampRightSide(getNode(1), pnp * chargeBC.source);
        simulator().stampRightSide(getNode(2), pnp * chargeBE.source);
    }

    /** The charge the transistor has at these voltages: those before the first step, a load or a change of the model. */
    private void startCharge(double vbe, double vbc) {
        double highest = vcrit + 10 * vt;
        vbe = Math.min(vbe, highest);
        vbc = Math.min(vbc, highest);
        TransistorModel m = model;
        double forward = m.satCur * (Math.exp(vbe / (vt * m.emissionCoeffF)) - 1);
        double reverse = m.satCur * (Math.exp(vbc / (vt * m.emissionCoeffR)) - 1);
        double q1 = 1 / (1 - m.invEarlyVoltF * vbc - m.invEarlyVoltR * vbe);
        double qb = q1 * (1 + Math.sqrt(Math.max(0, 1 + 4 * (m.invRollOffF * forward + m.invRollOffR * reverse)))) / 2;
        double transit = m.transitTimeF > 0 && vbe > 0 && Math.abs(qb) > 1e-30 ? m.transitTimeF * forward / qb : 0;
        chargeBE.start(StoredCharge.depletionCharge(vbe, m.junctionCapBE, m.junctionPotBE, m.junctionGradBE) + transit);
        chargeBC.start(StoredCharge.depletionCharge(vbc, m.junctionCapBC, m.junctionPotBC, m.junctionGradBC)
                + m.transitTimeR * reverse);
    }

    /** Keeps the charges of the finished step and adds the currents into them to those of the posts. */
    private void finishCharge() {
        if (!storesCharge()) {
            forgetCharge();
            return;
        }
        if (!chargeBE.isStarted())
            return;
        double vbe = pnp * (getNodeVoltage(0) - getNodeVoltage(2));
        double vbc = pnp * (getNodeVoltage(0) - getNodeVoltage(1));
        double ibe = pnp * chargeBE.finishStep(vbe, vbc);
        double ibc = pnp * chargeBC.finishStep(vbc, 0);
        ib += ibe + ibc;
        ic -= ibc;
        ie -= ibe;
    }

    @Override
    public String getScopeText(int x) {
        String t = "";
        switch (x) {
            case Scope.VAL_IB:
                t = "Ib";
                break;
            case Scope.VAL_IC:
                t = "Ic";
                break;
            case Scope.VAL_IE:
                t = "Ie";
                break;
            case Scope.VAL_VBE:
                t = "Vbe";
                break;
            case Scope.VAL_VBC:
                t = "Vbc";
                break;
            case Scope.VAL_VCE:
                t = "Vce";
                break;
            case Scope.VAL_POWER:
                t = "P";
                break;
        }
        return Locale.LS("transistor") + ", " + t;
    }

    public void getInfo(String arr[]) {
        arr[0] = Locale.LS("transistor") + ((pnp == -1) ? " (PNP)" : " (NPN)");
        arr[1] = model.name + ", \u03b2=" + showFormat(beta); // a line of its own: the info box is narrow
        double vbc = getNodeVoltage(0) - getNodeVoltage(1);
        double vbe = getNodeVoltage(0) - getNodeVoltage(2);
        double vce = getNodeVoltage(1) - getNodeVoltage(2);
        if (vbc * pnp > .2)
            arr[2] = vbe * pnp > .2 ? "saturation" : "reverse active";
        else
            arr[2] = vbe * pnp > .2 ? "fwd active" : "cutoff";
        arr[2] = Locale.LS(arr[2]);
        arr[3] = "Ic = " + getCurrentText(ic);
        arr[4] = "Ib = " + getCurrentText(ib);
        arr[5] = "Vbe = " + getVoltageText(vbe);
        arr[6] = "Vbc = " + getVoltageText(vbc);
        arr[7] = "Vce = " + getVoltageText(vce);
        arr[8] = "P = " + getUnitText(getPower(), "W");
    }

    public double getScopeValue(int x) {
        switch (x) {
            case Scope.VAL_IB:
                return ib;
            case Scope.VAL_IC:
                return ic;
            case Scope.VAL_IE:
                return ie;
            case Scope.VAL_VBE:
                return getNodeVoltage(0) - getNodeVoltage(2);
            case Scope.VAL_VBC:
                return getNodeVoltage(0) - getNodeVoltage(1);
            case Scope.VAL_VCE:
                return getNodeVoltage(1) - getNodeVoltage(2);
            case Scope.VAL_POWER:
                return getPower();
        }
        return 0;
    }

    public int getScopeUnits(int x) {
        switch (x) {
            case Scope.VAL_IB:
            case Scope.VAL_IC:
            case Scope.VAL_IE:
                return Scope.UNITS_A;
            case Scope.VAL_POWER:
                return Scope.UNITS_W;
            default:
                return Scope.UNITS_V;
        }
    }

    Vector<TransistorModel> models;

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Beta/hFE", beta, 10, 1000).
                    setDimensionless();
        if (n == 1) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Swap E/C", (flags & FLAG_FLIP) != 0);
            return ei;
        }
        if (n == 2) {
            EditInfo ei = EditInfo.createCheckbox("Draw Circle", hasCircle());
            return ei;
        }
        if (n == 3) {
            EditInfo ei = new EditInfo("Model", 0, -1, -1);
            models = TransistorModel.getModelList();
            ei.choice = new Choice();
            int i;
            for (i = 0; i != models.size(); i++) {
                TransistorModel dm = models.get(i);
                ei.choice.add(dm.getDescription());
                if (dm == model)
                    ei.choice.select(i);
            }
            return ei;
        }
        if (n == 4) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Create New Model"));
            return ei;
        }
        if (n == 5) {
            if (model.readOnly)
                return null;
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.button = new Button(Locale.LS("Edit Model"));
            return ei;
        }
        return null;
    }

    public void newModelCreated(TransistorModel tm) {
        model = tm;
        modelName = model.name;
        setup();
    }


    public void setEditValue(int n, EditInfo ei) {
        if (n == 0) {
            beta = ei.value;
            setup();
        }
        if (n == 1) {
            if (ei.checkbox.getState())
                flags |= FLAG_FLIP;
            else
                flags &= ~FLAG_FLIP;
            setPoints();
        }
        if (n == 2) {
            symbolFlags().transistor = ei.changeFlag(symbolFlags().transistor, FLAG_CIRCLE);
            symbolFlagsChanged();
            return;
        }
        if (n == 3) {
            model = models.get(ei.choice.getSelectedIndex());
            modelName = model.name;
            setup();
            ei.newDialog = true;
            return;
        }
        if (n == 4) {
            TransistorModel newModel = new TransistorModel(model);
            circuitDocument.getDialogManager().showEditTransistorModelDialog(newModel, this);
            return;
        }
        if (n == 5) {
            if (model.readOnly) {
                // probably never reached
                Window.alert(Locale.LS("This model cannot be modified.  Change the model name to allow customization."));
                return;
            }
            circuitDocument.getDialogManager().showEditTransistorModelDialog(model, null);
            return;
        }
    }

    void setBeta(double b) {
        beta = b;
        setup();
    }

    public void stepFinished() {
        loadedVoltages = null;
        finishCharge();
        // Huge currents can happen in idealized circuits; don't hard-stop.
        // Clamp and let the simulator's recovery mode add damping.
        if (Math.abs(ic) > 1e12 || Math.abs(ib) > 1e12 || Math.abs(ie) > 1e12) {
            simulator().converged = false;
            ic = Math.max(-1e12, Math.min(1e12, ic));
            ib = Math.max(-1e12, Math.min(1e12, ib));
            ie = Math.max(-1e12, Math.min(1e12, ie));
        }

        // if we needed to add a conductance to all junctions, this was a bad iteration.
        // If we have 5 of those in a row, give up
        int panicLevel = simulator().getConvergencePanicLevel();
        int badIterThresh = (panicLevel > 0) ? 20 : 100;
        if (unconvergedIters > badIterThresh)
            badIters++;
        else
            badIters = 0;
    }

    public void flipX(int c2, int count) {
        if (getX() == getX2())
            flags ^= FLAG_FLIP;
        super.flipX(c2, count);
    }

    public void flipY(int c2, int count) {
        if (getY() == getY2())
            flags ^= FLAG_FLIP;
        super.flipY(c2, count);
    }

    public void flipXY(int xmy, int count) {
        flags ^= FLAG_FLIP;
        super.flipXY(xmy, count);
    }

    void setFlipped(boolean flip) {
        if (((flags & FLAG_FLIP) != 0) != flip)
            flags ^= FLAG_FLIP;
    }

    public boolean canViewInScope() {
        return true;
    }

    public double getCurrentIntoNode(int n) {
        if (n == 0)
            return -ib;
        if (n == 1)
            return -ic;
        return -ie;
    }

    @Override
    public String getJsonTypeName() {
        return pnp == 1 ? "TransistorNPN" : "TransistorPNP";
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] {"base", "collector", "emitter"};
    }

    @Override
    public boolean needsBias(int post) {
        return post == 0;
    }

    @Override
    public Point getJsonEndPoint() {
        // For transistor, point2 is not at any pin - it's a reference point
        // for calculating collector and emitter positions
        return new Point(getX2(), getY2());
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        if (!"default".equals(modelName)) {
            props.put("model", modelName);
        }
        if (beta != 100) {
            props.put("beta", beta);
        }
        return props;
    }

    /** Model name of the last setup that named no catalogue entry, else null. */
    private String unresolvedModelName;
    /** Model name before a JSON load set an unresolved one (what dropUnresolvedModel returns to). */
    private String fallbackModelName;

    // [SP_AGA_03_03] "Model names": `model` names a transistor model of the session catalogue
    @Override
    public String getJsonModelCatalogue(String key) {
        return "model".equals(key) ? "transistor" : super.getJsonModelCatalogue(key);
    }

    @Override
    public String getUnresolvedModelName() {
        return unresolvedModelName;
    }

    @Override
    public boolean retryUnresolvedModel() {
        if (unresolvedModelName == null || !TransistorModel.hasModel(unresolvedModelName)) {
            return unresolvedModelName == null;
        }
        modelName = unresolvedModelName;
        setup();
        return true;
    }

    @Override
    public void dropUnresolvedModel() {
        if (unresolvedModelName == null || fallbackModelName == null) {
            return;
        }
        TransistorModel.removeFallback(unresolvedModelName, model);
        modelName = fallbackModelName;
        model = null;
        setup();
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("model", "default");
        props.put("beta", 100.0);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        beta = getJsonDouble(properties, "beta", 100);
        String model = getJsonString(properties, "model", "default");
        if (model != null && !model.isEmpty()) {
            String before = modelName;
            modelName = CircuitModels.loadedName(ModelSpecCodec.TRANSISTOR, model);
            setup();
            fallbackModelName = unresolvedModelName != null ? before : null;
        }
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export transistor currents
        if (Double.isFinite(ib)) {
            state.put("ib", ib);
        }
        if (Double.isFinite(ic)) {
            state.put("ic", ic);
        }
        if (Double.isFinite(ie)) {
            state.put("ie", ie);
        }
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state != null) {
            ib = getJsonDouble(state, "ib", 0);
            ic = getJsonDouble(state, "ic", 0);
            ie = getJsonDouble(state, "ie", 0);
            setLoadedVoltages(getNodeVoltage(0) - getNodeVoltage(1), getNodeVoltage(0) - getNodeVoltage(2));
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.line(sheet.name("Q"), sheet.net(1), sheet.net(0), sheet.net(2),
                sheet.file.model("Q", model.name, pnp == 1 ? "NPN" : "PNP", model.getSpiceValues(beta)));
        return true;
    }
}
