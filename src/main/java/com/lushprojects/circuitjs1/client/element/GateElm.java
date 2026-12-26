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

import java.util.List;
import java.util.ArrayList;
import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public abstract class GateElm extends CircuitElm {
    final int FLAG_SMALL = 1 << 0;
    final int FLAG_SCHMITT = 1 << 1;
    final int FLAG_INVERT_INPUTS = 1 << 2;
    /** [SP_ELC_02_07] The other of the two symbols of the same function. */
    final int FLAG_DEMORGAN = 1 << 3;
    int inputCount = 2;
    boolean lastOutput;
    double highVoltage;
    /** [SP_ELC_02_08] The time from a new input to the new output; 0: at once. */
    double propagationDelay;
    /** When the output will change, or -1: it is what the inputs ask for. */
    private double changeTime = -1;
    /** From a load to the first step: the time the output had left before its change, else -1. */
    private double loadedRemaining = -1;
    // those of the last finished step, for a step given up
    private boolean startOutput;
    private double startChangeTime = -1;
    public static double lastHighVoltage = 5;
    static boolean lastSchmitt = false;

    public GateElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        noDiagonal = true;
        inputCount = 2;

        // copy defaults from last gate edited
        highVoltage = lastHighVoltage;
        if (lastSchmitt)
            flags |= FLAG_SCHMITT;

        // Note: displaySettings() may not be available during factory registration
        // because circuitDocument is not yet set
        setSize(2); // default size
    }

    public GateElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                   StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        inputCount = parseInt(st.nextToken());
        double lastOutputVoltage = parseDouble(st.nextToken());
        noDiagonal = true;
        highVoltage = 5;
        try {
            highVoltage = parseDouble(st.nextToken());
        } catch (Exception e) {
        }
        lastOutput = lastOutputVoltage > highVoltage * .5;
        setSize((f & FLAG_SMALL) != 0 ? 1 : 2);
        allocNodes();
        setupVolts();
        // so that a dump before the first step writes the loaded output again
        setNodeVoltageDirect(inputCount, lastOutputVoltage);
        double[] delay = readSavedState(st, 1);
        if (delay != null) {
            propagationDelay = Math.max(0, delay[0]);
            double[] remaining = readSavedState(st, 1);
            if (remaining != null)
                loadedRemaining = remaining[0];
        }
    }

    boolean isInverting() {
        return false;
    }

    int gsize, gwidth, gwidth2, gheight, hs2;

    void setSize(int s) {
        gsize = s;
        gwidth = 7 * s;
        gwidth2 = 14 * s;
        gheight = 8 * s;
        flags &= ~FLAG_SMALL;
        flags |= (s == 1) ? FLAG_SMALL : 0;
    }

    public String dump() {
        String line = dumpValues(super.dump(), inputCount, getNodeVoltage(inputCount), highVoltage);
        if (propagationDelay <= 0)
            return line;
        line = dumpValues(line, propagationDelay);
        double remaining = getRemaining();
        return remaining < 0 ? line : dumpValues(line, remaining);
    }

    Point inPosts[], inGates[];
    boolean inputStates[];
    int ww;

    public void setPoints() {
        super.setPoints();
        double dn = getDn();
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        if (dn > 150 && this == circuitEditor().dragElm)
            setSize(2);
        int hs = gheight;
        int i;
        ww = gwidth2; // was 24
        if (ww > dn / 2)
            ww = (int) (dn / 2);
        if (hasOutputCircle() && ww + 8 > dn / 2)
            ww = (int) (dn / 2 - 8);
        calcLeads(ww * 2);
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        inPosts = new Point[inputCount];
        inGates = new Point[inputCount];
        hs2 = gwidth * (inputCount / 2 + 1);
        int i0 = -inputCount / 2;
        if (hasFlag(FLAG_INVERT_INPUTS) != isDeMorgan())
            icircles = new Point[inputCount];
        else
            icircles = null;
        for (i = 0; i != inputCount; i++, i0++) {
            if (i0 == 0 && (inputCount & 1) == 0)
                i0++;
            double back = getBackPosition(hs * i0);
            inPosts[i] = interpPoint(point1, point2, 0, hs * i0);
            inGates[i] = interpPoint(lead1, lead2, icircles != null ? back - 8 / (ww * 2.) : getLeadAdjustment(i), hs * i0);
            if (icircles != null)
                icircles[i] = interpPoint(lead1, lead2, back - 4 / (ww * 2.), hs * i0);
        }
        setBbox(point1, point2, hs2);
        if (hasSchmittInputs())
            schmittPoly = getSchmittPolygon(gsize, .47f);
        layoutBody();
    }

    /** The body is that of an AND gate (flat back, round front), else that of an OR gate. */
    abstract boolean isAndFunction();

    /** @return whether the gate has a second symbol; XOR and XNOR have none */
    boolean hasDeMorganSymbol() {
        return true;
    }

    /**
     * [SP_ELC_02_07] Drawn by De Morgan's rule: AND and OR change places, and so do the circles at
     * every input and at the output. The function of the gate stays.
     */
    boolean isDeMorgan() {
        return hasDeMorganSymbol() && hasFlag(FLAG_DEMORGAN);
    }

    boolean isDrawnAsAnd() {
        return isAndFunction() != isDeMorgan();
    }

    boolean hasOutputCircle() {
        return isInverting() != isDeMorgan();
    }

    private Point[] bodyPoints;

    private void layoutBody() {
        ElmGeometry geom = geom();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        if (useEuroGates()) {
            createEuroGatePolygon();
        } else if (isDrawnAsAnd()) {
            // 0=topleft, 1 = top of curve, 2 = center, 3=bottom of curve,
            // 4 = bottom left
            if (bodyPoints == null || bodyPoints.length != 5)
                bodyPoints = newPointArray(5);
            interpPoint2(lead1, lead2, bodyPoints[0], bodyPoints[4], 0, hs2);
            interpPoint2(lead1, lead2, bodyPoints[1], bodyPoints[3], .5, hs2);
            interpPoint(lead1, lead2, bodyPoints[2], .5);
            gatePoly = createPolygon(bodyPoints);
        } else {
            // 0 - top left, 1 - start of top curve, 2 - control point for top curve
            // 3 - right, 4 - control point for bottom curve, 5 - start of bottom curve,
            // 6 - bottom right, 7 - control point for left curve
            if (bodyPoints == null || bodyPoints.length != 11)
                bodyPoints = newPointArray(11);
            interpPoint2(lead1, lead2, bodyPoints[0], bodyPoints[6], -.05, hs2);
            interpPoint2(lead1, lead2, bodyPoints[1], bodyPoints[5], .3, hs2);
            bodyPoints[3] = lead2;
            interpPoint2(lead1, lead2, bodyPoints[2], bodyPoints[4], .7, hs2 * .81);
            interpPoint(lead1, lead2, bodyPoints[7], .08); // was .15

            if (this instanceof XorGateElm) {
                double ww2 = (ww == 0) ? getDn() * 2 : ww * 2;
                interpPoint2(lead1, lead2, bodyPoints[8], bodyPoints[9], -.05 - 5 / ww2, hs2);
                interpPoint(lead1, lead2, bodyPoints[10], .08 - 5 / ww2);
            }
            gatePoly = createPolygon(bodyPoints);
        }
        if (hasOutputCircle()) {
            double dn = getDn();
            Point point1 = geom.getPoint1();
            Point point2 = geom.getPoint2();
            if (pcircle == null)
                pcircle = new Point();
            if (lead2 == null || lead2 == point1 || lead2 == point2) {
                lead2 = new Point();
                geom.setLead2(lead2);
            }
            interpPoint(point1, point2, pcircle, .5 + (ww + 4) / dn);
            interpPoint(point1, point2, lead2, .5 + (ww + 8) / dn);
        }
    }

    // Restore state if loading from file or volts is reallocated.
    void setupVolts() {
        int i;
        // We don't remember all the inputs, just the last output.
        // Fill inputs with something that keeps output the same.
        for (i = 0; i != inputCount; i++) {
            setNodeVoltageDirect(i, (lastOutput ^ isInverting()) ? highVoltage : 0);
        }
    }

    /** @return where the back of the body is at the height `y` from the middle, as a part of its length */
    private double getBackPosition(double y) {
        if (useEuroGates() || isDrawnAsAnd())
            return 0;
        // the curve of an OR gate, see layoutBody(): the corners at -.05, the middle at .0475
        return .0475 - .0975 * y * y / (hs2 * hs2);
    }

    double getLeadAdjustment(int ix) {
        if (useEuroGates() || isDrawnAsAnd())
            return 0;
        if (inputCount > 3 && (ix == 0 || ix == inputCount - 1))
            return -.05;
        if (inputCount > 7 && (ix == 1 || ix == inputCount - 2))
            return -.05;
        if (inputCount >= 12 && (ix == 2 || ix == inputCount - 3))
            return -.05;
        return 0;
    }

    void createEuroGatePolygon() {
        ElmGeometry geom = geom();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        Point pts[] = newPointArray(4);
        interpPoint2(lead1, lead2, pts[0], pts[1], 0, hs2);
        interpPoint2(lead1, lead2, pts[3], pts[2], 1, hs2);
        gatePoly = createPolygon(pts);
    }

    String getGateText() {
        return isDrawnAsAnd() ? "&" : "\u22651";
    }

    boolean useEuroGates() {
        return displaySettings().euroGates();
    }

    private void drawGatePolygon(Graphics g) {
        g.setLineWidth(3.0);
        g.beginPath();
        if (isDrawnAsAnd())
            addAndPath(g);
        else
            addOrPath(g);
        g.stroke();
        g.setLineWidth(1.0);
    }

    private void addAndPath(Graphics g) {
        int dx = getDx();
        int dy = getDy();
        int sdx = sign(dx);
        g.moveTo(gatePoly.xpoints[0], gatePoly.ypoints[0]);

        double ang1 = -Math.PI / 2 * sdx;
        double ang2 = Math.PI / 2 * sdx;
        boolean ccw = false;
        double rx = ww;
        double ry = hs2;
        if (dx == 0) {
            ang1 = (dy > 0) ? 0 : Math.PI;
            ang2 = (dy > 0) ? Math.PI : 0;
            rx = hs2;
            ry = ww;
        }
        g.ellipse(gatePoly.xpoints[2], gatePoly.ypoints[2], rx, ry, 0, ang1, ang2, ccw);
        g.lineTo(gatePoly.xpoints[4], gatePoly.ypoints[4]);
        g.closePath();
    }

    private void addOrPath(Graphics g) {
        g.moveTo(gatePoly.xpoints[0], gatePoly.ypoints[0]);
        g.lineTo(gatePoly.xpoints[1], gatePoly.ypoints[1]);
        g.bezierCurveTo(
                gatePoly.xpoints[2], gatePoly.ypoints[2],
                gatePoly.xpoints[2], gatePoly.ypoints[2],
                gatePoly.xpoints[3], gatePoly.ypoints[3]);
        g.bezierCurveTo(
                gatePoly.xpoints[4], gatePoly.ypoints[4],
                gatePoly.xpoints[4], gatePoly.ypoints[4],
                gatePoly.xpoints[5], gatePoly.ypoints[5]);
        g.lineTo(gatePoly.xpoints[6], gatePoly.ypoints[6]);
        g.bezierCurveTo(
                gatePoly.xpoints[7], gatePoly.ypoints[7],
                gatePoly.xpoints[7], gatePoly.ypoints[7],
                gatePoly.xpoints[0], gatePoly.ypoints[0]);
        g.closePath();

        if (this instanceof XorGateElm) {
            g.moveTo(gatePoly.xpoints[8], gatePoly.ypoints[8]);
            g.bezierCurveTo(
                    gatePoly.xpoints[10], gatePoly.ypoints[10],
                    gatePoly.xpoints[10], gatePoly.ypoints[10],
                    gatePoly.xpoints[9], gatePoly.ypoints[9]);
        }
    }

    /** [SP_AGA_03_13] the IEC gate text above the middle, with euro gates */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (useEuroGates()) {
            Point center = new Point();
            interpPoint(geom().getPoint1(), geom().getPoint2(), center, .5);
            layoutCentered(out, getGateText(), center.x, center.y - 6 * gsize, true, unitsFont(), 0);
        }
    }

    public void draw(Graphics g) {
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        Point lead2 = geom.getLead2();
        int i;
        for (i = 0; i != inputCount; i++) {
            setVoltageColor(g, getNodeVoltage(i));
            drawThickLine(g, inPosts[i], inGates[i]);
        }
        setVoltageColor(g, getNodeVoltage(inputCount));
        drawThickLine(g, lead2, point2);
        g.setColor(needsHighlight() ? selectColor() : elementColor());
        if (useEuroGates()) {
            drawThickPolygon(g, gatePoly);
            paintTexts(g).paint(0);
        } else
            drawGatePolygon(g);
        g.setLineWidth(2);
        if (hasSchmittInputs())
            drawPolygon(g, schmittPoly);
        g.setLineWidth(1);
        if (hasOutputCircle())
            drawThickCircle(g, pcircle.x, pcircle.y, 3);
        if (icircles != null)
            for (i = 0; i != inputCount; i++)
                drawThickCircle(g, icircles[i].x, icircles[i].y, 3);
        curcount = updateDotCount(current, curcount);
        drawDots(g, lead2, point2, curcount);
        drawPosts(g);
    }

    Polygon gatePoly, schmittPoly;
    Point pcircle, icircles[];

    @Override
    public Point getDropSize() {
        return new Point(96, 0);
    }

    public int getPostCount() {
        return inputCount + 1;
    }

    public Point getPost(int n) {
        if (n == inputCount)
            return geom().getPoint2();
        return inPosts[n];
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    abstract String getGateName();

    public void getInfo(String arr[]) {
        arr[0] = getGateName();
        arr[1] = "Vout = " + getVoltageText(getNodeVoltage(inputCount));
        arr[2] = "Iout = " + getCurrentText(getCurrent());
        if (propagationDelay > 0)
            arr[3] = Locale.LS("delay = ") + getUnitText(propagationDelay, "s");
    }

    public void stamp() {
        simulator().stampVoltageSource(0, getNode(inputCount), voltSource);
    }

    boolean hasSchmittInputs() {
        return (flags & FLAG_SCHMITT) != 0;
    }

    boolean getInput(int x) {
        boolean high = !hasFlag(FLAG_INVERT_INPUTS);
        if (!hasSchmittInputs())
            return (getNodeVoltage(x) > highVoltage * .5) ? high : !high;
        // here, not in setPoints(), which a gate inside a subcircuit never gets
        if (inputStates == null || inputStates.length != inputCount)
            inputStates = new boolean[inputCount];
        boolean res = getNodeVoltage(x) > highVoltage * (inputStates[x] ? .35 : .55);
        inputStates[x] = res;
        return res ? high : !high;
    }

    abstract boolean calcFunction();

    int oscillationCount;
    double lastTime;

    public void reset() {
        super.reset();
        lastOutput = false;
        oscillationCount = 0;
        lastTime = 0;
        inputStates = null;
        changeTime = startChangeTime = loadedRemaining = -1;
    }

    /** @return the output the present inputs ask for */
    private boolean calcOutput() {
        return calcFunction() != isInverting();
    }

    /** @return the time until the output changes, -1 when no change is on its way */
    private double getRemaining() {
        if (loadedRemaining >= 0)
            return loadedRemaining;
        return changeTime < 0 ? -1 : Math.max(0, changeTime - simulator().t);
    }

    /**
     * [SP_ELC_02_08] With a delay the output is that of a source with a known value during a step: it
     * changes in the step that ends nearest to the time of the change, at the earliest in the step
     * after that of the input.
     */
    @Override
    public void startIteration() {
        if (loadedRemaining >= 0) {
            changeTime = simulator().t + loadedRemaining;
            loadedRemaining = -1;
        }
        startOutput = lastOutput;
        startChangeTime = changeTime;
        if (propagationDelay <= 0 || changeTime < 0 || isDcAnalysis())
            return;
        CircuitSimulator simulator = simulator();
        if (simulator.t + simulator.timeStep * 1.5 > changeTime) {
            lastOutput = !lastOutput;
            changeTime = -1;
        }
    }

    @Override
    public void stepFailed() {
        if (propagationDelay > 0) {
            lastOutput = startOutput;
            changeTime = startChangeTime;
        }
    }

    /** An input that goes back before the delay is over leaves no trace: the output does not change. */
    @Override
    public void stepFinished() {
        if (propagationDelay <= 0 || isDcAnalysis()) {
            changeTime = -1;
            return;
        }
        if (calcOutput() == lastOutput)
            changeTime = -1;
        else if (changeTime < 0)
            changeTime = simulator().t + propagationDelay;
    }

    public void doStep() {
        CircuitSimulator simulator = simulator();
        if (propagationDelay > 0) {
            if (isDcAnalysis())
                lastOutput = calcOutput();
            simulator.updateVoltageSource(0, getNode(inputCount), voltSource, lastOutput ? highVoltage : 0);
            return;
        }

        boolean f = calcOutput();
        if (lastTime != simulator.t) {
            // detect oscillation (using same strategy as Atanua)
            if (lastOutput == !f) {
                if (oscillationCount++ > 50) {
                    // output is oscillating too much, randomly leave output the same
                    oscillationCount = 0;
                    if (simulator.solverRandom(10) > 5)
                        f = lastOutput;
                }
            } else
                oscillationCount = 0;

            lastOutput = f;
            lastTime = simulator.t;
        }

        double res = f ? highVoltage : 0;
        simulator.updateVoltageSource(0, getNode(inputCount), voltSource, res);
    }

    @Override
    double getLogicVoltage() {
        return highVoltage;
    }

    @Override
    void setLogicVoltage(double voltage) {
        highVoltage = voltage;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("# of Inputs", inputCount, 1, 8).
                    setDimensionless();
        if (n == 1)
            return new EditInfo("High Logic Voltage", highVoltage, 1, 10);
        if (n == 2)
            return EditInfo.createCheckbox("Schmitt Inputs", hasSchmittInputs());
        if (n == 3)
            return EditInfo.createCheckbox("Invert Inputs", hasFlag(FLAG_INVERT_INPUTS));
        if (n == 4)
            return new EditInfo("Propagation Delay (s)", propagationDelay, 0, 0);
        if (n == 5 && hasDeMorganSymbol())
            return EditInfo.createCheckbox("De Morgan Symbol", isDeMorgan());
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value >= 1) {
            inputCount = (int) ei.value;
            allocNodes();
            setupVolts();
            setPoints();
        }
        if (n == 1)
            highVoltage = lastHighVoltage = ei.value;
        if (n == 2) {
            if (ei.checkbox.getState())
                flags |= FLAG_SCHMITT;
            else
                flags &= ~FLAG_SCHMITT;
            lastSchmitt = hasSchmittInputs();
            setPoints();
        }
        if (n == 3) {
            flags = ei.changeFlag(flags, FLAG_INVERT_INPUTS);
            setPoints();
        }
        if (n == 4 && ei.value >= 0)
            setPropagationDelay(ei.value);
        if (n == 5) {
            flags = ei.changeFlag(flags, FLAG_DEMORGAN);
            setPoints();
        }
    }

    /** A change on its way waits no longer than the new delay. */
    private void setPropagationDelay(double delay) {
        propagationDelay = delay;
        double latest = simulator().t + delay;
        changeTime = Math.min(changeTime, latest);
        startChangeTime = Math.min(startChangeTime, latest);
        loadedRemaining = Math.min(loadedRemaining, delay);
    }

    // there is no current path through the gate inputs, but there
    // is an indirect path through the output to ground.
    public boolean getConnection(int n1, int n2) {
        return false;
    }

    @Override
    public boolean needsBias(int post) {
        return post < inputCount;
    }

    @Override
    public boolean isIdealOutput(int n) {
        return n == inputCount;
    }

    public boolean hasGroundConnection(int n1) {
        return (n1 == inputCount);
    }

    public double getCurrentIntoNode(int n) {
        if (n == inputCount)
            return current;
        return 0;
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
        props.put("input_count", inputCount);
        props.put("high_voltage", getJsonUnitText(highVoltage, "V"));
        if (hasSchmittInputs()) {
            props.put("schmitt", true);
        }
        if (hasFlag(FLAG_INVERT_INPUTS)) {
            props.put("invert_inputs", true);
        }
        if (propagationDelay > 0) {
            props.put("propagation_delay", getJsonUnitText(propagationDelay, "s"));
        }
        if (isDeMorgan()) {
            props.put("de_morgan_symbol", true);
        }
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("schmitt", false);
        props.put("invert_inputs", false);
        props.put("propagation_delay", getJsonUnitText(0, "s"));
        if (hasDeMorganSymbol())
            props.put("de_morgan_symbol", false);
        return props;
    }

    @Override
    public String[] getJsonPinNames() {
        String[] names = new String[inputCount + 1];
        for (int i = 0; i < inputCount; i++) {
            names[i] = "in" + (i + 1);
        }
        names[inputCount] = "out";
        return names;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        super.applyJsonProperties(props);
        
        // Parse input count
        inputCount = getJsonInt(props, "input_count", 2);
        if (inputCount < 1) inputCount = 2;
        
        // Parse high voltage
        highVoltage = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
            getJsonString(props, "high_voltage", "5 V"));
        
        // Schmitt / inverted inputs flags (a present false clears the bit)
        applyJsonFlagProperty(props, "schmitt", FLAG_SCHMITT);
        applyJsonFlagProperty(props, "invert_inputs", FLAG_INVERT_INPUTS);
        applyJsonFlagProperty(props, "de_morgan_symbol", FLAG_DEMORGAN);
        propagationDelay = Math.max(0, getJsonDouble(props, "propagation_delay", propagationDelay));
        
        allocNodes();
        setupVolts();
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (propagationDelay > 0)
            state.put("remaining", getRemaining());
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (propagationDelay > 0) {
            lastOutput = getNodeVoltage(inputCount) > highVoltage * .5;
            loadedRemaining = getJsonDouble(state, "remaining", -1);
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        List<String> body = new ArrayList<>();
        String[] pins = new String[inputCount + 1];
        String[] levels = new String[inputCount];
        for (int i = 0; i != inputCount; i++) {
            pins[i] = "i" + (i + 1);
            levels[i] = hasSchmittInputs() ? sheet.hysteresisInput(pins[i], .35 * highVoltage, .55 * highVoltage, highVoltage, body)
                    : SpiceSheet.level("V(" + pins[i] + ")", SpiceSheet.value(highVoltage / 2), highVoltage);
            if (hasFlag(FLAG_INVERT_INPUTS)) {
                levels[i] = "(1-" + levels[i] + ")";
            }
        }
        pins[inputCount] = "y";
        String output = getSpiceFunction(levels);
        if (isInverting()) {
            output = "(1-" + output + ")";
        }
        body.addAll(sheet.logicOutput("y", SpiceSheet.value(highVoltage) + "*" + output, propagationDelay));
        sheet.instance(SpiceSheet.clean(getJsonTypeName()).toLowerCase() + inputCount,
                inputCount + "-input " + getGateName() + ", " + SpiceSheet.value(highVoltage) + " V logic", pins, body);
        return true;
    }

    /** {@link #calcFunction} for levels from 0 to 1. */
    abstract String getSpiceFunction(String[] inputs);
}
