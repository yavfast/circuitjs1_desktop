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
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class OpAmpElm extends CircuitElm {
    int opsize, opheight, opwidth, opaddtext;
    double maxOut, minOut, gain, gbw;
    boolean reset;
    final int FLAG_SWAP = 1;
    final int FLAG_SMALL = 2;
    final int FLAG_LOWGAIN = 4;
    final int FLAG_GAIN = 8;

    public OpAmpElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        noDiagonal = true;
        maxOut = getDefaultMaxOut();
        minOut = getDefaultMinOut();
        gbw = 1e6;
        flags = FLAG_GAIN; // need to do this before setSize()
        gain = 100000;
        // Note: displaySettings() may not be available during factory registration
        // because circuitDocument is not yet set
        setSize(2); // default size
    }

    public OpAmpElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        maxOut = getDefaultMaxOut();
        minOut = getDefaultMinOut();
        // GBW has no effect in this version of the simulator, but we
        // retain it to keep the file format the same
        gbw = 1e6;
        gain = 100000; // of an old line that has FLAG_GAIN but no gain
        try {
            maxOut = parseDouble(st.nextToken(), maxOut);
            minOut = parseDouble(st.nextToken(), minOut);
            gbw = parseDouble(st.nextToken());
            setNodeVoltageDirect(0, parseDouble(st.nextToken()));
            setNodeVoltageDirect(1, parseDouble(st.nextToken()));
            gain = parseDouble(st.nextToken());
        } catch (Exception e) {
        }
        noDiagonal = true;
        setSize((f & FLAG_SMALL) != 0 ? 1 : 2);
        setGain();
    }

    double getDefaultMaxOut() {
        return 15;
    }

    double getDefaultMinOut() {
        return -15;
    }

    @Override
    public String getIdPrefix() {
        return "U";
    }

    void setGain() {
        if ((flags & FLAG_GAIN) != 0)
            return;

        // gain of 100000 breaks e-amp-dfdx.txt
        // gain was 1000, but it broke amp-schmitt.txt
        gain = ((flags & FLAG_LOWGAIN) != 0) ? 1000 : 100000;
    }

    @Override
    protected int getDumpFlags() {
        // the dump always carries the gain token
        return super.getDumpFlags() | FLAG_GAIN;
    }

    public String dump() {
        flags = getDumpFlags();
        return dumpValues(super.dump(), maxOut, minOut, gbw, getNodeVoltage(0), getNodeVoltage(1), gain);
    }

    public boolean nonLinear() {
        return true;
    }

    /** [SP_AGA_03_13] the input signs in the triangle, in the sign font */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (textp == null || plusFont == null)
            return;
        layoutCentered(out, "-", textp[0].x, textp[0].y - 2, true, plusFont, 0);
        layoutCentered(out, "+", textp[1].x, textp[1].y, true, plusFont, 0);
    }

    public void draw(Graphics g) {
        setBbox(geom().getPoint1(), geom().getPoint2(), opheight * 2);
        setVoltageColor(g, getNodeVoltage(0));
        drawThickLine(g, in1p[0], in1p[1]);
        setVoltageColor(g, getNodeVoltage(1));
        drawThickLine(g, in2p[0], in2p[1]);
        setVoltageColor(g, getNodeVoltage(2));
        drawThickLine(g, geom().getLead2(), geom().getPoint2());
        g.setColor(needsHighlight() ? selectColor() : elementColor());
        setPowerColor(g, true);
        drawThickPolygon(g, triangle);
        // [SP_AGA_03_13] the sign font does not leak into the next element's texts
        g.save();
        paintTexts(g).paint(0);
        g.restore();
        curcount = updateDotCount(current, curcount);
        drawDots(g, geom().getPoint2(), geom().getLead2(), curcount);
        drawPosts(g);
    }

    public double getPower() {
        return getNodeVoltage(2) * current;
    }

    Point in1p[], in2p[], textp[];
    Polygon triangle;
    Font plusFont;
    private Point[] op_tris;

    void setSize(int s) {
        opsize = s;
        opheight = 8 * s;
        opwidth = 13 * s;
        flags = (flags & ~FLAG_SMALL) | ((s == 1) ? FLAG_SMALL : 0);
    }

    public void setPoints() {
        super.setPoints();
        double dn = getDn();
        int dsign = getDsign();
        if (dn > 150 && this == circuitEditor().dragElm)
            setSize(2);
        int ww = opwidth;
        if (ww > dn / 2)
            ww = (int) (dn / 2);
        calcLeads(ww * 2);
        int hs = opheight * dsign;
        if ((flags & FLAG_SWAP) != 0)
            hs = -hs;
        if (in1p == null)
            in1p = newPointArray(2);
        if (in2p == null)
            in2p = newPointArray(2);
        if (textp == null)
            textp = newPointArray(2);
        interpPoint2(geom().getPoint1(), geom().getPoint2(), in1p[0], in2p[0], 0, hs);
        interpPoint2(geom().getLead1(), geom().getLead2(), in1p[1], in2p[1], 0, hs);
        interpPoint2(geom().getLead1(), geom().getLead2(), textp[0], textp[1], .2, hs);
        if (op_tris == null)
            op_tris = newPointArray(2);
        interpPoint2(geom().getLead1(), geom().getLead2(), op_tris[0], op_tris[1], 0, hs * 2);
        triangle = createPolygon(op_tris[0], op_tris[1], geom().getLead2());
        plusFont = new Font("SansSerif", 0, opsize == 2 ? 14 : 10);
    }

    @Override
    public Point getDropSize() {
        return new Point(96, 0);
    }

    public int getPostCount() {
        return 3;
    }

    public Point getPost(int n) {
        return (n == 0) ? in1p[0] : (n == 1) ? in2p[0] : geom().getPoint2();
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    public void getInfo(String arr[]) {
        arr[0] = "op-amp";
        arr[1] = "V+ = " + getVoltageText(getNodeVoltage(1));
        arr[2] = "V- = " + getVoltageText(getNodeVoltage(0));
        // sometimes the voltage goes slightly outside range, to make
        // convergence easier. so we hide that here.
        double vo = Math.max(Math.min(getNodeVoltage(2), maxOut), minOut);
        arr[3] = "Vout = " + getVoltageText(vo);
        arr[4] = "Iout = " + getCurrentText(-current);
        arr[5] = "range = " + getVoltageText(minOut) + " to " +
                getVoltageText(maxOut);
    }

    // [SP_EOA_02_01] The output is an ideal voltage source up to this current (A). Past it the voltage sags
    // by OVERLOAD_RESISTANCE (ohms): an output that drives a P-N junction into another ideal source has
    // no finite solution otherwise. Iterations before convergence can pass hundreds of amperes in sound
    // circuits, hence the high limit.
    private static final double OVERLOAD_CURRENT = 1000;
    private static final double OVERLOAD_RESISTANCE = 1e-3;

    double lastvd;
    private int lastOverload; // sign of the output current when overloaded, else 0

    public void reset() {
        super.reset();
        lastvd = 0;
        lastOverload = 0;
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        int vn = simulator.nodeList.size() + voltSource;
        simulator.stampNonLinear(vn);
        simulator.stampMatrix(getNode(2), vn, 1);
    }

    public void doStep() {
        CircuitSimulator simulator = simulator();
        double vd = getNodeVoltage(1) - getNodeVoltage(0);
        double midpoint = (maxOut + minOut) * .5;
        // the current is the last iteration's, positive into the output
        int overload = current > OVERLOAD_CURRENT ? 1 : current < -OVERLOAD_CURRENT ? -1 : 0;
        // the overload moves the output off its ideal value, outside the rails when current is forced into it
        double idealOut = getNodeVoltage(2);
        if (overload != 0)
            idealOut -= OVERLOAD_RESISTANCE * (current - overload * OVERLOAD_CURRENT);
        if (Math.abs(lastvd - vd) > .1)
            simulator.converged = false;
        else if (idealOut > maxOut + .1 || idealOut < minOut - .1)
            simulator.converged = false;
        double x = 0;
        int vn = simulator().nodeList.size() + voltSource;
        double dx = 0;
        double maxAdj = maxOut - midpoint;
        double minAdj = minOut - midpoint;
        if (vd >= maxAdj / gain && (lastvd >= 0 || simulator.solverRandom(4) == 1)) {
            dx = 1e-4;
            x = maxOut - dx * maxAdj / gain;
        } else if (vd <= minAdj / gain && (lastvd <= 0 || simulator.solverRandom(4) == 1)) {
            dx = 1e-4;
            x = minOut - dx * minAdj / gain;
        } else {
            dx = gain;
            x = midpoint;
        }
        // System.out.println("opamp " + vd + " " + getNodeVoltage(2) + " " + dx + " " +
        // x + " " + lastvd + " " + sim.converged);

        // newton-raphson
        simulator().stampMatrix(vn, getNode(0), dx);
        simulator().stampMatrix(vn, getNode(1), -dx);
        simulator().stampMatrix(vn, getNode(2), 1);
        simulator().stampRightSide(vn, x);

        if (overload != lastOverload)
            simulator.converged = false;
        lastOverload = overload;
        if (overload != 0) {
            // Vout = x + r * (I - overload * OVERLOAD_CURRENT)
            simulator.stampMatrix(vn, vn, -OVERLOAD_RESISTANCE);
            simulator.stampRightSide(vn, -OVERLOAD_RESISTANCE * overload * OVERLOAD_CURRENT);
        }

        lastvd = vd;
        /*
         * if (sim.converged)
         * System.out.println((getNodeVoltage(1)-getNodeVoltage(0)) + " " +
         * getNodeVoltage(2) + " " + initvd);
         */
    }

    // there is no current path through the op-amp inputs, but there
    // is an indirect path through the output to ground.
    public boolean getConnection(int n1, int n2) {
        return false;
    }

    @Override
    public boolean needsBias(int post) {
        return post < 2;
    }

    @Override
    public boolean isIdealOutput(int n) {
        return n == 2;
    }

    public boolean hasGroundConnection(int n1) {
        return (n1 == 2);
    }

    double getVoltageDiff() {
        return getNodeVoltage(2) - getNodeVoltage(1);
    }

    int getDumpType() {
        return 'a';
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Max Output (V)", maxOut, 1, 20);
        if (n == 1)
            return new EditInfo("Min Output (V)", minOut, -20, 0);
        if (n == 2)
            return new EditInfo("Gain", gain, 10, 1000000);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            maxOut = ei.value;
        if (n == 1)
            minOut = ei.value;
        if (n == 2 && ei.value > 0)
            gain = ei.value;
    }

    public int getShortcut() {
        return 'a';
    }

    @Override
    public double getCurrentIntoNode(int n) {
        if (n == 2)
            return -current;
        return 0;
    }

    public void flipX(int c2, int count) {
        int dx0 = getDx();
        if (dx0 == 0)
            flags ^= FLAG_SWAP;
        super.flipX(c2, count);
    }

    public void flipY(int c2, int count) {
        int dy0 = getDy();
        if (dy0 == 0)
            flags ^= FLAG_SWAP;
        super.flipY(c2, count);
    }

    public void flipXY(int xmy, int count) {
        flags ^= FLAG_SWAP;
        super.flipXY(xmy, count);
    }

    @Override
    public String getJsonTypeName() {
        return "OpAmp";
    }

    /** The size follows the imported flags, as in the text constructor. */
    @Override
    public void applyJsonFlags(int jsonFlags) {
        super.applyJsonFlags(jsonFlags);
        setSize(hasFlag(FLAG_SMALL) ? 1 : 2);
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("gain", gain);
        props.put("max_output", getJsonUnitText(maxOut, "V"));
        props.put("min_output", getJsonUnitText(minOut, "V"));
        if (gbw != 1e6) {
            props.put("gbw", getJsonUnitText(gbw, "Hz"));
        }
        if ((flags & FLAG_SWAP) != 0) {
            props.put("swap_inputs", true);
        }
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("gbw", getJsonUnitText(1e6, "Hz"));
        props.put("swap_inputs", false);
        return props;
    }

    @Override
    public String getJsonPropertyNote(String key) {
        return "gbw".equals(key)
                ? "Kept in the file; the simulation does not use it. OpAmpReal limits the bandwidth and the slew rate."
                : super.getJsonPropertyNote(key);
    }

    // [SP_AGA_DEC_06] post 0 is the inverting input whatever FLAG_SWAP (which only mirrors the drawing)
    @Override
    public String[] getJsonPinNames() {
        return new String[] { "in-", "in+", "out" };
    }

    @Override
    public Point getJsonStartPoint() {
        // For OpAmp, point1 is not at any pin - it's a reference point
        // for calculating in+/in- positions
        return new Point(getX(), getY());
    }

    @Override
    public Point getJsonEndPoint() {
        // For OpAmp, point2 = out position, but out is not the second pin
        // (second pin is in+), so we need to export it
        return new Point(getX2(), getY2());
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        super.applyJsonProperties(props);

        // Parse gain
        gain = getJsonDouble(props, "gain", 100000);
        flags |= FLAG_GAIN;

        // Parse max/min output
        maxOut = getJsonDouble(props, "max_output", getDefaultMaxOut());
        minOut = getJsonDouble(props, "min_output", getDefaultMinOut());

        // Parse GBW if present
        if (props.containsKey("gbw")) {
            gbw = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
                    getJsonString(props, "gbw", "1 MHz"));
        }

        // Parse swap inputs
        applyJsonFlagProperty(props, "swap_inputs", FLAG_SWAP);
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export op-amp state
        if (Double.isFinite(lastvd)) {
            state.put("lastvd", lastvd);
        }
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> stateMap) {
        super.applyJsonState(stateMap);
        if (stateMap != null) {
            lastvd = getJsonDouble(stateMap, "lastvd", 0);
        }
    }

    /** From this gain on the bend of tanh near the limits is less than 1 mV at the inputs, and SPICE settles better. */
    private static final double SPICE_SMOOTH_GAIN = 2e4;

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        String difference = SpiceSheet.voltage(sheet.net(1)) + "-" + SpiceSheet.voltage(sheet.net(0));
        if (gain < SPICE_SMOOTH_GAIN) {
            sheet.line(sheet.name("B"), sheet.net(2), "0", "V=min(max(" + SpiceSheet.value((maxOut + minOut) / 2) + "+" + SpiceSheet.value(gain) + "*(" + difference + "),"
                    + SpiceSheet.value(minOut) + ")," + SpiceSheet.value(maxOut) + ")");
            return true;
        }
        double middle = (maxOut + minOut) / 2;
        double half = (maxOut - minOut) / 2;
        sheet.line(sheet.name("B"), sheet.net(2), "0", "V=" + SpiceSheet.value(middle) + "+" + SpiceSheet.value(half) + "*tanh("
                + SpiceSheet.value(gain / half) + "*(" + difference + "))");
        return true;
    }
}
