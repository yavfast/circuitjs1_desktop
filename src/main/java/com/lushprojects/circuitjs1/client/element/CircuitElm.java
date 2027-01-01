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
import com.google.gwt.canvas.dom.client.CanvasGradient;
import com.google.gwt.canvas.dom.client.Context2d;
import com.google.gwt.canvas.dom.client.Context2d.LineCap;
import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.core.client.JsArrayString;
import com.google.gwt.user.client.Random;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitEditor;
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.ColorSettings;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.DisplaySettings;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.MouseMode;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.Scope;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.SymbolFlags;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.dialog.Editable;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;
import java.util.List;

// circuit element class
public abstract class CircuitElm extends BaseCircuitElm implements Editable {

    // Centralized geometry/transform helper (HARD MODE source of truth).
    private transient final ElmGeometry geom = new ElmGeometry(this);

    public ElmGeometry geom() {
        return geom;
    }

    /**
     * Hook for elements that need to tweak derived geometry after the basic
     * computation in {@link ElmGeometry#updatePointsFromEndpoints()}.
     * Default does nothing; override in subclasses as needed.
     */
    protected void adjustDerivedGeometry(ElmGeometry geom) {
        // no-op
    }

    /**
     * Ensures derived geometry (dx/dy/dn/...) and point1/point2 match the current endpoints.
     *
     * Use this before reading geometry fields if there is a chance endpoints were updated
     * via legacy direct writes.
     */
    protected final void ensureGeometryUpdated() {
        // HARD MODE: endpoints are mutated only via geom(), so geometry is always up to date.
        // Keep this method as a compatibility shim for older refactor steps.
        geom();
    }

    public final int getDx() {
        return geom().getDx();
    }

    public final int getDy() {
        return geom().getDy();
    }

    public final int getDsign() {
        return geom().getDsign();
    }

    public final double getDn() {
        return geom().getDn();
    }

    public final double getDpx1() {
        return geom().getDpx1();
    }

    public final double getDpy1() {
        return geom().getDpy1();
    }

    // Endpoint accessors (HARD MODE: no direct geometry fields)
    public final int getX() {
        return geom().getX1();
    }

    public final int getY() {
        return geom().getY1();
    }

    public final int getX2() {
        return geom().getX2();
    }

    public final int getY2() {
        return geom().getY2();
    }


    // Unique identifier for this element (e.g., "R1", "C2", "Q3")
    private String elementId;

    public CircuitDocument circuitDocument;

    public int flags;

    /**
     * [SP_EDI_02_08] The grid the pins of the element are laid out with, when the circuit has or had
     * another one: 8 px or 16 px. An element with neither follows the grid of the circuit.
     */
    static final int FLAG_GRID_SMALL = 1 << 28;
    static final int FLAG_GRID_LARGE = 1 << 29;

    public int voltSource;

    private String description;

    int lastHandleGrabbed = -1;


    /**
     * Canonical per-index state for nodes (posts + internal nodes).
     *
     * Indexing matches the legacy {@link #nodes}/{@link #volts} arrays:
     * [0..getPostCount()) are external posts, followed by internal nodes.
     */
    static final class NodeState {
        int node;
        double voltage;
    }
    private transient NodeState[] nodeStates;

    public double current, curcount;

    // if subclasses set this to true, element will be horizontal or vertical only
    public boolean noDiagonal;

    public boolean selected = false;

    public boolean hasWireInfo; // used in calcWireInfo()

    // scratch points for convenience
    protected final Point ps1 = new Point();
    protected final Point ps2 = new Point();

