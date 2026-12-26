package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.util.Locale;

// Test element to evaluate if constructing compound elements from individual transistors is feasible

// Iain Sharp, Feb 2017

public class DarlingtonElm extends CompositeElm {
    /** The collector and the emitter have changed sides. */
    static final int FLAG_FLIP = 2;

    private Polygon rectPoly, arrowPoly;
    private Point rect[], coll[], emit[], base, coll2[];
    private Point ptemp;

    private int pnp; // +1 for NPN, -1 for PNP;
    private double curcount_c, curcount_e, curcount_b;
    private static String modelString = "NTransistorElm 1 2 4\rNTransistorElm 4 2 3";
    private static int[] modelExternalNodes = { 1, 2, 3 };

    DarlingtonElm(CircuitDocument circuitDocument, int xx, int yy, boolean pnpflag) {
        super(circuitDocument, xx, yy, modelString, modelExternalNodes);
        pnp = (pnpflag) ? -1 : 1;
        ((TransistorElm) compElmList.get(0)).pnp = pnp;
        ((TransistorElm) compElmList.get(1)).pnp = pnp;
        noDiagonal = true;

    }

    public DarlingtonElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st, modelString, modelExternalNodes);
        pnp = parseInt(st.nextToken());
        noDiagonal = true;
    }

    public void reset() {
        super.reset();
        curcount_c = curcount_e = curcount_b = 0;
    }

    public int getDumpType() {
        return 400;
    }

    public String dump() {
        return dumpValues(super.dump(), pnp);
    }

    /** [SP_AGA_03_13] the pin letters B, C, E of a horizontal Darlington, transient: only while highlighted */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (highlighted && getDy() == 0) {
            Font f = unitsFont();
            int ds = sign(getDx());
            out.add(new TextPlacement("B", f, base.x - 10 * ds, base.y - 5).transientText(true));
            out.add(new TextPlacement("C", f, coll[0].x - 3 + 9 * ds, coll[0].y + 4).transientText(true));
            out.add(new TextPlacement("E", f, emit[0].x - 3 + 9 * ds, emit[0].y + 4).transientText(true));
        }
    }

    public void draw(Graphics g) {
        setBbox(geom().getPoint1(), geom().getPoint2(), 16);
        setPowerColor(g, true);
        // draw collector
        setVoltageColor(g, getNodeVoltage(1));
        drawThickLine(g, coll[0], coll[1]);
        drawThickLine(g, coll2[0], coll2[1]);
        drawThickLine(g, coll[0], coll2[0]);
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
        drawThickLine(g, geom().getPoint1(), base);
        // draw dots
        curcount_b = updateDotCount(getCurrentIntoNode(0), curcount_b);
        drawDots(g, base, geom().getPoint1(), curcount_b);
        curcount_c = updateDotCount(getCurrentIntoNode(1), curcount_c);
        drawDots(g, coll[1], coll[0], curcount_c);
        curcount_e = updateDotCount(getCurrentIntoNode(2), curcount_e);
        drawDots(g, emit[1], emit[0], curcount_e);
        // draw base rectangle
        setVoltageColor(g, getNodeVoltage(0));
        setPowerColor(g, true);
        g.fillPolygon(rectPoly);

        int _dy = getDy();
        int _dx = getDx();
        if ((needsHighlight() || circuitEditor().dragElm == this) && _dy == 0) {
            g.setColor(foregroundColor());
            paintTexts(g).paint(0);
        }
        drawPosts(g);
    }

    public void getInfo(String arr[]) {
        arr[0] = Locale.LS("darlington pair") + " (" + ((pnp == -1) ? "PNP)" : "NPN)");
        double vbc = getNodeVoltage(0) - getNodeVoltage(1);
        double vbe = getNodeVoltage(0) - getNodeVoltage(2);
        double vce = getNodeVoltage(1) - getNodeVoltage(2);
        arr[1] = "Ic = " + getCurrentText(-getCurrentIntoNode(1));
        arr[2] = "Ib = " + getCurrentText(-getCurrentIntoNode(0));
        arr[3] = "Vbe = " + getVoltageText(vbe);
        arr[4] = "Vbc = " + getVoltageText(vbc);
        arr[5] = "Vce = " + getVoltageText(vce);
    }

    public void setPoints() {
        super.setPoints();
        double dn = getDn();
        int dsign = getDsign();
        int hs = 16;
        // the side of the collector
        int side = hasFlag(FLAG_FLIP) ? -dsign * pnp : dsign * pnp;
        int hs2 = hs * side;
        // calc collector, emitter posts
        coll = newPointArray(2);
        coll2 = newPointArray(2);
        emit = newPointArray(2);
        interpPoint2(geom().getPoint1(), geom().getPoint2(), coll[0], emit[0], 1, hs2);
        coll2[0] = interpPoint(geom().getPoint1(), geom().getPoint2(), 1, hs2 - 5 * side);
        // calc rectangle edges
        rect = newPointArray(4);
        interpPoint2(geom().getPoint1(), geom().getPoint2(), rect[0], rect[1], 1 - 16 / dn, hs);
        interpPoint2(geom().getPoint1(), geom().getPoint2(), rect[2], rect[3], 1 - 13 / dn, hs);
        // calc points where collector/emitter leads contact rectangle
        interpPoint2(geom().getPoint1(), geom().getPoint2(), coll[1], emit[1], 1 - 13 / dn, 6 * side);
        coll2[1] = interpPoint(geom().getPoint1(), geom().getPoint2(), 1 - 13 / dn, side);
        // calc point where base lead contacts rectangle
        base = new Point();
        interpPoint(geom().getPoint1(), geom().getPoint2(), base, 1 - 16 / dn);
        // rectangle
        rectPoly = createPolygon(rect[0], rect[2], rect[3], rect[1]);
        // arrow
        if (pnp == 1)
            arrowPoly = calcArrow(emit[1], emit[0], 8, 4);
        else {
            if (ptemp == null)
                ptemp = new Point();
            interpPoint(geom().getPoint1(), geom().getPoint2(), ptemp, 1 - 11 / dn, -5 * side);
            arrowPoly = calcArrow(emit[0], ptemp, 8, 4);
        }
        setPost(0, geom().getPoint1());
        setPost(1, coll[0]);
        setPost(2, emit[0]);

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

    @Override
    public String getJsonTypeName() {
        // [BL-DROP fix] Discriminate NPN/PNP to match the factory keys
        // (DarlingtonNPN / DarlingtonPNP). A flat Darlington name was unregistered
        // and silently dropped on JSON import. Mirrors TransistorElm.getJsonTypeName().
        return pnp == 1 ? "DarlingtonNPN" : "DarlingtonPNP";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("pnp", pnp == -1);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // The factory key (DarlingtonNPN/PNP) already selects polarity; honor "pnp" if present.
        int newPnp = getJsonBoolean(properties, "pnp", pnp == -1) ? -1 : 1;
        if (newPnp != pnp) {
            pnp = newPnp;
            ((TransistorElm) compElmList.get(0)).pnp = pnp;
            ((TransistorElm) compElmList.get(1)).pnp = pnp;
        }
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "base", "collector", "emitter" };
    }

    @Override
    public boolean needsBias(int post) {
        return post == 0;
    }
}
