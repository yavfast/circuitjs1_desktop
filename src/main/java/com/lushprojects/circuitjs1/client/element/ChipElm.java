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

import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public abstract class ChipElm extends CircuitElm {
    int csize, cspc, cspc2;
    int bits;
    double highVoltage;

    static final int FLAG_SMALL = 1;
    static final int FLAG_FLIP_X = 1 << 10;
    static final int FLAG_FLIP_Y = 1 << 11;
    static final int FLAG_FLIP_XY = 1 << 12;
    static final int FLAG_CUSTOM_VOLTAGE = 1 << 13;

    public ChipElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        if (needsBits())
            bits = defaultBitCount();
        highVoltage = 5;
        noDiagonal = true;
        setupPins();
        // Note: displaySettings() may not be available during factory registration
        // because circuitDocument is not yet set
        setSize(2); // default size
    }

    public ChipElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                   StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        if (needsBits())
            if (st.hasMoreTokens())
                bits = parseInt(st.nextToken());
            else
                bits = defaultBitCount();
        highVoltage = (hasCustomVoltage()) ? Double.parseDouble(st.nextToken()) : 5;
        noDiagonal = true;
        setupPins();
        setSize((f & FLAG_SMALL) != 0 ? 1 : 2);
        int i;
        for (i = 0; i != getPostCount(); i++) {
            if (pins == null)
                setNodeVoltageDirect(i, parseDouble(st.nextToken()));
            else if (pins[i].state) {
                double v = parseDouble(st.nextToken());
                setNodeVoltageDirect(i, v);
                pins[i].value = v > getThreshold();
            }
        }
        justLoaded = true;
    }

    boolean needsBits() {
        return false;
    }

    boolean hasCustomVoltage() {
        return (flags & FLAG_CUSTOM_VOLTAGE) != 0;
    }

    boolean isDigitalChip() {
        return true;
    }

    double getThreshold() {
        return highVoltage / 2;
    }

    int defaultBitCount() {
        return 4;
    }

    // Smallest bit count the "# of Bits" edit field accepts; JSON import clamps to it too.
    int minBitCount() {
        return 1;
    }

    void setSize(int s) {
        csize = s;
        cspc = 8 * s;
        cspc2 = cspc * 2;
        flags &= ~FLAG_SMALL;
        flags |= (s == 1) ? FLAG_SMALL : 0;
    }

    abstract void setupPins();

    public void draw(Graphics g) {
        drawChip(g);
    }

    /**
     * [SP_AGA_03_13] the pin names inside the chip, one group per pin (painted where each pin is
     * drawn): in the chip font, shrunk until the name fits the space beside its pin; names on
     * the west and east sides sit close to the edge; an over-bar marks an inverted pin
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (pins == null)
            return;
        int i;
        int n = Math.min(getPostCount(), pins.length);
        for (i = 0; i != n; i++) {
            Pin p = pins[i];
            if (p == null || p.text == null || p.textloc == null)
                continue;
            int fsz = 10 * csize;
            Font f = new Font("normal", 0, fsz);
            double availSpace = cspc * 2 - 8;
            // allow more space in a wide chip, up to the name of a vertical pin
            int freeColumns = getFreeColumns(p, n);
            if (flippedSizeX > 2 && freeColumns > 1) {
                String label = getInnerLabel();
                boolean besideLabel = label != null && Math.abs(p.textloc.y - labelY) < cspc;
                double labelWidth = besideLabel ? out.measureWidth(label, getInnerLabelFont(out)) * 2 / csize : 0;
                availSpace = Math.max(availSpace, Math.min(freeColumns * cspc2 - 8, getNameSpace(flippedSizeX, labelWidth) * csize / 2));
            }
            int sw = (int) out.measureWidth(p.text, f);
            // scale font down if it's too big
            while (sw > availSpace && fsz > 1) {
                fsz -= 1;
                f = new Font("normal", 0, fsz);
                sw = (int) out.measureWidth(p.text, f);
            }
            int asc = fsz;
            int tx;
            // put text closer to edge if it's on left or right.
            if (p.side == flippedXSide(SIDE_W))
                tx = p.textloc.x - (cspc - 5);
            else if (p.side == flippedXSide(SIDE_E))
                tx = p.textloc.x + (cspc - 5) - sw;
            else
                tx = p.textloc.x - sw / 2;
            TextPlacement t = new TextPlacement(p.text, f, tx, p.textloc.y + asc / 3).group(i);
            if (p.lineOver) {
                int ya = p.textloc.y - asc + asc / 3;
                t.overBar(tx, tx + sw, ya);
            }
            out.add(t);
        }
    }

    /** Font size of the pin names in a chip of the full size. */
    public static final int NAME_FONT_SIZE = 20;

    /**
     * The space of a name on the west or east side of a chip of the full size (32 pixels a column),
     * in pixels.
     *
     * @param label the width of a text in the middle of the same row, or 0
     */
    public static double getNameSpace(int columns, double label) {
        double narrow = 24;
        if (columns <= 2)
            return narrow;
        double half = 16 * columns - 8;
        return Math.max(narrow, label == 0 ? half : half - label / 2);
    }

    /** @return the text of the chip itself that is written in its middle, or null */
    String getInnerLabel() {
        return null;
    }

    /**
     * The font of {@link #getInnerLabel}: that of the pin names, shrunk until the text fits the box,
     * between the names in its row; a small one between two rows of names or beside the name of a
     * vertical pin.
     */
    Font getInnerLabelFont(TextLayout out) {
        boolean hasNeighbours = false, betweenRows = false;
        for (Pin p : pins) {
            int distance = p == null || p.textloc == null ? cspc2 : Math.abs(p.textloc.y - labelY);
            hasNeighbours |= distance < cspc && !isVertical(p);
            betweenRows |= distance == cspc || distance < cspc && isVertical(p);
        }
        double space = flippedSizeX * cspc2 - 4 * csize - (hasNeighbours ? 2 * (cspc2 - 8) : 0);
        int size = (betweenRows ? 6 : 10) * csize;
        while (size > 5 * csize && out.measureWidth(getInnerLabel(), new Font("normal", 0, size)) > space)
            size--;
        return new Font("normal", 0, size);
    }

    private static boolean isVertical(Pin p) {
        return p.side == SIDE_N || p.side == SIDE_S;
    }

    /**
     * @return the columns from the side of the chip to the next name of a vertical pin in the row of
     *         pin `p`; 1 for a vertical pin itself
     */
    private int getFreeColumns(Pin p, int n) {
        if (isVertical(p))
            return 1;
        int free = flippedSizeX;
        for (int i = 0; i != n; i++) {
            Pin q = pins[i];
            if (q != null && q.textloc != null && isVertical(q) && q.textloc.y == p.textloc.y)
                free = Math.min(free, Math.abs(q.textloc.x - p.textloc.x) / cspc2);
        }
        return free;
    }

    void drawChip(Graphics g) {
        int i;
        g.save();
        PaintingTextLayout t = paintTexts(g);
        for (i = 0; i != getPostCount(); i++) {
            Pin p = pins[i];
            setVoltageColor(g, getNodeVoltage(i));
            Point a = p.post;
            Point b = p.stub;
            drawThickLine(g, a, b);
            p.curcount = updateDotCount(p.current, p.curcount);
            drawDots(g, b, a, p.curcount);
            if (p.bubble) {
                g.setColor(cirSim().getBackgroundColor());
                drawThickCircle(g, p.bubbleX, p.bubbleY, 1);
                g.setColor(elementColor());
                drawThickCircle(g, p.bubbleX, p.bubbleY, 3);
            }
            if (p.clockPointsX != null) {
                g.setColor(elementColor());
                g.drawPolyline(p.clockPointsX, p.clockPointsY, 3);
            }
            g.setColor(p.selected ? selectColor() : foregroundColor());
            t.paint(i);
        }

        drawLabel(g, labelX, labelY);
        g.setColor(needsHighlight() ? selectColor() : elementColor());
        drawThickPolygon(g, rectPointsX, rectPointsY, 4);
        drawPosts(g);
        g.restore();
    }

    int rectPointsX[], rectPointsY[];

    @Override
    public Rectangle getCase() {
        return rectPointsX == null ? null : new Rectangle(rectPointsX[0], rectPointsY[0],
                rectPointsX[2] - rectPointsX[0], rectPointsY[2] - rectPointsY[0]);
    }
    public Pin pins[];
    public int sizeX, sizeY, flippedSizeX, flippedSizeY;
    boolean lastClock;
    /** Steps after which the load guard ends in a circuit that does not settle. */
    private static final int MAX_SETTLING_STEPS = 20;
    /** Restored from a file or undo state, and the circuit has not settled yet; see {@link #skipExecuteAfterLoad}. */
    boolean justLoaded;
    private int stepsSinceLoad;
    private boolean primeClockAfterLoad;
    /** [SP_ELC_02_06] The outputs are those of a run, not the zeros of a new chip. */
    private boolean outputsKnown;
    /** The first run after a text load is left out: the inputs are not known yet, the outputs are. */
    private boolean skipFirstRun;
    /** {@link CircuitSimulator#finishedSteps} at the last execute(); -1: not run yet. */
    private int executedAtStep = -1;

    /**
     * [SP_ECH_02_03] Load guard for chips that keep state, called first in execute(). In the first
     * step after a load the chip sees all-zero node voltages, and a clock or reset that comes through
     * other parts arrives some steps later, so its calls are skipped (true = return now) until the
     * circuit has settled. The next call takes the present clock level as the previous one: the saved
     * state already reflects any edge before the save (text dumps carry no clock history), so a clock
     * that was high then must not read as a new edge. This also overrides a JSON-restored
     * {@code last_clock}: "no edge at load" is the intended reading.
     */
    boolean skipExecuteAfterLoad(int clockPin) {
        if (justLoaded) {
            return true;
        }
        if (primeClockAfterLoad) {
            primeClockAfterLoad = false;
            lastClock = pins[clockPin].value;
            primeEdgeInputs();
        }
        return false;
    }

    /** Takes the present levels of further edge-sensitive inputs as the previous ones, at the end of the load guard. */
    void primeEdgeInputs() {
    }

    public void drag(int xx, int yy) {
        int x = getX();
        int y = getY();
        yy = circuitEditor().snapGrid(yy);
        if (xx < x) {
            xx = x;
            yy = y;
        } else {
            // the end is not drawn: far to the right it would only widen the bounds of the circuit
            int xx2 = Math.min(circuitEditor().snapGrid(xx), x + (sizeX + 1) * cspc2);
            setEndpoints(x, yy, xx2, yy);
        }
        setPoints();
    }

    void drawLabel(Graphics g, int x, int y) {
    }

    /**
     * Makes the pins `name`0, `name`1, … of a number, its highest bit in the row `pos`.
     *
     * @param first the first of their places in {@link #pins}
     * @param highFirst whether the highest bit has that place; otherwise bit 0 has it
     */
    void makeBitPins(int count, int pos, int side, int first, String name, boolean output, boolean highFirst) {
        for (int i = 0; i != count; i++) {
            Pin p = new Pin(pos + count - 1 - i, side, name + i);
            p.output = p.state = output;
            pins[highFirst ? first + count - 1 - i : first + i] = p;
        }
    }

    int labelX, labelY;

    public void setPoints() {
        int x = getX();
        int y = getY();
        int x2 = getX2();
        if (x2 - x > sizeX * cspc2 && this == circuitEditor().dragElm)
            setSize(2);
        int x0 = x + cspc2;
        int y0 = y;
        int xr = x0 - cspc;
        int yr = y0 - cspc;
        flippedSizeX = sizeX;
        flippedSizeY = sizeY;
        if (isFlippedXY()) {
            flippedSizeX = sizeY;
            flippedSizeY = sizeX;
        }
        int xs = flippedSizeX * cspc2;
        int ys = flippedSizeY * cspc2;
        int i;
        for (i = 0; i != getPostCount(); i++) {
            Pin p = pins[i];
            p.side = p.side0;
            if ((flags & FLAG_FLIP_XY) != 0)
                p.side = sideFlipXY[p.side];
            switch (p.side) {
                case SIDE_N:
                    p.setPoint(x0, y0, 1, 0, 0, -1, 0, 0);
                    break;
                case SIDE_S:
                    p.setPoint(x0, y0, 1, 0, 0, 1, 0, ys - cspc2);
                    break;
                case SIDE_W:
                    p.setPoint(x0, y0, 0, 1, -1, 0, 0, 0);
                    break;
                case SIDE_E:
                    p.setPoint(x0, y0, 0, 1, 1, 0, xs - cspc2, 0);
                    break;
            }
        }
        rectPointsX = new int[]{xr, xr + xs, xr + xs, xr};
        rectPointsY = new int[]{yr, yr, yr + ys, yr + ys};
        setBbox(xr, yr, rectPointsX[2], rectPointsY[2]);
        labelX = xr + xs / 2;
        labelY = yr + ys / 2;
    }

    // see if we can move pin to position xp, yp, and return the new position
    public boolean getPinPos(int xp, int yp, int pin, int pos[]) {
        int x = getX();
        int y = getY();
        int x0 = x + cspc2;
        int y0 = y;
        int xr = x0 - cspc;
        int yr = y0 - cspc;
        double xd = (xp - xr) / (double) cspc2 - .5;
        double yd = (yp - yr) / (double) cspc2 - .5;
        if (xd < .25 && yd > 0 && yd < sizeY - 1) {
            pos[0] = (int) Math.max(Math.round(yd), 0);
            pos[1] = SIDE_W;
        } else if (xd > sizeX - .75) {
            pos[0] = (int) Math.min(Math.round(yd), sizeY - 1);
            pos[1] = SIDE_E;
        } else if (yd < .25) {
            pos[0] = (int) Math.max(Math.round(xd), 0);
            pos[1] = SIDE_N;
        } else if (yd > sizeY - .75) {
            pos[0] = (int) Math.min(Math.round(xd), sizeX - 1);
            pos[1] = SIDE_S;
        } else
            return false;

        if (pos[0] < 0)
            return false;
        if ((pos[1] == SIDE_N || pos[1] == SIDE_S) && pos[0] >= sizeX)
            return false;
        if ((pos[1] == SIDE_W || pos[1] == SIDE_E) && pos[0] >= sizeY)
            return false;
        return true;
    }

    public int getOverlappingPin(int p1, int p2, int pin) {
        for (int i = 0; i != getPostCount(); i++) {
            if (pin == i)
                continue;
            if (pins[i].overlaps(p1, p2))
                return i;
        }
        return -1;
    }

    public Point getPost(int n) {
        return pins[n].post;
    }

    public abstract int getVoltageSourceCount(); // output count

    public void setVoltageSource(int j, int vs) {
        int i;
        for (i = 0; i != getPostCount(); i++) {
            Pin p = pins[i];
            if (p.output && j-- == 0) {
                p.voltSource = vs;
                return;
            }
        }
        CirSim.console("setVoltageSource failed for " + this);
    }

    public void stamp() {
        int vsc = 0;
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != getPostCount(); i++) {
            Pin p = pins[i];
            if (p.output) {
                simulator.stampVoltageSource(0, getNode(i), p.voltSource);
                vsc++;
            }
        }
        if (vsc != getVoltageSourceCount())
            CirSim.console("voltage source count does not match number of outputs");
    }

    /** The chip's logic: new outputs and state from the input pins. Runs once per time step. */
    void execute() {
    }

    /**
     * Reads the inputs and runs the logic once, on the voltages of the finished previous step. Not
     * in doStep(): while a nonlinear circuit converges, a node may pass through the threshold and
     * back, which a clocked chip would take for an edge. Until a step is finished its further
     * attempts keep the outputs of the first one: a second run would find the edge already taken and
     * could undo its effect.
     */
    @Override
    public void startIteration() {
        int finishedSteps = simulator().finishedSteps;
        if (finishedSteps == executedAtStep) {
            return;
        }
        executedAtStep = finishedSteps;
        outputsKnown = true;
        if (skipFirstRun) {
            skipFirstRun = false;
            return;
        }
        for (int i = 0; i != getPostCount(); i++) {
            Pin p = pins[i];
            if (!p.output)
                p.value = getNodeVoltage(i) > getThreshold();
        }
        execute();
    }

    public void doStep() {
        int i;
        CircuitSimulator simulator = simulator();
        for (i = 0; i != getPostCount(); i++) {
            Pin p = pins[i];
            if (p.output)
                simulator.updateVoltageSource(0, getNode(i), p.voltSource,
                        p.value ? highVoltage : 0);
        }
    }

    @Override
    public void stepFinished() {
        if (!justLoaded) {
            return;
        }
        stepsSinceLoad++;
        // the first step still answers the zeros of the load, so it tells nothing
        boolean settled = stepsSinceLoad > 1 && simulator().getLargestNodeChange() < highVoltage * .1;
        if (settled || stepsSinceLoad == MAX_SETTLING_STEPS) {
            justLoaded = false;
            primeClockAfterLoad = true;
        }
    }

    public void reset() {
        int i;
        for (i = 0; i != getPostCount(); i++) {
            pins[i].value = false;
            pins[i].curcount = 0;
            pins[i].current = 0; // a current-controlled source reads it in its first iteration
            setNodeVoltageDirect(i, 0);
        }
        lastClock = false;
        justLoaded = false;
        primeClockAfterLoad = false;
        executedAtStep = -1;
        outputsKnown = skipFirstRun = false;
    }

    /**
     * [SP_ECH_02_03] The load guard also after a reset, for a chip whose clocks rest high: the first
     * step of a run finds them low, and their first level would count as an edge.
     */
    void guardAfterReset() {
        justLoaded = true;
        stepsSinceLoad = 0;
    }

    /** The outputs of this chip have just been read from a text line. */
    void outputsLoaded() {
        outputsKnown = skipFirstRun = true;
    }

    /**
     * [SP_ELC_02_06] Takes the outputs that {@link #dumpWithOutputs} wrote. A chip that computes its
     * outputs from its inputs alone calls it last in its text constructor.
     */
    void readOutputs(StringTokenizer st) {
        String token = st.peekToken();
        int count = 0;
        for (Pin p : pins)
            if (p.output)
                count++;
        if (token == null || !token.matches("[01]+") || token.length() != count)
            return;
        st.nextToken();
        int k = 0;
        for (Pin p : pins)
            if (p.output)
                p.value = token.charAt(k++) == '1';
        outputsLoaded();
    }

    /** @return the text line with the outputs in the order of the pins, once they are known */
    String dumpWithOutputs(String line) {
        if (!outputsKnown)
            return line;
        StringBuilder sb = new StringBuilder();
        for (Pin p : pins)
            if (p.output)
                sb.append(p.value ? '1' : '0');
        return dumpValues(line, sb.toString());
    }

    @Override
    protected int getDumpFlags() {
        // the dump carries the logic-high voltage token only when it is not the default 5 V
        int f = super.getDumpFlags();
        return highVoltage == 5 ? f & ~FLAG_CUSTOM_VOLTAGE : f | FLAG_CUSTOM_VOLTAGE;
    }

    public String dump() {
        flags = getDumpFlags();

        Object[] values = new Object[getPostCount() + 2];
        if (needsBits())
            values[0] = bits;
        if (hasCustomVoltage())
            values[1] = highVoltage;
        int i;
        for (i = 0; i != getPostCount(); i++) {
            if (pins[i].state)
                values[i + 2] = getStateVoltage(i);
        }
        return dumpValues(super.dump(), values);
    }

    /** @return the voltage a text line keeps for pin `i`, one that holds state */
    double getStateVoltage(int i) {
        return getNodeVoltage(i);
    }

    void writeOutput(int n, boolean value) {
        if (!pins[n].output)
            CirSim.console("pin " + n + " is not an output!");
        pins[n].value = value;
    }

    public void getInfo(String arr[]) {
        arr[0] = getChipName();
        int i, a = 1;
        for (i = 0; i != getPostCount(); i++) {
            Pin p = pins[i];
            if (arr[a] != null)
                arr[a] += "; ";
            else
                arr[a] = "";
            String t = p.text;
            if (p.lineOver)
                t += '\'';
            if (p.clock)
                t = "Clk";
            arr[a] += t + " = " + getVoltageText(getNodeVoltage(i));
            if (i % 2 == 1)
                a++;
        }
    }

    public void setCurrent(int x, double c) {
        int i;
        for (i = 0; i != getPostCount(); i++)
            if (pins[i].output && pins[i].voltSource == x)
                pins[i].current = c;
    }

    String getChipName() {
        return "chip";
    }

    public boolean getConnection(int n1, int n2) {
        return false;
    }

    @Override
    public boolean needsBias(int post) {
        return isDigitalChip() && !pins[post].output;
    }

    @Override
    public boolean isIdealOutput(int n) {
        return pins[n].output && getVoltageSourceCount() > 0;
    }

    public boolean hasGroundConnection(int n1) {
        return pins[n1].output;
    }

    public double getCurrentIntoNode(int n) {
        return pins[n].current;
    }

    boolean isFlippedX() {
        return hasFlag(FLAG_FLIP_X);
    }

    boolean isFlippedY() {
        return hasFlag(FLAG_FLIP_Y);
    }

    boolean isFlippedXY() {
        return hasFlag(FLAG_FLIP_XY);
    }

    @Override
    double getLogicVoltage() {
        return isDigitalChip() ? highVoltage : Double.NaN;
    }

    @Override
    void setLogicVoltage(double voltage) {
        if (isDigitalChip())
            highVoltage = voltage;
    }

    public EditInfo getEditInfo(int n) {
        if (!isDigitalChip())
            return getChipEditInfo(n);

        if (n == 0)
            return new EditInfo("High Logic Voltage", highVoltage);

        return getChipEditInfo(n - 1);
    }

    public void setEditValue(int n, EditInfo ei) {
        // [SP_ECH_03_01] an unchanged row would build the pins anew, and the chip would lose its state
        if (ei.isNumber() && getEditInfo(n).value == ei.value
                || ei.checkbox != null && getEditInfo(n).checkbox.getState() == ei.checkbox.getState()
                || ei.choice != null && getEditInfo(n).choice.getSelectedIndex() == ei.choice.getSelectedIndex())
            return;

        if (!isDigitalChip()) {
            setChipEditValue(n, ei);
            return;
        }

        if (n == 0)
            highVoltage = ei.value;

        if (n >= 1)
            setChipEditValue(n - 1, ei);
    }

    public EditInfo getChipEditInfo(int n) {
        return null;
    }

    public void setChipEditValue(int n, EditInfo ei) {
    }

    static String writeBits(boolean[] data) {
        StringBuilder sb = new StringBuilder();
        int integer = 0;
        int bitIndex = 0;
        for (int i = 0; i < data.length; i++) {
            if (bitIndex >= Integer.SIZE) {
                //Flush completed integer
                sb.append(' ');
                sb.append(integer);
                integer = 0;
                bitIndex = 0;
            }
            if (data[i])
                integer |= 1 << bitIndex;
            bitIndex++;
        }
        if (bitIndex > 0) {
            sb.append(' ');
            sb.append(integer);
        }
        return sb.toString();
    }

    static void readBits(StringTokenizer st, boolean[] output) {
        int integer = 0;
        int bitIndex = Integer.MAX_VALUE;
        for (int i = 0; i < output.length; i++) {
            if (bitIndex >= Integer.SIZE)
                if (st.hasMoreTokens()) {
                    integer = Integer.parseInt(st.nextToken()); //Load next integer
                    bitIndex = 0;
                } else
                    break; //Data is absent

            output[i] = (integer & (1 << bitIndex)) != 0;
            bitIndex++;
        }
    }

    public static final int SIDE_N = 0;
    public static final int SIDE_S = 1;
    public static final int SIDE_W = 2;
    public static final int SIDE_E = 3;

    static final int sideFlipXY[] = {SIDE_W, SIDE_E, SIDE_N, SIDE_S};

    int flippedXSide(int s) {
        if (!isFlippedX())
            return s;
        if (s == SIDE_W)
            return SIDE_E;
        if (s == SIDE_E)
            return SIDE_W;
        return s;
    }

    public void flipX(int center2, int count) {
        flags ^= FLAG_FLIP_X;
        if (count != 1) {
            int xs = (flippedSizeX + 1) * cspc2;
            int x1 = getX();
            int y1 = getY();
            int x2 = getX2();
            int y2 = getY2();
            int newX1 = center2 - x1 - xs;
            int newX2 = center2 - x2;
            setEndpoints(newX1, y1, newX2, y2);
        }
        setPoints();
    }

    public void flipY(int center2, int count) {
        flags ^= FLAG_FLIP_Y;
        if (count != 1) {
            int ys = (flippedSizeY - 1) * cspc2;
            int x1 = getX();
            int y1 = getY();
            int x2 = getX2();
            int y2 = getY2();
            int newY1 = center2 - y1 - ys;
            int newY2 = center2 - y2;
            setEndpoints(x1, newY1, x2, newY2);
        }
        setPoints();
    }

    public void flipXY(int xmy, int count) {
        flags ^= FLAG_FLIP_XY;

        // FLAG_FLIP_XY is applied first.  So need to swap X and Y
        if (isFlippedX() != isFlippedY())
            flags ^= FLAG_FLIP_X | FLAG_FLIP_Y;

        if (count != 1) {
            move(cspc2, 0);
            super.flipXY(xmy, count);
            move(-cspc2, 0);
        }
        setPoints();
    }

    public class Pin {
        public Pin(int p, int s, String t) {
            pos = p;
            side0 = side = s;
            text = t;
        }

        Point post, stub;
        public Point textloc;
        public int pos, side, side0, voltSource, bubbleX, bubbleY;
        String text;
        public boolean lineOver, bubble, clock, output, value, state, selected;
        double curcount, current;
        int clockPointsX[], clockPointsY[];

        void setPoint(int px, int py, int dx, int dy, int dax, int day, int sx, int sy) {
            if (isFlippedX()) {
                dx = -dx;
                dax = -dax;
                px += cspc2 * (flippedSizeX - 1);
                sx = -sx;
            }
            if (isFlippedY()) {
                dy = -dy;
                day = -day;
                py += cspc2 * (flippedSizeY - 1);
                sy = -sy;
            }
            int xa = px + cspc2 * dx * pos + sx;
            int ya = py + cspc2 * dy * pos + sy;
            post = new Point(xa + dax * cspc2, ya + day * cspc2);
            stub = new Point(xa + dax * cspc, ya + day * cspc);
            textloc = new Point(xa, ya);
            if (bubble) {
                bubbleX = xa + dax * 10 * csize;
                bubbleY = ya + day * 10 * csize;
            }
            if (clock) {
                if (clockPointsX == null) {
                    clockPointsX = new int[3];
                    clockPointsY = new int[3];
                }
                clockPointsX[0] = xa + dax * cspc - dx * cspc / 2;
                clockPointsY[0] = ya + day * cspc - dy * cspc / 2;
                clockPointsX[1] = xa;
                clockPointsY[1] = ya;
                clockPointsX[2] = xa + dax * cspc + dx * cspc / 2;
                clockPointsY[2] = ya + day * cspc + dy * cspc / 2;
                if (text.length() > 0) {
                    // See for example http://127.0.0.1:8000/circuitjs.html?ctz=CQAgjCAMB0l3BWcMBMcUHYMGZIA4UA2ATmIxAUgpABZsKBTAWjDACgAncDQkPKlDSr8oySGzTkwPPlTAo8s2iADCAGQDSALgCSAOQBqWle0khBwgUJDYUy9dv1GVKCZHIXwNGubyKw3vaauobG2G5SMgE+0rxgxHY+DiHONJzcvCKxXj5y8OnZ0ebWRXlw6Z5FniJl4kA
                    clockPointsX[1] += dax * cspc / 2;
                    clockPointsY[1] += day * cspc / 2;
                    textloc.x -= dax * cspc / 2;
                    textloc.y -= day * cspc / 4;
                }
            } else {
                clockPointsX = null;
                clockPointsY = null;
            }
        }

        // convert position, side to a grid position (0=top left) so we can detect overlaps
        int toGrid(int p, int s) {
            if (s == SIDE_N)
                return p;
            if (s == SIDE_S)
                return p + sizeX * (sizeY - 1);
            if (s == SIDE_W)
                return p * sizeX;
            if (s == SIDE_E)
                return p * sizeX + sizeX - 1;
            return -1;
        }

        boolean overlaps(int p, int s) {
            int g = toGrid(p, s);
            if (g == -1)
                return true;
            return toGrid(pos, side) == g;
        }

        void fixName() {
            int[] marks = new int[1];
            text = stripPinMarkup(text, marks);
            if ((marks[0] & MARK_OVERBAR) != 0) {
                lineOver = true;
            }
            if ((marks[0] & MARK_BUBBLE) != 0) {
                bubble = true;
            }
            if ((marks[0] & MARK_CLOCK) != 0) {
                clock = true;
            }
        }


    }

    private static final int MARK_OVERBAR = 1;
    private static final int MARK_BUBBLE = 2;
    private static final int MARK_CLOCK = 4;

    /**
     * [SP_AGA_01_13] "Pin markup": the text a chip pin name is drawn with, after its markup is
     * removed — a leading {@code /} (overbar) or {@code #} (bubble), {@code CLK:} (clock) and
     * {@code INV:} (bubble) anywhere, and a name equal to {@code clk} in any case (a clock mark
     * without text). The one implementation of the markup, used by the pins and by the model codec.
     */
    public static String pinText(String name) {
        return stripPinMarkup(name, null);
    }

    /** @param marks receives the MARK_* bits of the markup found (may be null) */
    private static String stripPinMarkup(String name, int[] marks) {
        int found = 0;
        String text = name;
        if (text.startsWith("/")) {
            text = text.substring(1);
            found |= MARK_OVERBAR;
        } else if (text.startsWith("#")) {
            text = text.substring(1);
            found |= MARK_BUBBLE;
        }

        String result = text.replaceAll("CLK:", "");
        if (result.length() != text.length()) {
            found |= MARK_CLOCK;
            text = result;
        }
        result = text.replaceAll("INV:", "");
        if (result.length() != text.length()) {
            found |= MARK_BUBBLE;
            text = result;
        }

        if (text.compareToIgnoreCase("clk") == 0) {
            text = "";
            found |= MARK_CLOCK;
        }
        if (marks != null) {
            marks[0] |= found;
        }
        return text;
    }

    @Override
    public String getJsonTypeName() {
        return getChipName().replace(" ", "").replace("-", "");
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        if (needsBits()) {
            props.put("bits", bits);
        }
        // FLAG_CUSTOM_VOLTAGE is only synced inside dump(); test the value itself so an edited
        // voltage is exported even if no text dump happened since.
        if (highVoltage != 5) {
            props.put("high_voltage", getJsonUnitText(highVoltage, "V"));
        }
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("high_voltage", getJsonUnitText(5, "V"));
        return props;
    }

    /**
     * The JSON importer builds the chip with the (document, x, y) constructor, whose
     * setupPins() ran with default flags. Rebuild the size and pin layout from the
     * imported flags, as the text constructor does. This also covers chips whose
     * properties map is empty (applyJsonProperties is then never called).
     */
    @Override
    public void applyJsonFlags(int jsonFlags) {
        super.applyJsonFlags(jsonFlags);
        setSize((flags & FLAG_SMALL) != 0 ? 1 : 2);
        setupPins();
        allocNodes();
    }

    /**
     * Restores the common chip keys ("bits", "high_voltage") and rebuilds the pins.
     * Subclasses that read further structural keys must call setupPins() again
     * after setting their own fields.
     */
    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        if (needsBits()) {
            int b = getJsonInt(properties, "bits", bits);
            bits = Math.max(b, minBitCount());
        }
        highVoltage = getJsonDouble(properties, "high_voltage", highVoltage);
        // keep FLAG_CUSTOM_VOLTAGE consistent with highVoltage, as dump() does
        if (highVoltage == 5)
            flags &= ~FLAG_CUSTOM_VOLTAGE;
        else
            flags |= FLAG_CUSTOM_VOLTAGE;
        setupPins();
        allocNodes();
    }

    @Override
    public String[] getJsonPinNames() {
        if (pins == null) return super.getJsonPinNames();
        String[] names = new String[pins.length];
        for (int i = 0; i < pins.length; i++) {
            names[i] = pins[i].text.isEmpty() ? "pin" + (i + 1) : pins[i].text;
        }
        return names;
    }

    @Override
    public String getPinNote(int post) {
        if (pins == null || post < 0 || post >= pins.length || pins[post] == null) {
            return null;
        }
        Pin p = pins[post];
        boolean inverted = p.lineOver || p.bubble;
        if (p.clock) {
            return inverted ? "clock input, inverted" : "clock input";
        }
        if (p.output) {
            return inverted ? "output, inverted" : "output";
        }
        return inverted ? "active low" : null;
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export pin values (outputs state)
        if (pins != null) {
            java.util.Map<String, Object> pinStates = new java.util.LinkedHashMap<>();
            String[] keys = jsonPinStateKeys();
            for (int i = 0; i < pins.length; i++) {
                if (pins[i].output || pins[i].state) {
                    pinStates.put(keys[i], pins[i].value);
                }
            }
            if (!pinStates.isEmpty()) {
                state.put("outputs", pinStates);
            }
        }
        // Export last clock state
        state.put("last_clock", lastClock);
        return state;
    }

    /**
     * Unique per-pin keys for the "outputs" state map. Several chips name Q and Q-bar both
     * "Q" (the bar is drawn via lineOver), which made one value overwrite the other.
     */
    private String[] jsonPinStateKeys() {
        String[] keys = new String[pins.length];
        java.util.Set<String> used = new java.util.HashSet<>();
        for (int i = 0; i < pins.length; i++) {
            String key = pins[i].text.isEmpty() ? "pin" + (i + 1) : (pins[i].lineOver ? "~" : "") + pins[i].text;
            if (!used.add(key)) {
                key = key + "_" + (i + 1);
                used.add(key);
            }
            keys[i] = key;
        }
        return keys;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void applyJsonState(java.util.Map<String, Object> stateMap) {
        super.applyJsonState(stateMap);
        if (stateMap != null && pins != null) {
            lastClock = getJsonBoolean(stateMap, "last_clock", false);
            justLoaded = true;
            Object outputsObj = stateMap.get("outputs");
            if (outputsObj instanceof java.util.Map) {
                java.util.Map<String, Object> outputs = (java.util.Map<String, Object>) outputsObj;
                outputsKnown = true;
                String[] keys = jsonPinStateKeys();
                for (int i = 0; i < pins.length; i++) {
                    String pinName = keys[i];
                    if (outputs.containsKey(pinName)) {
                        pins[i].value = getJsonBoolean(outputs, pinName, false);
                    }
                }
            }
        }
    }
}