    /**
     * Set the circuit document for this element.
     * Used when loading from legacy text format where document isn't available at construction time.
     * @param circuitDocument The circuit document
     */
    public void setCircuitDocument(CircuitDocument circuitDocument) {
        this.circuitDocument = circuitDocument;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public CircuitSimulator simulator() {
        return circuitDocument.simulator;
    }

    /** @return true while the DC operating point is looked for ([SP_SIM_02_07]) */
    protected final boolean isDcAnalysis() {
        return circuitDocument.circuitInfo.dcAnalysisFlag;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    protected CircuitEditor circuitEditor() {
        return circuitDocument.circuitEditor;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public CirSim cirSim() {
        return circuitDocument.getCirSim();
    }

    protected DisplaySettings displaySettings() {
        return circuitDocument.getDisplaySettings();
    }

    /** @return the look that the transistors and MOSFETs of the circuit share ([SP_ETR_02_05]) */
    protected SymbolFlags symbolFlags() {
        return circuitDocument != null ? circuitDocument.symbolFlags : new SymbolFlags();
    }

    /**
     * [SP_ETR_02_05] To be called after a change of {@link #symbolFlags()}: the elements of the circuit
     * take it at once. {@code draw()} would do it too, but not in a tab that is not shown, and a
     * save writes the flags of each element.
     */
    protected void symbolFlagsChanged() {
        for (CircuitElm elm : simulator().elmList) {
            if (elm instanceof TransistorElm || elm instanceof MosfetElm)
                elm.setPoints();
        }
    }

    /**
     * [SP_ETR_02_05] A loaded element gives the look it was saved with to its circuit; for an element
     * whose class shares one.
     *
     * @param savedFlags the flags of the saved element
     */
    public void takeSymbolFlags(int savedFlags) {
    }

    private double currentMult() {
        return circuitDocument != null ? circuitDocument.getRenderer().getCurrentMult() : 0.0;
    }

    private double powerMult() {
        return circuitDocument != null ? circuitDocument.getRenderer().getPowerMult() : 0.0;
    }

    protected Font unitsFont() {
        if (circuitDocument == null) {
            return new Font("SansSerif", 0, 12);
        }
        return circuitDocument.getRenderer().getUnitsFont();
    }

    /** [SP_EGR_02_03] the font of the values beside the elements and of the names of nodes, in the size the user chose */
    protected static Font valueFont() {
        return DisplaySettings.getValueFont();
    }

    /** The unit a resistance is drawn with: none, unless the user wants to see it. */
    String shownOhm() {
        return displaySettings().showOhm() ? Locale.ohmString : "";
    }

    /** The area an element covers behind all others, 0 for one that is drawn in its turn. */
    public double getBackdropArea() {
        return 0;
    }

    private CircuitElm getMouseElmRef() {
        return circuitDocument != null ? circuitDocument.circuitEditor.getMouseElmRef() : null;
    }

    private void setMouseElmRef(CircuitElm element) {
        if (circuitDocument != null) {
            circuitDocument.circuitEditor.setMouseElmRef(element);
        }
    }

    private void clearMouseElmRef(CircuitElm element) {
        if (circuitDocument != null) {
            circuitDocument.circuitEditor.clearMouseElmRef(element);
        }
    }

    /**
     * Get the color settings singleton.
     */
    protected static ColorSettings colorSettings() {
        return ColorSettings.get();
    }

    // ========== Color accessor delegates for backward compatibility ==========
    // These provide static-like access to ColorSettings colors from subclasses
    
    protected static Color backgroundColor() {
        return colorSettings().getBackgroundColor();
    }
    
    protected static Color elementColor() {
        return colorSettings().getElementColor();
    }
    
    public static Color selectColor() {
        return colorSettings().getSelectColor();
    }
    
    public static Color currentColor() {
        return colorSettings().getCurrentColor();
    }
    
    public static Color positiveColor() {
        return colorSettings().getPositiveColor();
    }
    
    public static Color negativeColor() {
        return colorSettings().getNegativeColor();
    }
    
    public static Color neutralColor() {
        return colorSettings().getNeutralColor();
    }
    
    public static Color postColor() {
        return colorSettings().getPostColor();
    }
    
    public static Color foregroundColor() {
        return colorSettings().getForegroundColor();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public CircuitDocument getCircuitDocument() {
        return circuitDocument;
    }

    // ==================== Element ID Methods ====================
    
    /**
     * Get the unique ID of this element ([SP_AGA_03_02]).
     * IDs are assigned when the element enters the document (import, paste, undo/redo restore,
     * editor placement); an element that has none yet gets a generated one from its document's
     * ID registry.
     */
    public String getElementId() {
        if (elementId == null) {
            elementId = generateElementId();
        }
        return elementId;
    }
    
    /**
     * Set the element ID. Used by the document's ID registry (import, undo/redo restore);
     * null clears it so that the registry generates a new one.
     * @param id The ID to set
     */
    public void setElementId(String id) {
        this.elementId = id;
    }
    
    /**
     * Check if element has an ID assigned.
     */
    public boolean hasElementId() {
        return elementId != null;
    }
    
    /**
     * Generate a unique ID for this element based on its type.
     * Format: PREFIX + NUMBER (e.g., R1, C2, LED3)
     */
    protected String generateElementId() {
        String prefix = getIdPrefix();
        if (circuitDocument == null) {
            return prefix + "1";
        }
        return circuitDocument.nextElementId(prefix);
    }
    
    /**
     * Prefix of generated IDs for this element type ([SP_AGA_03_02]); letters only.
     * Override in subclasses for custom prefixes. The default is the first three letters
     * (A-Z, digits dropped) of the JSON type name, upper-cased.
     */
    public String getIdPrefix() {
        String typeName = getJsonTypeName();
        StringBuilder sb = new StringBuilder(3);
        for (int i = 0; typeName != null && i < typeName.length() && sb.length() < 3; i++) {
            char c = typeName.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                sb.append(c);
            }
        }
        return sb.length() == 0 ? "E" : sb.toString().toUpperCase();
    }
    
    /** {@link #getDumpType()} of an element the text format does not hold; no element type is 0. */
    static final int NO_DUMP_TYPE = 0;

    /**
     * Legacy text-format type of this element: a character or a number, unique among the element
     * types, or {@link #NO_DUMP_TYPE} for an element the text format does not hold.
     */
    abstract int getDumpType();

    // leftover from java, doesn't do anything anymore.
    public Class<? extends CircuitElm> getDumpClass() {
        return getClass();
    }

    int getDefaultFlags() {
        return 0;
    }

    boolean hasFlag(int f) {
        return (flags & f) != 0;
    }

    /**
     * @deprecated Use ColorSettings.get().updateColorScale() instead
     */
    @Deprecated
    public static void setColorScale() {
        ColorSettings.get().updateColorScale();
    }

    // create new element with one post at xx,yy, to be dragged out by user
    public CircuitElm(CircuitDocument circuitDocument, int xx, int yy) {
        this.circuitDocument = circuitDocument;
        flags = getDefaultFlags();
        geom.setEndpoints(xx, yy, xx, yy);
        allocNodes();
        initBoundingBox();
    }

    // create element between xa,ya and xb,yb from undump (legacy text format)
    public CircuitElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f) {
        this.circuitDocument = circuitDocument;
        flags = f;
        geom.setEndpoints(xa, ya, xb, yb);
        allocNodes();
        initBoundingBox();
    }

    void initBoundingBox() {
        geom().initBoundingBox();
    }

    // allocate nodes/volts arrays we need
    void allocNodes() {
        int n = getPostCount() + getInternalNodeCount();

        boolean resized = (nodeStates == null || nodeStates.length != n);
        if (resized) {
            NodeState[] oldStates = nodeStates;
            nodeStates = new NodeState[n];
            for (int i = 0; i < n; i++) {
                nodeStates[i] = (oldStates != null && i < oldStates.length) ? oldStates[i] : new NodeState();
            }
        }
    }

    private NodeState getNodeState(int index) {
        if (nodeStates == null || index < 0 || index >= nodeStates.length) {
            allocNodes();
        }
        return nodeStates[index];
    }



    public void setDescription(String description) {
        if (description != null) {
            // The text dump stores the description at the end of the element line, so a line
            // break would split it into extra (element/option) lines on export or undo.
            description = description.replaceAll("[\\r\\n]+", " ").trim();
            if (description.isEmpty()) {
                description = null;
            }
        }
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    /** Element line with its description, or null when the element has nothing to save. */
    public static String dumpElm(CircuitElm elm) {
        String dump = elm.dump();
        if (dump == null) {
            return null;
        }
        String desc = elm.description;
        if (desc != null && !desc.isEmpty()) {
            dump += " # " + desc;
        }
        return dump;
    }

    /**
     * Whether {@link #dump()} produces a line. Must agree with {@code dump() != null}; it exists so
     * element indices in saved references can be computed without building every dump string.
     * An element with no text-format type has none.
     */
    public boolean hasDumpLine() {
        return getDumpType() != NO_DUMP_TYPE;
    }

    // dump component state for export/undo
    public String dump() {
        ElmGeometry g = geom();
        return dumpValues(dumpTypeToken(), g.getX1(), g.getY1(), g.getX2(), g.getY2(), flags);
    }

    /**
     * Leading dump token: the type as a character below 127, otherwise its number. Throws for an
     * element with no text-format type: such an element writes no line.
     */
    protected String dumpTypeToken() {
        int t = getDumpType();
        if (t == NO_DUMP_TYPE)
            throw new IllegalStateException("element has no text-format type");
        return t < 127 ? String.valueOf((char) t) : String.valueOf(t);
    }

    public static String dumpValues(Object... values) {
        return dumpArray(values);
    }

    public static String dumpArray(Object[] values) {
        if (values == null || values.length == 0)
            return "";
        StringBuilder sb = new StringBuilder(128);
        for (int i = 0; i < values.length; i++) {
            Object value = values[i];
            if (value == null) {
                continue;
            }
            Class<?> valueClass = value.getClass();
            String s;
            if (valueClass == Integer.class) {
                s = dumpValue((Integer) value);
            } else if (valueClass == Double.class) {
                s = dumpValue((Double) value);
            } else if (valueClass == Boolean.class) {
                s = dumpValue((Boolean) value);
            } else if (valueClass == String.class) {
                s = (String) value;
            } else if (valueClass.isArray()) {
                s = dumpArray((Object[]) value);
            } else {
                s = value.toString();
            }
            if (i > 0)
                sb.append(' ');
            sb.append(s);
        }
        return sb.toString();
    }

    public static String dumpValue(int v) {
        return Integer.toString(v);
    }

    public static String dumpValue(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return Double.toString(v);
        }
        // Whole numbers without a fraction ("5", not "5.0")
        if (v == Math.rint(v) && Math.abs(v) < 1e15) {
            return Long.toString((long) v);
        }
        // Shortest representation that parses back to the same double. The text dump is the
        // save, undo and clipboard format, so it must be lossless (a fixed 4-decimal /
        // 6-digit format silently rounded component values on every save). JS prints large
        // exponents as "1e+21"; '+' is a token delimiter of the text importer, so drop it.
        return Double.toString(v).replace("e+", "e");
    }

    public static String dumpValue(boolean v) {
        return v ? "1" : "0";
    }

    public static String escape(String str) {
        return CustomLogicModel.escape(str);
    }

    public static String unescape(String str) {
        return CustomLogicModel.unescape(str);
    }

    public static double parseDouble(String token) {
        return parseDouble(token, 0.0);
    }

    public static double parseDouble(String token, double defValue) {
        if (token == null || token.isEmpty()) {
            return defValue;
        }

        try {
            return Double.parseDouble(token);
        } catch (Throwable e) {
            return defValue;
        }
    }

    public static int parseInt(String token) {
        return parseInt(token, 0);
    }

    public static int parseInt(String token, int defValue) {
        if (token == null || token.isEmpty()) {
            return defValue;
        }

        try {
            return Integer.parseInt(token, 10);
        } catch (Throwable e) {
            return defValue;
        }
    }

    public static boolean parseBool(String token) {
        return parseBool(token, false);
    }

    public static boolean parseBool(String token, boolean defValue) {
        if (token == null || token.isEmpty()) {
            return defValue;
        }
        String t = token.trim().toLowerCase();
        switch (t) {
            case "1":
            case "true":
            case "yes":
            case "on":
                return true;
            case "0":
            case "false":
            case "no":
            case "off":
                return false;
        }
        return defValue;
    }

    // handle reset button
    public void reset() {
        for (int i = 0; i < getPostCount() + getInternalNodeCount(); i++) {
            getNodeState(i).voltage = 0;
        }
        curcount = 0;
        current = 0;
    }

    public void draw(Graphics g) {
    }

    // set current for voltage source vn to c. vn will be the same value as in a
    // previous call to setVoltageSource(n, vn)
    public void setCurrent(int vn, double c) {
        current = c;
    }

    // get current for one- or two-terminal elements
    public double getCurrent() {
        return current;
    }

    public void setParentList(ArrayList<CircuitElm> elmList) {
    }

    /**
     * [SP_ESRC_02_07] A name of this element's expression that none of the siblings has, as the
     * expression writes it, or null. The siblings are the elements of the circuit or of a subcircuit.
     */
    public String getUnknownReference(List<CircuitElm> siblings) {
        return null;
    }

    /** @return true when this element's expression reads the voltage {@code v(name)} */
    public boolean readsVoltage(String name) {
        return false;
    }

    // stamp matrix values for linear elements.
    // for non-linear elements, use this to stamp values that don't change each
    // iteration, and call stampRightSide() or stampNonLinear() as needed
    public void stamp() {
    }

    /**
     * [SP_AGA_03_13] Sets the fields that {@link #stamp()} writes besides the matrix and that the
     * drawing or a reading shows (a current source's current, a potentiometer's resistances),
     * as the stamp would set them, without stamping. Called after a node analysis that leaves
     * the stamp to a later run or reading ({@code CircuitSimulator.analyseNodes}), so the
     * drawing and the layout show what they showed when that analysis stamped at once. The
     * element validation of the analysis has run. Default: nothing (the stamp writes no such
     * field).
     * <p>
     * Not covered: a relay coil's stamp also sets the positions of its contacts
     * ({@code RelayCoilElm.setSwitchPositions}, through the element list that only the stamp
     * receives). Setting them here would change the topology the later stamp sees for contacts
     * listed before the coil, so a contact keeps its loaded position until the stamp; the two
     * differ only when a coil's state and its contacts' saved positions disagree.
     */
    public void applyStampedValues() {
    }

    // stamp matrix values for non-linear elements
    public void doStep() {
    }

    public void delete() {
        clearMouseElmRef(this);
        if (circuitDocument != null) {
            circuitDocument.adjustableManager.deleteSliders(this);
        }
    }

    public void startIteration() {
    }

    // get voltage of x'th node
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public double getPostVoltage(int x) {
        return getNodeState(x).voltage;
    }

    // clearer alias; backed by NodeState (not legacy volts[])
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public final double getNodeVoltage(int n) {
        return getNodeState(n).voltage;
    }

    // set voltage of x'th node, called by simulator logic
    public void setNodeVoltage(int n, double c) {
        getNodeState(n).voltage = c;
        calculateCurrent();
    }

    /**
     * Sets node voltage without triggering {@link #calculateCurrent()}.
     *
     * Intended for UI/helpers that need consistent per-pin voltages for drawing or exporting
     * but must not mutate simulation state.
     */
    public final void setNodeVoltageDirect(int n, double c) {
        getNodeState(n).voltage = c;
    }

    // calculate current in response to node voltages changing
    void calculateCurrent() {
    }

    // calculate post locations and other convenience values used for drawing.
    // Called when element is moved
    public void setPoints() {
        geom().updatePointsFromEndpoints();
    }

    /** [SP_ELB_02_08] A part of a subcircuit takes the place that its line has on the sheet. */
    void takePlace(int x, int y, int x2, int y2) {
        setEndpoints(x, y, x2, y2);
        setPoints();
    }

    // calculate lead points for an element of length len. Handy for simple
    // two-terminal elements.
    // Posts are where the user connects wires; leads are ends of wire stubs drawn
    // inside the element.
    void calcLeads(int len) {
        geom().calcLeads(len);
    }

    /** [SP_EDI_02_08] Whether the grid decides where a pin of this element stands. */
    boolean hasGridPins() {
        return false;
    }

    /** The grid the pins of this element are laid out with. */
    int pinGrid() {
        return hasFlag(FLAG_GRID_SMALL) ? 8 : hasFlag(FLAG_GRID_LARGE) ? 16 : circuitEditor().gridSize;
    }

    /**
     * Rounds a coordinate of a pin to {@link #pinGrid}. An element with a grid of its own counts it
     * from {@code origin}, a post of the element, so a move by one cell of the other grid keeps its shape.
     */
    int snapPin(int value, int origin) {
        return snapPin(value, origin, pinGrid());
    }

    int snapPin(int value, int origin, int grid) {
        if (!hasFlag(FLAG_GRID_SMALL | FLAG_GRID_LARGE)) {
            return circuitEditor().snapGrid(value);
        }
        return origin + ((value - origin + grid / 2 - 1) & -grid);
    }

    /**
     * The grid for the gate of an SCR or a triac with leads of the given length. One that kept the
     * large grid and was then made too short for it takes the small one instead of collapsing.
     */
    int gateGrid(double leadlen) {
        int grid = pinGrid();
        return hasFlag(FLAG_GRID_LARGE) && leadlen < grid + leadlen % grid ? 8 : grid;
    }

    /** The circuit gets another grid: the pins stay where {@code grid} has put them. */
    public void keepPinGrid(int grid) {
        if (hasGridPins() && !hasFlag(FLAG_GRID_SMALL | FLAG_GRID_LARGE)) {
            flags |= grid == 8 ? FLAG_GRID_SMALL : FLAG_GRID_LARGE;
        }
    }

    // adjust leads so that the point exactly between them is a grid point (so we
    // can place a terminal there)
    void adjustLeadsToGrid(boolean flipX, boolean flipY) {
        geom().adjustLeadsToGrid(flipX, flipY);
    }

    void draw2Leads(Graphics g) {
        if (nodeStates != null && nodeStates.length >= 2) {
            ElmGeometry geom = geom();
            // draw first lead
            setVoltageColor(g, getNodeState(0).voltage);
            drawThickLine(g, geom.getPoint1(), geom.getLead1());

            // draw second lead
            setVoltageColor(g, getNodeState(1).voltage);
            drawThickLine(g, geom.getLead2(), geom.getPoint2());
        }
    }

    // draw current dots from point a to b
    void drawDots(Graphics g, Point pa, Point pb, double pos) {
        if ((!circuitDocument.isRunning()) || pos == 0 || !circuitDocument.getDisplaySettings().showDots()) {
            return;
        }
        int dx = pb.x - pa.x;
        int dy = pb.y - pa.y;
        double dn = Math.sqrt(dx * dx + dy * dy);
        g.setColor(colorSettings().getCurrentColor());
        int ds = 16;
        if (pos == CURRENT_TOO_FAST || pos == -CURRENT_TOO_FAST) {
            // current is moving too fast, avoid aliasing by drawing dots at
            // random position with transparent yellow line underneath
            g.save();
            g.setLineWidth(4);
            g.setAlpha(.5);
            g.drawLine(pa, pb);
            g.restore();
            pos = Random.nextDouble() * ds;
        }
        pos %= ds;
        if (pos < 0)
            pos += ds;
        for (double di = pos; di < dn; di += ds) {
            int x0 = (int) (pa.x + di * dx / dn);
            int y0 = (int) (pa.y + di * dy / dn);
            g.fillRect(x0 - 2, y0 - 2, 4, 4);
        }
    }

    // draw second point to xx, yy
    public void drag(int xx, int yy) {
        geom().dragTo(xx, yy);
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void move(int dx, int dy) {
        geom().translate(dx, dy);
    }

    /** @return the outline of the case, when the element is drawn as a box with pins; else null */
    public Rectangle getCase() {
        return null;
    }

    // called when an element is done being dragged out; returns true if it's zero
    // size and should be deleted
    public boolean creationFailed() {
        return geom().isZeroSize();
    }

    // this is used to set the position of an internal element so we can draw it
    // inside the parent
    void setPosition(int x_, int y_, int x2_, int y2_) {
        geom().setEndpoints(x_, y_, x2_, y2_);
        setPoints();
    }

    /**
     * Canonical endpoint mutation API. Prefer this over writing directly to x/y/x2/y2.
     */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public final void setEndpoints(int x1, int y1, int x2, int y2) {
        geom().setEndpoints(x1, y1, x2, y2);
    }

    /**
     * The end of the drawn line: the stored end, or the second post of an element that draws it
     * elsewhere (see {@link ElmGeometry#setDrawnEnd}).
     */
    public final Point getDrawnEnd() {
        return geom().isDrawnEndMoved() ? new Point(geom().getPoint2()) : new Point(getX2(), getY2());
    }

    // determine if moving this element by (dx,dy) will put it on top of another
    // element. Selected elements move along, so they are not in the way.
    public boolean allowMove(int dx, int dy) {
        ElmGeometry g = geom();
        int nx = g.getX1() + dx;
        int ny = g.getY1() + dy;
        int nx2 = g.getX2() + dx;
        int ny2 = g.getY2() + dy;
        for (CircuitElm ce : simulator().elmList) {
            if (ce.isSelected()) {
                continue;
            }
            ElmGeometry cg = ce.geom();
            if (cg.getX1() == nx && cg.getY1() == ny && cg.getX2() == nx2 && cg.getY2() == ny2) {
                return false;
            }
            if (cg.getX1() == nx2 && cg.getY1() == ny2 && cg.getX2() == nx && cg.getY2() == ny) {
                return false;
            }
        }
        return true;
    }

    public void movePoint(int n, int dx, int dy) {
        geom().movePoint(n, dx, dy);
    }

    public void flipX(int center2, int count) {
        geom().flipX(center2);
    }

    public void flipY(int center2, int count) {
        geom().flipY(center2);
    }

    public void flipXY(int xmy, int count) {
        geom().flipXY(xmy);
    }

    public void flipPosts() {
        geom().flipPosts();
    }

    public void drawPosts(Graphics g) {
        // we normally do this in updateCircuit() now because the logic is more
        // complicated.
        // we only handle the case where we have to draw all the posts. That happens
        // when
        // this element is selected or is being created
        if (circuitEditor().dragElm == null && !needsHighlight()) {
            return;
        }
        if (circuitEditor().mouseMode == MouseMode.DRAG_ROW || circuitEditor().mouseMode == MouseMode.DRAG_COLUMN) {
            return;
        }
        for (int i = 0; i != getPostCount(); i++) {
            Point p = getPost(i);
            drawPost(g, p);
        }
    }

    /**
     * Number of resize handles drawn for this element.
     *
     * Most elements have up to 2 handles (endpoints). Elements with 0 or 1 posts
     * default to 0/1 handles respectively. Elements can override this to expose
     * more handles (e.g., 4-corner resizing).
     */
    public int getNumHandles() {
        int pc = getPostCount();
        if (pc <= 1) {
            return pc;
        }
        return 2;
    }

    /**
     * Handle location for the given handle index.
     */
    public Point getHandlePoint(int n) {
        return geom().getHandlePoint(n);
    }

    /** [SP_EDI_02_10] From the start to the end of the element when it is dropped from the toolbar. */
    public Point getDropSize() {
        return new Point(64, 0);
    }

    /**
     * If true, the element should be created at a nominal size and must not be
     * resized by dragging during creation.
     */
    public boolean isFixedSizeOnCreate() {
        return false;
    }

    /**
     * True when the editor places this element only horizontally or vertically: its
     * start-end line is the drawing axis (the editor drag and endpoint moves snap it to an
     * axis). The Agent API rejects a diagonal start/end for such an element
     * ([SP_AGA_03_01] not_axis_aligned). An element whose end is the corner of a resize box
     * (a diagonal end is legitimate) overrides this to return false.
     */
    public boolean isAxisBound() {
        return noDiagonal;
    }

    /**
     * Called while creating an element when {@link #isFixedSizeOnCreate()} is true.
     * Default behavior is to translate the element so its first point follows the cursor.
     */
    public void dragFixedSize(int gridX, int gridY) {
        geom().dragFixedSize(gridX, gridY);
    }

    public void drawHandles(Graphics g, Color c) {
        g.setColor(c);
        int hc = getNumHandles();
        for (int i = 0; i < hc; i++) {
            Point p = getHandlePoint(i);
            if (p == null) {
                continue;
            }
            if (lastHandleGrabbed == -1) {
                g.fillRect(p.x - 3, p.y - 3, 7, 7);
            } else if (lastHandleGrabbed == i) {
                g.fillRect(p.x - 4, p.y - 4, 9, 9);
            } else {
                g.fillRect(p.x - 3, p.y - 3, 7, 7);
            }
        }
    }

    public int getHandleGrabbedClose(int xtest, int ytest, int deltaSq, int minSize) {
        lastHandleGrabbed = -1;
        int hc = getNumHandles();
        if (hc <= 0) {
            return -1;
        }

        // Avoid grabbing handles on elements that are effectively too small.
        if (hc >= 2) {
            Point p0 = getHandlePoint(0);
            Point p1 = (hc > 2) ? getHandlePoint(2) : getHandlePoint(1);
            if (p0 != null && p1 != null && Graphics.distanceSq(p0.x, p0.y, p1.x, p1.y) < minSize) {
                return -1;
            }
        }

        for (int i = 0; i < hc; i++) {
            Point p = getHandlePoint(i);
            if (p != null && Graphics.distanceSq(p.x, p.y, xtest, ytest) <= deltaSq) {
                lastHandleGrabbed = i;
                break;
            }
        }
        return lastHandleGrabbed;
    }

    // number of voltage sources this element needs
    public int getVoltageSourceCount() {
        return 0;
    }

    // number of internal nodes (nodes not visible in UI that are needed for
    // implementation)
    public int getInternalNodeCount() {
        return 0;
    }

    // notify this element that its pth node is n. This value n can be passed to
    // stampMatrix()
    public void setNode(int p, int n) {
        getNodeState(p).node = n;
    }

    // notify this element that its nth voltage source is v. This value v can be
    // passed to stampVoltageSource(), etc and will be passed back in calls to
    // setCurrent()
    public void setVoltageSource(int n, int v) {
        // default implementation only makes sense for subclasses with one voltage
        // source. If we have 0 this isn't used, if we have >1 this won't work
        voltSource = v;
    }

    // int getVoltageSource() { return voltSource; } // Never used except for debug
    // code which is commented out

    double getVoltageDiff() {
        return getNodeState(0).voltage - getNodeState(1).voltage;
    }

    /**
     * @return the voltage difference this element reports ({@link #getVoltageDiff()}: post 0
     *         minus post 1 unless the element defines its own), for readers outside the package
     */
    public final double getReportedVoltageDiff() {
        return getVoltageDiff();
    }

    public boolean nonLinear() {
        return false;
    }

    public int getPostCount() {
        return 2;
    }

    // get (global) node number of nth node
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public int getNode(int n) {
        return getNodeState(n).node;
    }

    // get position of nth node
    public Point getPost(int n) {
        ElmGeometry geom = geom();
        return (n == 0) ? geom.getPoint1() : (n == 1) ? geom.getPoint2() : null;
    }

    // return post we're connected to (for wires, so we can optimize them out in
    // calculateWireClosure())
    public Point getConnectedPost() {
        return geom().getPoint2();
    }

    public int getNodeAtPoint(int xp, int yp) {
        for (int i = 0; i < getPostCount(); i++) {
            Point p = getPost(i);
            if (p.x == xp && p.y == yp) {
                return i;
            }
        }
        return 0;
    }

    public static void drawPost(Graphics g, Point pt) {
        g.setColor(postColor());
        g.fillOval(pt.x - 3, pt.y - 3, 7, 7);
    }

    // set/adjust bounding box used for selecting elements. getCircuitBounds() does
    // not use this!
    void setBbox(int x1, int y1, int x2, int y2) {
        geom().setBbox(x1, y1, x2, y2);
    }

    // set bounding box for an element from p1 to p2 with width w
    public void setBbox(Point p1, Point p2, double w) {
        geom().setBbox(p1, p2, w);
    }

    // enlarge bbox to contain an additional rectangle
    void adjustBbox(int x1, int y1, int x2, int y2) {
        geom().adjustBbox(x1, y1, x2, y2);
    }

    void adjustBbox(Point p1, Point p2) {
        geom().adjustBbox(p1, p2);
    }

    // needed for calculating circuit bounds (need to special-case centered text
    // elements)
    public boolean isCenteredText() {
        return false;
    }

    // ---------------------------------------------------------------- [SP_AGA_03_13] text layout

    /**
     * [SP_AGA_03_13] Places every string the element draws: one {@link TextPlacement} per string
     * (font, anchor in circuit pixels, alignment, baseline, over-bar, live, transient, group).
     * {@code draw()} paints these placements through a {@link PaintingTextLayout}
     * ({@link #paintTexts}); {@code checkLayout} measures them through a
     * {@link MeasuringTextLayout}. Pure: it reads only the element's properties and geometry, the
     * document options, the session language and {@code highlighted}, and writes no field.
     * Default: no text.
     *
     * @param highlighted the element is highlighted ({@link #isLayoutHighlighted}); placements
     *                    made only when it is true are transient. {@code checkLayout} passes false.
     */
    public void layoutTexts(TextLayout out, boolean highlighted) {
    }

    /**
     * [SP_AGA_03_13] Coverage: false for a class that still draws a text outside
     * {@link #layoutTexts} (it reports {@code text_not_covered}; the live harness check
     * {@code text_sites} enforces the declaration); true for a class whose texts all go through
     * its layout, and for a class without text.
     */
    public boolean textLayoutCovered() {
        return true;
    }

    /**
     * [SP_AGA_03_13] The {@code highlighted} input of the painting layout: the element needs the
     * highlight (selected, hovered, its scope hovered, the plot's Y element) or is being dragged.
     */
    protected boolean isLayoutHighlighted() {
        return needsHighlight() || (circuitDocument != null && circuitEditor().dragElm == this);
    }

    /** [SP_AGA_03_13] An empty painting layout over {@code g} (for a layout call of its own). */
    protected PaintingTextLayout newPaintingLayout(Graphics g) {
        return PaintingTextLayout.of(this, g);
    }

    /** [SP_AGA_03_13] The element's placements, ready to be painted group by group from draw(). */
    protected PaintingTextLayout paintTexts(Graphics g) {
        PaintingTextLayout t = PaintingTextLayout.of(this, g);
        layoutTexts(t, isLayoutHighlighted());
        return t;
    }

    /**
     * [SP_AGA_03_13] Places a centred (cx) or left-aligned text at (x, y) on the middle baseline;
     * painting widens the bounding box by its advance width and font size (as drawCenteredText
     * did).
     */
    TextPlacement layoutCentered(TextLayout out, String s, int x, int y, boolean cx, Font f, int group) {
        int w = (int) out.measureWidth(s, f);
        int h2 = f.getSize() / 2;
        TextPlacement p = new TextPlacement(s, f, x, y).baseline(TextPlacement.Baseline.MIDDLE)
                .align(cx ? TextPlacement.Align.CENTER : TextPlacement.Align.LEFT).group(group);
        if (cx) {
            p.widenBbox(x - w / 2, y - h2, x + w / 2, y + h2);
        } else {
            p.widenBbox(x, y - h2, x + w, y + h2);
        }
        out.add(p);
        return p;
    }

    /**
     * [SP_AGA_03_13] Places a component value (resistor ohms, etc.) beside the middle of the
     * element, {@code hs} pixels off its axis, in the value font and the foreground colour:
     * above a horizontal part, right of a vertical part, left of a vertical voltage source or a
     * part drawn from lower left to upper right. Rails and sweeps anchor it at their end point.
     *
     * @return the placement, or null for an empty string
     */
    TextPlacement layoutValue(TextLayout out, String s, double hs, int group, boolean live) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        ElmGeometry geom = geom();
        int x1 = geom.getX1();
        int y1 = geom.getY1();
        int x2 = geom.getX2();
        int y2 = geom.getY2();
        Font f = valueFont();
        int w = (int) out.measureWidth(s, f);
        int ya = f.getSize() / 2;
        int xc, yc;
        if (this instanceof RailElm || this instanceof SweepElm) {
            xc = x2;
            yc = y2;
        } else {
            xc = (x2 + x1) / 2;
            yc = (y2 + y1) / 2;
        }
        int dpx = (int) (getDpx1() * hs);
        int dpy = (int) (getDpy1() * hs);
        TextPlacement p;
        if (dpx == 0) {
            p = new TextPlacement(s, f, xc - w / 2, yc - abs(dpy) - 2);
        } else {
            int xx = xc + abs(dpx) + 2;
            if (this instanceof VoltageElm || (x1 < x2 && y1 > y2)) {
                xx = xc - (w + abs(dpx) + 2);
            }
            p = new TextPlacement(s, f, xx, yc + dpy + ya);
        }
        p.color(foregroundColor()).group(group).live(live);
        out.add(p);
        return p;
    }

    /**
     * [SP_AGA_03_13] Places the text of a labelled node beyond the end of its stem pt1→pt2:
     * centred below or above a vertical stem, after or before a horizontal one, on the middle
     * baseline. A leading {@code /} draws an over-bar instead. Painting widens the bounding box by
     * the text (as drawLabeledNode did).
     */
    TextPlacement layoutLabel(TextLayout out, String str, Point pt1, Point pt2, Font f, int group) {
        boolean lineOver = false;
        if (str.startsWith("/")) {
            lineOver = true;
            str = str.substring(1);
        }
        int w = (int) out.measureWidth(str, f);
        int h = f.getSize();
        int x = pt2.x, y = pt2.y;
        if (pt1.y != pt2.y) {
            x -= w / 2;
            y += sign(pt2.y - pt1.y) * h;
        } else {
            if (pt2.x > pt1.x) {
                x += 4;
            } else {
                x -= 4 + w;
            }
        }
        TextPlacement p = new TextPlacement(str, f, x, y).baseline(TextPlacement.Baseline.MIDDLE).group(group)
                .widenBbox(x, y - h / 2, x + w, y + h / 2);
        if (lineOver) {
            int ya = y - h / 2 - 1;
            p.overBar(x, x + w, ya);
        }
        out.add(p);
        return p;
    }

    // Paint wrappers of the shared helpers ([SP_AGA_03_13] layout classes until PL_AGA Phase 16b)

    /** Paints a centred (cx) or left-aligned text in font {@code f} ({@link #layoutCentered}). */
    void drawCenteredText(Graphics g, String s, int x, int y, boolean cx, Font f) {
        PaintingTextLayout t = PaintingTextLayout.of(this, g);
        layoutCentered(t, s, x, y, cx, f, 0);
        t.paintAll();
    }

    /** Paints a component value ({@link #layoutValue}). hs = offset */
    void drawValues(Graphics g, String s, double hs) {
        PaintingTextLayout t = PaintingTextLayout.of(this, g);
        layoutValue(t, s, hs, 0, false);
        t.paintAll();
    }

    /** Paints the text of a labelled node in font {@code f} ({@link #layoutLabel}). */
    public void drawLabeledNode(Graphics g, String str, Point pt1, Point pt2, Font f) {
        PaintingTextLayout t = PaintingTextLayout.of(this, g);
        layoutLabel(t, str, pt1, pt2, f, 0);
        t.paintAll();
    }

    void drawCoil(Graphics g, int hs, Point p1, Point p2,
            double v1, double v2) {
        double len = distance(p1, p2);

        g.save();
        g.setLineWidth(THICK_LINE_WIDTH);
        g.transform(((double) (p2.x - p1.x)) / len, ((double) (p2.y - p1.y)) / len,
                -((double) (p2.y - p1.y)) / len, ((double) (p2.x - p1.x)) / len, p1.x, p1.y);
        if (circuitDocument.getDisplaySettings().showVoltage()) {
            CanvasGradient grad = g.createLinearGradient(0, 0, len, 0);
            grad.addColorStop(0, getVoltageColor(g, v1).getHexValue());
            grad.addColorStop(1.0, getVoltageColor(g, v2).getHexValue());
            g.setStrokeStyle(grad);
        }
        g.setLineCap(LineCap.ROUND);
        g.scale(1, hs > 0 ? 1 : -1);

        int loop;
        // draw more loops for a longer coil
        int loopCt = (int) Math.ceil(len / 11);
        for (loop = 0; loop != loopCt; loop++) {
            double start = len * loop / loopCt;
            g.beginPath();
            g.moveTo(start, 0);
            g.arc(len * (loop + .5) / loopCt, 0, len / (2 * loopCt), Math.PI, Math.PI * 2);
            g.lineTo(len * (loop + 1) / loopCt, 0);
            g.stroke();
        }

        g.restore();
    }

    Polygon getSchmittPolygon(float gsize, float ctr) {
        Point[] pts = newPointArray(6);
        float hs = 3 * gsize;
        float h1 = 3 * gsize;
        float h2 = h1 * 2;
        ElmGeometry geom = geom();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        double len = distance(lead1, lead2);
        interpPoint(lead1, lead2, pts[0], ctr - h2 / len, hs);
        interpPoint(lead1, lead2, pts[1], ctr + h1 / len, hs);
        interpPoint(lead1, lead2, pts[2], ctr + h1 / len, -hs);
        interpPoint(lead1, lead2, pts[3], ctr + h2 / len, -hs);
        interpPoint(lead1, lead2, pts[4], ctr - h1 / len, -hs);
        interpPoint(lead1, lead2, pts[5], ctr - h1 / len, hs);
        return createPolygon(pts);
    }

    // update dot positions (curcount) for drawing current (simple case for single
    // current)
    void updateDotCount() {
        curcount = updateDotCount(current, curcount);
    }

    // update dot positions (curcount) for drawing current (general case for
    // multiple currents)
    double updateDotCount(double cur, double cc) {
        if (!circuitDocument.isRunning()) {
            return cc;
        }
        double cadd = cur * currentMult();
        // no current yet: a NaN in the count would never leave it
        if (Double.isNaN(cadd)) {
            return cc;
        }
        if (cadd > 6 || cadd < -6) {
            return CURRENT_TOO_FAST;
        }
        if (cc == CURRENT_TOO_FAST) {
            cc = 0;
        }
        cadd %= 8;
        return cc + cadd;
    }

    // update and draw current for simple two-terminal element
    void doDots(Graphics g) {
        updateDotCount();
        if (circuitEditor().dragElm != this) {
            ElmGeometry geom = geom();
            drawDots(g, geom.getPoint1(), geom.getPoint2(), curcount);
        }
    }

    void doAdjust() {
    }

    void setupAdjust() {
    }

    // get component info for display in lower right
    public void getInfo(String[] arr) {
    }

    int getBasicInfo(String[] arr) {
        arr[1] = "I = " + getCurrentDText(getCurrent());
        arr[2] = "Vd = " + getVoltageDText(getVoltageDiff());
        return 3;
    }

    public String getScopeText(int v) {
        String[] info = new String[10];
        getInfo(info);
        return info[0];
    }

    public Color getVoltageColor(Graphics g, double volts) {
        if (needsHighlight()) {
            return colorSettings().getSelectColor();
        }
        if (!circuitDocument.getDisplaySettings().showVoltage()) {
            return colorSettings().getBackgroundColor();
        }
        return colorSettings().getVoltageColor(volts);
    }

    void setVoltageColor(Graphics g, double volts) {
        g.setColor(getVoltageColor(g, volts));
    }

    // yellow argument is unused, can't remember why it was there
    public void setPowerColor(Graphics g, boolean yellow) {
        if (!circuitDocument.getDisplaySettings().showPower()) {
            return;
        }
        setPowerColor(g, getPower());
    }

    public void setPowerColor(Graphics g, double w0) {
        if (!circuitDocument.getDisplaySettings().showPower()) {
            return;
        }
        if (needsHighlight()) {
            g.setColor(colorSettings().getSelectColor());
            return;
        }
        w0 *= powerMult();
        g.setColor(colorSettings().getPowerColor(w0));
    }

    void setConductanceColor(Graphics g, double w0) {
        w0 *= powerMult();
        // System.out.println(w);
        double w = (w0 < 0) ? -w0 : w0;
        if (w > 1) {
            w = 1;
        }
        int rg = (int) (w * 255);
        g.setColor(new Color(rg, rg, rg));
    }

    public double getPower() {
        return getVoltageDiff() * getCurrent();
    }

    public double getScopeValue(int x) {
        return (x == Scope.VAL_CURRENT) ? getCurrent() : (x == Scope.VAL_POWER) ? getPower() : getVoltageDiff();
    }

    public int getScopeUnits(int x) {
        return (x == Scope.VAL_CURRENT) ? Scope.UNITS_A : (x == Scope.VAL_POWER) ? Scope.UNITS_W : Scope.UNITS_V;
    }

    /** [SP_ELB_02_09] @return the voltage of a logic 1 this element gives, or NaN when it has none */
    double getLogicVoltage() {
        return Double.NaN;
    }

    /** Changes the voltage of a logic 1, not the one a new element gets. */
    void setLogicVoltage(double voltage) {
    }

    public EditInfo getEditInfo(int n) {
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
    }

    // get number of nodes that can be retrieved by getConnectionNode()
    public int getConnectionNodeCount() {
        return getPostCount();
    }

    // get nodes that can be passed to getConnection(), to test if this element
    // connects
    // those two nodes; this is the same as getNode() for all but labeled nodes.
    public int getConnectionNode(int n) {
        return getNode(n);
    }

    // are n1 and n2 connected by this element? this is used to determine
    // unconnected nodes, and look for loops
    public boolean getConnection(int n1, int n2) {
        return true;
    }

    // is n1 connected to ground somehow?
    public boolean hasGroundConnection(int n1) {
        return false;
    }

    /**
     * [SP_AGA_03_05] {@code no_dc_path}
     *
     * @return true when the element itself sets a direct current or a voltage between this post and
     *         ground. A controlled current source to ground does, though for the solver
     *         ({@link #hasGroundConnection}) it holds no node.
     */
    public boolean leadsDirectCurrentToGround(int post) {
        return hasGroundConnection(post);
    }

    /**
     * [SP_AGA_03_05] {@code no_dc_path}
     *
     * @return true when a direct current can pass inside the element between these posts in some state
     *         of it; {@link #getConnection} is what the solver goes by
     */
    public boolean passesDirectCurrent(int a, int b) {
        return getConnection(a, b);
    }

    /**
     * [SP_AGA_03_05] {@code no_dc_path}
     *
     * @return true when the post is an input that sets no level itself: a base, a gate, an input of an
     *         amplifier or of logic; something else in the circuit has to lead a direct current to it
     */
    public boolean needsBias(int post) {
        return false;
    }

    /** @return the highest frequency the element makes itself, in Hz, or 0 */
    public double getHighestFrequency() {
        return 0;
    }

    // is this a wire or equivalent to a wire? (used for circuit validation)
    public boolean isWireEquivalent() {
        return false;
    }

    /** @return true when an ideal wire inside the element joins some of its posts, see {@link #isWireBetween} */
    public boolean hasWires() {
        return isWireEquivalent();
    }

    /** @return true when an ideal wire inside the element joins these two posts (no resistance at all) */
    public boolean isWireBetween(int n1, int n2) {
        return isWireEquivalent() && getConnection(n1, n2);
    }

    // is this a wire we can remove?
    public boolean isRemovableWire() {
        return false;
    }

    /**
     * [SP_ELB_02_07] An ideal voltage source holds post n against ground, as in a rail, a logic
     * input or the output of a gate: joined to ground or to another such post, it has no solution.
     */
    public boolean isIdealOutput(int n) {
        return false;
    }

    /** Posts n1 &lt; n2 are joined by a wire that is a 0 V source of this element, not by way of a third post. */
    public boolean isContact(int n1, int n2) {
        return isWireBetween(n1, n2);
    }

    /** Resistance of a contact that closes a loop of wires, where an ideal one has no definite current. */
    private static final double LOOP_CONTACT_RESISTANCE = 1e-3;
    private boolean inWireLoop;

    /** Set by the validation of each analysis, before the stamp. */
    public void setInWireLoop(boolean inLoop) {
        inWireLoop = inLoop;
    }

    /** Stamps the contact between two nodes of this element ({@link #isContact}). */
    void stampContact(int n1, int n2, int vs) {
        simulator().stampWire(n1, n2, vs, inWireLoop ? LOOP_CONTACT_RESISTANCE : 0);
    }

    /** Ties a node that may have nothing else on it to ground through 100 MOhm. */
    void stampOpenPin(int node) {
        simulator().stampResistor(node, 0, 1e8);
    }

    /**
     * [SP_IOF_02_09] Writes the element into a SPICE netlist; nets and names come from the sheet.
     *
     * @return false when it has no equivalent there, true also when it has no influence on the circuit
     */
    boolean writeSpice(SpiceSheet sheet) {
        return getPostCount() == 0;
    }

    public boolean isIdealCapacitor() {
        return false;
    }

    public boolean canViewInScope() {
        return getPostCount() <= 2;
    }

    public boolean canFlipX() {
        return true;
    }

    public boolean canFlipY() {
        return true;
    }

    public boolean canFlipXY() {
        return canFlipX() || canFlipY();
    }

    /** A turn by 90 degrees is made of two flips. */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public final boolean canRotate() {
        return canFlipXY() && canFlipY();
    }

    public boolean needsHighlight() {
        CircuitElm mouseElmRef = getMouseElmRef();
        return mouseElmRef == this || selected || circuitEditor().plotYElm == this ||
        // Test if the current mouseElm is a ScopeElm and, if so, does it belong to this
        // elm
                (mouseElmRef instanceof ScopeElm && ((ScopeElm) mouseElmRef).elmScope.getCircuitElm() == this);
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public boolean isSelected() {
        return selected;
    }

    public boolean canShowValueInScope(int v) {
        return false;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    public void selectRect(Rectangle r, boolean add) {
        if (r.intersects(geom().getBoundingBox())) {
            selected = true;
        } else if (!add) {
            selected = false;
        }
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public Rectangle getBoundingBox() {
        return geom().getBoundingBox();
    }

    public boolean needsShortcut() {
        return getShortcut() > 0;
    }

    public int getShortcut() {
        return 0;
    }

    public void setMouseElm(boolean v) {
        if (v) {
            setMouseElmRef(this);
        } else {
            clearMouseElmRef(this);
        }
    }

    public void draggingDone() {
    }

    public int getMouseDistance(int gx, int gy) {
        return geom().getMouseDistanceSq(gx, gy);
    }

    public String dumpModel() {
        return null;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public boolean isMouseElm() {
        return getMouseElmRef() == this;
    }

    public void updateModels() {
    }

    public void stepFinished() {
    }

    /**
     * [SP_UND_02_06] State an undo entry keeps beside the text of the circuit, because the text has
     * no place for it: a phase or a position that goes with the time of the circuit, which a file
     * starts anew.
     *
     * @return the values for {@link #setUnsavedState}, or null when there are none
     */
    public double[] getUnsavedState() {
        return null;
    }

    /** Puts back what {@link #getUnsavedState} gave for this element; the circuit has its time again. */
    public void setUnsavedState(double[] values) {
    }

    /**
     * An attempt of a step did not converge: the nodes have the voltages of the last finished step
     * again, and {@link #startIteration()} follows with a smaller time step, or the step is given up.
     * An element that changed its state in startIteration() or with the node voltages puts it back.
     */
    public void stepFailed() {
    }

    // get current flowing into node n out of this element
    public double getCurrentIntoNode(int n) {
        // if we take out the getPostCount() == 2 it gives the wrong value for rails
        if (n == 0 && getPostCount() == 2) {
            return -current;
        } else {
            return current;
        }
    }

    // JS Interface
    String getClassName() {
        String className = getClass().getName();
        int lastDotPos = className.lastIndexOf('.');
        return lastDotPos > 0 ? className.substring(lastDotPos + 1) : className;
    }

    native JsArrayString getJsArrayString() /*-{ return []; }-*/;

    // JS Interface
    JsArrayString getInfoJS() {
        JsArrayString jsarr = getJsArrayString();
        String[] arr = new String[20];
        getInfo(arr);
        for (int i = 0; arr[i] != null; i++) {
            jsarr.push(arr[i]);
        }
        return jsarr;
    }

    // JS Interface
    double getVoltageJS(int n) {
        if (nodeStates == null) {
            return 0;
        }
        return (n < 0 || n >= nodeStates.length) ? 0 : getNodeState(n).voltage;
    }
    
    // JS Interface - Set property value wrapper for JSNI
    boolean setPropertyJS(String property, double value) {
        return setPropertyValue(property, value);
    }

    public native void addJSMethods() /*-{
        var that = this;
        // Basic element info
        this.getId = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getElementId()(); });
        this.getType = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getClassName()(); });
        this.getTypeName = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getJsonTypeName()(); });
        this.getDescription = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getDescription()(); });
        this.getInfo = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getInfoJS()(); });
        
        // Electrical values
        this.getVoltageDiff = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getVoltageDiff()(); });
        this.getVoltage = $entry(function(n) { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getVoltageJS(I)(n); });
        this.getCurrent = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getCurrent()(); });
        this.getPower = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getPower()(); });
        this.getLabelName = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.LabeledNodeElm::getName()(); });
        
        // Element structure
        this.getPostCount = $entry(function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getPostCount()(); });
        
        // Property access
        this.setProperty = $entry(function(prop, val) { 
            return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::setPropertyJS(Ljava/lang/String;D)(prop, val); 
        });
        
        // Position
        this.getX = function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getX()(); };
        this.getY = function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getY()(); };
        this.getX2 = function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getX2()(); };
        this.getY2 = function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getY2()(); };
        
        // Selection
        this.isSelected = function() { return that.@com.lushprojects.circuitjs1.client.element.CircuitElm::selected; };
    }-*/;

    public native JavaScriptObject getJavaScriptObject() /*-{ return this; }-*/;

    // ==================== Pin Model ====================

    /**
     * Represents a single external connection pin (aka post) of this element.
     *
     * Pin coordinates are derived from {@link #getJsonPinPosition(int)} to preserve
     * element-specific overrides (e.g. TransformerElm).
     */
    public final class Pin {
        private final int index;
        private final String name;

        private Pin(int index, String name) {
            this.index = index;
            this.name = name;
        }

        public int getIndex() {
            return index;
        }

        public String getName() {
            return name;
        }

        public Point getPosition() {
            return CircuitElm.this.getJsonPinPosition(index);
        }

        public int getNode() {
            return CircuitElm.this.getNode(index);
        }

        public double getVoltage() {
            return CircuitElm.this.getPostVoltage(index);
        }

        public double getCurrentIntoNode() {
            return CircuitElm.this.getCurrentIntoNode(index);
        }
    }

    /**
     * Returns external pins for this element.
     *
     * Default implementation uses {@link #getJsonPinNames()} for names and the post
     * count for indices.
     */
    public Pin[] getPins() {
        int postCount = getPostCount();
        if (postCount <= 0) {
            return new Pin[0];
        }

        String[] pinNames = getJsonPinNames();
        int count = postCount;
        if (pinNames != null) {
            count = Math.min(count, pinNames.length);
        }

        Pin[] pins = new Pin[count];
        for (int i = 0; i < count; i++) {
            String name = (pinNames != null && i < pinNames.length) ? pinNames[i] : null;
            if (name == null || name.isEmpty()) {
                name = "pin" + (i + 1);
            }
            pins[i] = new Pin(i, name);
        }
        return pins;
    }

    public Pin getPin(int index) {
        if (index < 0 || index >= getPostCount()) {
            return null;
        }
        String[] pinNames = getJsonPinNames();
        String name = (pinNames != null && index < pinNames.length) ? pinNames[index] : null;
        if (name == null || name.isEmpty()) {
            name = "pin" + (index + 1);
        }
        return new Pin(index, name);
    }

    public Pin getPinByName(String name) {
        if (name == null) {
            return null;
        }
        for (Pin pin : getPins()) {
            if (name.equals(pin.getName())) {
                return pin;
            }
        }
        return null;
    }

    // Convenience overloads to avoid passing raw pin indices.

    public Point getPost(Pin pin) {
        return pin != null ? getPost(pin.getIndex()) : null;
    }

    public int getNode(Pin pin) {
        return pin != null ? getNode(pin.getIndex()) : 0;
    }

    public double getPostVoltage(Pin pin) {
        return pin != null ? getPostVoltage(pin.getIndex()) : 0;
    }

    public double getCurrentIntoNode(Pin pin) {
        return pin != null ? getCurrentIntoNode(pin.getIndex()) : 0;
    }

    public Point getJsonPinPosition(Pin pin) {
        return pin != null ? pin.getPosition() : null;
    }

    // ==================== JSON Export Methods ====================

    /**
     * Returns the JSON type name for this element.
     * Default implementation removes "Elm" suffix from class name.
     * Subclasses may override to provide a more specific name.
     * 
     * Examples: "ResistorElm" -> "Resistor", "TransistorElm" -> "Transistor"
     */
    public String getJsonTypeName() {
        String className = getClassName();
        if (className.endsWith("Elm")) {
            return className.substring(0, className.length() - 3);
        }
        return className;
    }

    /**
     * Returns a map of property names to values for JSON export.
     * Base implementation returns an empty map.
     * Subclasses should override to provide element-specific properties.
     * 
     * Property values should be formatted with units where appropriate,
     * e.g., "10 kOhm", "100 uF", "5 V"
     */
    public java.util.Map<String, Object> getJsonProperties() {
        return new java.util.LinkedHashMap<>();
    }

    /**
     * [SP_AGA_03_03] Conditional property keys: keys that {@link #getJsonProperties()} writes only
     * when their value differs from the default (a capacitor's series resistance, for example),
     * each mapped to that default in the same value format the exporter uses ("0 Ohm", false,
     * 0.5). Together with the keys of a fresh instance they form the complete key set of the
     * type. Consumed only by the agent catalogue and the agent {@code set} edit; an element whose
     * exporter writes a key conditionally must declare it here (subclasses add to super's map).
     */
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        return new java.util.LinkedHashMap<>();
    }

    /**
     * [SP_AGA_01_05] Read-only property keys: keys {@link #getJsonProperties()} writes but
     * {@link #applyJsonProperties} never reads, because the value is derived from the element's
     * geometry, flags, model or loaded data (a transformer's orientation, a chip's pin counts).
     * The agent catalogue marks them {@code readOnly}; subclasses add to super's set.
     */
    public java.util.Set<String> getJsonReadOnlyProperties() {
        return new java.util.LinkedHashSet<>();
    }

    /**
     * [SP_AGA_01_05] Catalogue label of a property whose value is not the value of any
     * edit-dialog row — the row shows a value derived from it (a transformer's dialog shows N1/N2
     * for the stored N2/N1) — or null to let the catalogue match the key to its row by value. A
     * key with a label here gets no slider seeds (the row's range is in the row's units).
     */
    public String getJsonPropertyLabel(String key) {
        return null;
    }

    /**
     * [SP_AGA_03_03] "Model names": the session model catalogue whose entry the text property
     * {@code key} names — {@code "diode"}, {@code "zener"} (diode models with a breakdown
     * voltage) or {@code "transistor"} — or null when the key is no model reference.
     */
    public String getJsonModelCatalogue(String key) {
        return null;
    }

    /**
     * [SP_AGA_01_05] What a user of the property {@code key} must know beyond its label (that the
     * simulation does not use it, for example), in English; null: nothing.
     */
    public String getJsonPropertyNote(String key) {
        return null;
    }

    /** [SP_AGA_01_05] The only values the text property {@code key} takes, or null when it takes any. */
    public String[] getJsonPropertyChoices(String key) {
        return null;
    }

    /**
     * [SP_AGA_01_05] What the symbol shows of pin {@code post} beside its name (clock, inverted,
     * output), in English; null: nothing.
     */
    public String getPinNote(int post) {
        return null;
    }

    /**
     * [SP_AGA_03_03] The model name this element was given that names no catalogue entry at the
     * time it was set up (it simulates with a fallback model: the default, or a copy registered
     * under that name), or null. A text import with a report rejects such an element.
     */
    public String getUnresolvedModelName() {
        return null;
    }

    /**
     * [SP_ELB_02_06] The name of a subcircuit that this element, or a part of it, is an instance of
     * and that has no definition it can be built from, or null.
     */
    public String getMissingSubcircuit() {
        return null;
    }

    /**
     * [SP_ELB_02_06] The same as {@link #getMissingSubcircuit()} for a subcircuit whose definition
     * is there and cannot be built, or null.
     */
    public String getBrokenSubcircuit() {
        return null;
    }

    /**
     * [SP_ELB_02_06] The name of a part whose number of pins is not that in the definition of its
     * subcircuit, or null.
     */
    public String getMisfitPart() {
        return null;
    }

    /**
     * [SP_AGA_03_03] Retries an unresolved model name after the whole content is read (a model
     * line may follow the element). Never creates a catalogue entry.
     *
     * @return true when the element now uses the model it was given
     */
    public boolean retryUnresolvedModel() {
        return false;
    }

    /**
     * [SP_AGA_03_03] Agent loads with a report: forgets the catalogue entry the fallback
     * registered under the unresolved name (a JSON load copies the previous model under it) and
     * goes back to the model the element had before, so the name stays unknown to the session.
     * User loads never call it.
     */
    public void dropUnresolvedModel() {
    }

    /**
     * Legacy text-format dump type of this element ({@code "r"}, {@code "403"}), or null for an
     * element that has no dump type (a drawing helper such as a standalone composite chip).
     */
    public String getDumpCode() {
        return getDumpType() == NO_DUMP_TYPE ? null : dumpTypeToken();
    }

    /**
     * Returns properties as a flat array [key1, value1, key2, value2, ...] for JSNI access.
     * Used by JavaScript API to get element properties.
     */
    public String[] getJsonPropertiesAsArray() {
        java.util.Map<String, Object> props = getJsonProperties();
        String[] result = new String[props.size() * 2];
        int i = 0;
        for (java.util.Map.Entry<String, Object> entry : props.entrySet()) {
            result[i++] = entry.getKey();
            result[i++] = entry.getValue() != null ? entry.getValue().toString() : null;
        }
        return result;
    }

    /**
     * Sets a property value by name.
     * Base implementation returns false.
     * Subclasses should override to handle their specific properties.
     * 
     * @param property Property name (e.g., "resistance", "capacitance")
     * @param value New value to set
     * @return true if property was set successfully, false otherwise
     */
    public boolean setPropertyValue(String property, double value) {
        // Base implementation does nothing
        return false;
    }

    /**
     * Returns an array of pin names for this element.
     * Default implementation returns generic names based on post count.
     * Subclasses should override to provide meaningful pin names
     * like "base", "collector", "emitter" for transistors.
     *
     * @deprecated Prefer {@link #getPins()} and {@link Pin#getName()}.
     */
    @Deprecated
    public String[] getJsonPinNames() {
        int postCount = getPostCount();
        if (postCount == 2) {
            return new String[] {"pin1", "pin2"};
        }
        String[] names = new String[postCount];
        for (int i = 0; i < postCount; i++) {
            names[i] = "pin" + (i + 1);
        }
        return names;
    }

    /**
     * [SP_AGA_DEC_06] Superseded JSON pin names that the JSON importer still reads, mapped to the
     * post index they named. Used only where a JSON file's {@code pins} / {@code state.pins} map
     * is read and the current pin name is absent; agent PostRefs never use these aliases.
     *
     * @return alias name to post index (0-based); empty by default
     */
    public java.util.Map<String, Integer> getJsonPinAliases() {
        return java.util.Collections.emptyMap();
    }

    /** Builds a {@link #getJsonPinAliases()} map from old names listed in post order. */
    protected static java.util.Map<String, Integer> jsonPinAliasMap(String... namesByPost) {
        java.util.Map<String, Integer> map = new java.util.LinkedHashMap<>();
        for (int i = 0; i < namesByPost.length; i++) {
            map.put(namesByPost[i], i);
        }
        return java.util.Collections.unmodifiableMap(map);
    }

    /**
     * Looks up the entry of a post in a JSON map keyed by pin name: the current name first, then
     * any {@link #getJsonPinAliases() alias} of that post.
     */
    protected <T> T jsonPinEntry(java.util.Map<String, T> map, int postIndex, String name) {
        T value = map.get(name);
        if (value != null) {
            return value;
        }
        for (java.util.Map.Entry<String, Integer> alias : getJsonPinAliases().entrySet()) {
            if (alias.getValue() == postIndex && map.containsKey(alias.getKey())) {
                return map.get(alias.getKey());
            }
        }
        return null;
    }

    /**
     * Returns the position of a specific pin/post.
     * Used for JSON export to get absolute coordinates.
     * 
     * @param pinIndex the index of the pin (0-based)
     * @return Point with x,y coordinates, or null if invalid index
     */
    /**
     * @deprecated Prefer {@link #getPins()} and {@link Pin#getPosition()}.
     */
    @Deprecated
    public Point getJsonPinPosition(int pinIndex) {
        if (pinIndex < 0 || pinIndex >= getPostCount()) {
            return null;
        }
        return getPost(pinIndex);
    }

    /**
     * Returns the start point (point1) for JSON export if it doesn't match the first pin.
     * Override in subclasses where point1 is not at the first pin position.
     * @return Point for _startpoint export, or null if point1 matches first pin
     */
    public Point getJsonStartPoint() {
        ElmGeometry geom = geom();
        // Default: point1 matches first pin, no need for _startpoint
        if (getPostCount() >= 1) {
            Pin firstPinObj = getPin(0);
            Point firstPin = firstPinObj != null ? firstPinObj.getPosition() : null;
            if (firstPin != null && firstPin.x == geom.getX1() && firstPin.y == geom.getY1()) {
                return null; // point1 matches first pin
            }
        }
        // point1 doesn't match first pin, export it
        return new Point(geom.getX1(), geom.getY1());
    }

    /**
     * Returns the end point (point2) for JSON export if it doesn't match the second pin.
     * Override in subclasses where point2 is not at the second pin position.
     * @return Point for _endpoint export, or null if point2 matches second pin
     */
    public Point getJsonEndPoint() {
        ElmGeometry geom = geom();
        // Default for single-terminal elements: always export endpoint
        if (getPostCount() == 1) {
            return new Point(geom.getX2(), geom.getY2());
        }
        // Default for 2+ terminal elements: point2 matches second pin
        if (getPostCount() >= 2) {
            Pin secondPinObj = getPin(1);
            Point secondPin = secondPinObj != null ? secondPinObj.getPosition() : null;
            if (secondPin != null && secondPin.x == geom.getX2() && secondPin.y == geom.getY2()) {
                return null; // point2 matches second pin
            }
        }
        // point2 doesn't match second pin, export it
        return new Point(geom.getX2(), geom.getY2());
    }

    // ==================== JSON State Export/Import Methods ====================

    /**
     * Returns the simulation state for this element.
     * The state includes pin voltages/currents and element-specific internal state.
     * Subclasses should override to add their specific state variables.
     * 
     * @return Map containing simulation state (never null; empty when there is none)
     */
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = new java.util.LinkedHashMap<>();
        
        // Add pin states with named pins
        Pin[] pinsArr = getPins();
        if (pinsArr.length > 0) {
            java.util.Map<String, Object> pins = new java.util.LinkedHashMap<>();
            String[] keys = jsonPinKeys(pinsArr);

            for (int k = 0; k < pinsArr.length; k++) {
                Pin pin = pinsArr[k];
                java.util.Map<String, Object> pinState = new java.util.LinkedHashMap<>();
                double voltage = pin.getVoltage();
                double current = pin.getCurrentIntoNode();

                // Only add if values are valid (not NaN or Infinite)
                if (Double.isFinite(voltage)) {
                    pinState.put("v", voltage);
                }
                if (Double.isFinite(current)) {
                    pinState.put("i", current);
                }

                if (!pinState.isEmpty()) {
                    pins.put(keys[k], pinState);
                }
            }

            if (!pins.isEmpty()) {
                state.put("pins", pins);
            }
        }
        
        // Never null: subclasses add their own entries to super.getJsonState(); the exporter
        // skips empty maps.
        return state;
    }

    /**
     * [SP_IOF_02_03] Keys of the "pins" maps of an element and of its state: the pin name, made
     * unique by appending the pin's 1-based index when a name repeats (chips name Q and Q-bar both "Q").
     */
    public static String[] jsonPinKeys(Pin[] pinsArr) {
        String[] keys = new String[pinsArr.length];
        java.util.Set<String> used = new java.util.HashSet<>();
        for (int i = 0; i < pinsArr.length; i++) {
            String key = pinsArr[i].getName();
            while (!used.add(key)) {
                key = key + "_" + (i + 1);
            }
            keys[i] = key;
        }
        return keys;
    }

    /**
     * [SP_ETR_02_04] Iterations of the first step after a load that a transistor asks for: gates,
     * inverters and switches do not save their outputs, and answer the zeros of the load until they
     * have seen the inputs. A step accepted before that would put a false pulse on a memory cell.
     */
    static final int MIN_ITERATIONS_AFTER_LOAD = 6;

    /**
     * [SP_ELC_02_06] For doStep() of a switch in its first step after a text load: its control was
     * not saved, so an iteration on the zeros of the load must not be the last one.
     */
    void iterateAfterLoad() {
        if (simulator().subIterations < 3) {
            simulator().converged = false;
        }
    }

    /** Whether the line goes on with a value: a '#' description at its end is not one. */
    static boolean hasMoreValues(StringTokenizer st) {
        String token = st.peekToken();
        return token != null && !token.startsWith("#");
    }

    /**
     * [SP_ELC_02_06] State at the end of a text line, which older files do not have.
     *
     * @return {@code count} values, null when the line has not all of them; a '#' description stays unread
     */
    static double[] readSavedState(StringTokenizer st, int count) {
        double[] v = new double[count];
        for (int i = 0; i != count; i++) {
            if (!hasMoreValues(st))
                return null;
            v[i] = parseDouble(st.nextToken(), Double.NaN);
            if (!Double.isFinite(v[i]))
                return null;
        }
        return v;
    }

    /**
     * Applies simulation state from JSON import.
     * Subclasses should override to handle their specific state variables.
     * 
     * @param state Map containing simulation state
     */
    public void applyJsonState(java.util.Map<String, Object> state) {
        if (state == null) {
            return;
        }
        
        // Apply pin voltages if present
        Object pinsObj = state.get("pins");
        if (pinsObj instanceof java.util.Map) {
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> pins = (java.util.Map<String, Object>) pinsObj;

            Pin[] pinsArr = getPins();
            String[] keys = jsonPinKeys(pinsArr);
            for (int k = 0; k < pinsArr.length; k++) {
                Pin pin = pinsArr[k];
                Object pinObj = jsonPinEntry(pins, pin.getIndex(), keys[k]);
                if (!(pinObj instanceof java.util.Map)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                java.util.Map<String, Object> pinState = (java.util.Map<String, Object>) pinObj;

                // Apply voltage
                Object voltageObj = pinState.get("v");
                if (voltageObj instanceof Number) {
                    double voltage = ((Number) voltageObj).doubleValue();
                    int i = pin.getIndex();
                    if (Double.isFinite(voltage) && i >= 0 && nodeStates != null && i < nodeStates.length) {
                        getNodeState(i).voltage = voltage;
                    }
                }
            }
        }
    }

    /**
     * Returns the bounds of this element as a map.
     * Used for JSON export. The map contains coordinates
     * for the bounding rectangle.
     */
    public java.util.Map<String, Integer> getJsonBounds() {
        Rectangle bbox = geom().getBoundingBox();
        java.util.Map<String, Integer> bounds = new java.util.LinkedHashMap<>();
        bounds.put("left", bbox.x);
        bounds.put("top", bbox.y);
        bounds.put("right", bbox.x + bbox.width);
        bounds.put("bottom", bbox.y + bbox.height);
        return bounds;
    }

    /**
     * Returns the flags for this element as the text dump writes them ({@link #getDumpFlags()}).
     * Used for JSON export to preserve element state, and as the flags of Agent API records and
     * TypeInfo.defaultFlags ([SP_AGA_01_04], [SP_AGA_01_05]): equal before and after a dump.
     */
    public int getJsonFlags() {
        return getDumpFlags();
    }

    /**
     * The flags as dump() writes them. An element whose text line carries format bits derived
     * from its state (a series-resistance token, an escaped text, a model name, a custom logic
     * voltage) overrides this and assigns the result to {@code flags} in dump(), so the stored
     * flags no longer depend on whether the element has been dumped yet.
     */
    protected int getDumpFlags() {
        return flags;
    }

    // ==================== JSON Import Methods ====================

    /**
     * Applies properties from JSON import to this element.
     * Base implementation does nothing - subclasses should override
     * to handle their specific properties.
     * 
     * This method is called after the element is created with basic
     * coordinates. The properties map contains values that may be:
     * - String with units: "10 kOhm", "100 nF"
     * - Numeric values: 10000, 1e-7
     * - Boolean values
     * - Other objects
     * 
     * Use UnitParser.parseValue() to handle values with units.
     * 
     * @param properties Map of property name to value
     */
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        // Base implementation - subclasses override
    }

    /**
     * Sets element position from JSON pin coordinates.
     * For simple 2-terminal elements, sets x, y, x2, y2 from pin positions.
     * Subclasses with more complex positioning should override.
     * 
     * @param pins Map of pin name to position {x, y}
     */
    public void applyJsonPinPositions(java.util.Map<String, java.util.Map<String, Integer>> pins) {
        if (pins == null || pins.isEmpty()) {
            return;
        }

        ElmGeometry geom = geom();

        // Check if _startpoint is present - if so, x/y are already set from it
        // and we should not overwrite them from the first pin
        boolean hasStartpoint = pins.containsKey("_startpoint");
        
        // Check if _endpoint is present - if so, x2/y2 are already set from it
        // and we should not overwrite them from the second pin
        boolean hasEndpoint = pins.containsKey("_endpoint");

        int x1 = geom.getX1();
        int y1 = geom.getY1();
        int x3 = geom.getX2();
        int y3 = geom.getY2();

        Pin[] pinArr = getPins();
        if (pinArr.length >= 2) {
            // Get first pin position - only if no _startpoint
            // _startpoint means point1 doesn't correspond to any pin (e.g., OpAmp)
            if (!hasStartpoint) {
                java.util.Map<String, Integer> pin1 = jsonPinEntry(pins, 0, pinArr[0].getName());
                if (pin1 != null) {
                    Integer px = pin1.get("x");
                    Integer py = pin1.get("y");
                    if (px != null && py != null) {
                        x1 = px;
                        y1 = py;
                    }
                }
            }

            // Get second pin position - only if no _endpoint
            // _endpoint means point2 doesn't correspond to any pin (e.g., Transistor, MOSFET)
            if (!hasEndpoint) {
                java.util.Map<String, Integer> pin2 = jsonPinEntry(pins, 1, jsonPinKeys(pinArr)[1]);
                if (pin2 != null) {
                    Integer px = pin2.get("x");
                    Integer py = pin2.get("y");
                    if (px != null && py != null) {
                        x3 = px;
                        y3 = py;
                    }
                }
            }

            setEndpoints(x1, y1, x3, y3);
        } else if (pinArr.length == 1) {
            // Single-terminal elements
            java.util.Map<String, Integer> pin1 = jsonPinEntry(pins, 0, pinArr[0].getName());
            if (pin1 != null) {
                Integer px = pin1.get("x");
                Integer py = pin1.get("y");
                if (px != null && py != null) {
                    setEndpoints(px, py, px, py);
                }
            }
        }
    }

    /**
     * For an element whose endpoint also places its third pin (potentiometer, SCR, triac): older
     * versions lost the endpoint and wrote no {@code _endpoint}, but the position of the third pin
     * is in the file.
     *
     * @return the position of the third pin in the file when the element, laid out with the end
     *         as given, has that pin elsewhere; null when there is nothing to restore
     */
    protected Point misplacedThirdPin(java.util.Map<String, java.util.Map<String, Integer>> pins) {
        if (pins == null || pins.containsKey("_endpoint") || (getX2() == getX()) == (getY2() == getY())) {
            return null;
        }
        java.util.Map<String, Integer> pin = jsonPinEntry(pins, 2, getJsonPinNames()[2]);
        if (pin == null || pin.get("x") == null || pin.get("y") == null) {
            return null;
        }
        Point given = new Point(pin.get("x"), pin.get("y"));
        setPoints();
        Point placed = getPost(2);
        return placed != null && placed.x == given.x && placed.y == given.y ? null : given;
    }

    /**
     * Takes the end when it leaves the second post at the present end or where that end had laid it
     * out; else keeps the present end.
     */
    protected boolean takeEndKeepingSecondPost(int ex, int ey) {
        Point post = new Point(getPost(1));
        int oldX = getX2();
        int oldY = getY2();
        setEndpoints(getX(), getY(), ex, ey);
        setPoints();
        Point now = getPost(1);
        if (now.x == post.x && now.y == post.y || now.x == oldX && now.y == oldY) {
            return true;
        }
        setEndpoints(getX(), getY(), oldX, oldY);
        return false;
    }

    /** Restores the side of the gate of an SCR or a triac (see {@link #misplacedThirdPin}). */
    protected void restoreGateSide(java.util.Map<String, java.util.Map<String, Integer>> pins) {
        Point gate = misplacedThirdPin(pins);
        if (gate == null) {
            return;
        }
        int step = circuitEditor().gridSize;
        if (getY2() == getY()) {
            takeEndKeepingSecondPost(getX2(), getY() + step * sign(gate.y - getY()));
        } else {
            takeEndKeepingSecondPost(getX() + step * sign(gate.x - getX()), getY2());
        }
    }

    /**
     * Sets element flags from JSON import.
     * 
     * @param jsonFlags The flags value from JSON
     */
    /**
     * Applies a bool JSON property that is stored as a flag bit: a present key sets or clears the
     * bit, an absent key keeps the bit given by {@code _flags} (RULE_ARCH_010). Clearing matters
     * for the agent {@code set}, which applies the merged property set: {@code false} must undo an
     * earlier {@code true}.
     */
    protected void applyJsonFlagProperty(java.util.Map<String, Object> properties, String key, int flag) {
        if (properties != null && properties.containsKey(key)) {
            flags = getJsonBoolean(properties, key, false) ? (flags | flag) : (flags & ~flag);
        }
    }

    public void applyJsonFlags(int jsonFlags) {
        this.flags = jsonFlags;
    }

    /**
     * Called after all JSON properties and positions are applied.
     * Allows element to perform any post-import initialization.
     * Default implementation calls setPoints().
     */
    public void finalizeJsonImport() {
        initBoundingBox();
        setPoints();
    }

    /**
     * [SP_AGA_02_04] {@code set} step 3: after {@link #applyJsonProperties} changed an existing
     * element, re-runs its geometry (the JSON import's finalisation) and its node allocation,
     * whose size may follow a property (a chip's bit count).
     */
    public void refreshAfterPropertyChange() {
        finalizeJsonImport();
        allocNodes();
    }

    /**
     * Helper method to get a double value from properties map.
     * Handles both numeric values and strings with units.
     * 
     * @param properties The properties map
     * @param key The property key
     * @param defaultValue Value to return if key not found
     * @return The parsed value
     */
    public static double getJsonDouble(java.util.Map<String, Object> properties, 
                                          String key, double defaultValue) {
        if (properties == null || !properties.containsKey(key)) {
            return defaultValue;
        }
        Object value = properties.get(key);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value instanceof String) {
            // parseValue keeps the default for an unparseable string (plain parse() returns 0)
            return com.lushprojects.circuitjs1.client.io.json.UnitParser.parseValue(value, defaultValue);
        }
        return defaultValue;
    }

    /**
     * Helper method to get an int value from properties map.
     */
    protected static int getJsonInt(java.util.Map<String, Object> properties,
                                    String key, int defaultValue) {
        return (int) getJsonDouble(properties, key, defaultValue);
    }

    /**
     * Helper method to get a boolean value from properties map.
     */
    protected static boolean getJsonBoolean(java.util.Map<String, Object> properties,
                                            String key, boolean defaultValue) {
        if (properties == null || !properties.containsKey(key)) {
            return defaultValue;
        }
        Object value = properties.get(key);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof String) {
            String str = ((String) value).toLowerCase();
            return "true".equals(str) || "yes".equals(str) || "1".equals(str);
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        return defaultValue;
    }

    /**
     * Helper method to get a String value from properties map.
     */
    protected static String getJsonString(java.util.Map<String, Object> properties,
                                          String key, String defaultValue) {
        if (properties == null || !properties.containsKey(key)) {
            return defaultValue;
        }
        Object value = properties.get(key);
        if (value == null) {
            return defaultValue;
        }
        return value.toString();
    }

}
