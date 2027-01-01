package com.lushprojects.circuitjs1.client;

import static com.lushprojects.circuitjs1.client.CirSim.console;

import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.element.BatteryElm;
import com.lushprojects.circuitjs1.client.element.ChipElm;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.CompositeLayout;
import com.lushprojects.circuitjs1.client.element.GraphicElm;
import com.lushprojects.circuitjs1.client.element.GroundElm;
import com.lushprojects.circuitjs1.client.element.LabeledNodeElm;
import com.lushprojects.circuitjs1.client.element.RailElm;
import com.lushprojects.circuitjs1.client.element.ScopeElm;
import com.lushprojects.circuitjs1.client.element.VoltageElm;
import com.lushprojects.circuitjs1.client.element.WireElm;
import com.lushprojects.circuitjs1.client.solver.LinearSystem;
import com.lushprojects.circuitjs1.client.solver.RowInfo;
import com.lushprojects.circuitjs1.client.solver.SingularityReport;
import com.lushprojects.circuitjs1.client.solver.SolverInfo;
import com.lushprojects.circuitjs1.client.util.BoxGrid;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Vector;

public class CircuitSimulator extends BaseCirSimDelegate {

    public double t; // TODO: tick ???

    // current timestep (time between iterations)
    public double timeStep;
    // maximum timestep (== timeStep unless we reduce it because of trouble
    // converging)
    public double maxTimeStep;
    public double minTimeStep;
    // accumulated time since we incremented timeStepCount
    public double timeStepAccum;
    // incremented each time we advance t by maxTimeStep
    public int timeStepCount;

    public double minFrameRate = 20;
    public boolean adjustTimeStep;
    /** [SP_SIM_02_07] An option of the circuit: a reset starts from its DC operating point. */
    public boolean operatingPointOnReset;

    public final ArrayList<CircuitElm> elmList = new ArrayList<>(256);

    boolean simRunning;
    private CircuitElm[] elmArr;
    ScopeElm[] scopeElmArr;

    public final ArrayList<CircuitNode> nodeList = new ArrayList<>(128);

    // map points to node numbers
    private final HashMap<Point, NodeMapEntry> nodeMap = new HashMap<>(128);

    // info about each wire and its neighbors, used to calculate wire currents
    private final ArrayList<WireInfo> wireInfoList = new ArrayList<>(256);

    final ArrayList<Point> postDrawList = new ArrayList<>(64);
    final HashMap<Point, Double> postVoltageMap = new HashMap<>(64);
    final ArrayList<Point> badConnectionList = new ArrayList<>(64);

    private CircuitElm[] voltageSources;

    /** [SP_SLV_02_10] the MNA system: store, reduction, solve paths (replaces the dense tables). */
    private final LinearSystem linearSystem = new LinearSystem();

    /**
     * [SP_SIM_02_05] The random numbers of the solution itself: gates and op-amps draw them to leave
     * an oscillation. One generator per circuit with a fixed start, so that a run from a reset or a
     * load repeats exactly. Noise sources draw from {@link RandomUtils} and do not repeat.
     */
    private static final long SOLVER_SEED = 1;
    private final Random solverRandom = new Random(SOLVER_SEED);

    /** A random number of the solution, 0 to {@code bound - 1}. */
    public int solverRandom(int bound) {
        return solverRandom.nextInt(bound);
    }
    private double[] lastNodeVoltages;
    private double[] nodeVoltages;
    private boolean circuitNonLinear;
    private int voltageSourceCount;

    public CircuitSimulator(BaseCirSim cirSim, CircuitDocument circuitDocument) {
        super(cirSim, circuitDocument);
        adjustTimeStep = true;
    }

    /**
     * Sets the maximum time step on the user's word outside the time step bar ([SP_WFM_03_04])
     * and shows it on the bar. The caller requests the analysis, which starts a step of this size.
     */
    public void setMaxTimeStep(double step) {
        maxTimeStep = step;
        minTimeStep = Math.min(minTimeStep, step);
        CirSim sim = (CirSim) cirSim;
        if (circuitDocument == sim.getActiveDocument() && sim.controlsDialog != null && sim.timeStepBar != null) {
            sim.controlsDialog.syncTimeStepBar();
        }
    }

    /**
     * Non-fatal warning message for recoverable structural/numeric issues.
     * Unlike stopMessage, this does not stop the simulation loop.
     */
    String warningMessage;
    CircuitElm warningElm;
    /** Untranslated message key of {@link #warningMessage} ([SP_AGA_03_06]). */
    String warningKey;
    /** Untranslated message key of {@link #stopMessage} ([SP_AGA_03_06]). */
    String stopKey;

    /**
     * [SP_AGA_03_06] One solver warning or stop: the untranslated message key (codes are matched
     * by its prefix), the translated text, and the culprit element when the simulator names one.
     */
    public static final class SolverEvent {
        public final String key;
        public final String text;
        public final boolean stop;
        public final CircuitElm culprit;

        SolverEvent(String key, String text, boolean stop, CircuitElm culprit) {
            this.key = key;
            this.text = text;
            this.stop = stop;
            this.culprit = culprit;
        }
    }

    /** Maximum number of distinct events kept per analysis (repeats are folded). */
    static final int MAX_SOLVER_EVENTS = 64;

    /**
     * [SP_AGA_03_06] Every warning and stop since the last analysis of this document, in order;
     * a repeat of the same key, kind and culprit is kept once. Cleared when analysis starts.
     */
    private final ArrayList<SolverEvent> solverEvents = new ArrayList<>();
    /** The most recent warning event (also when the list is full). */
    private SolverEvent lastWarningEvent;

    private static final String CONVERGENCE_KEY = "Convergence failed!";

    /** Keys that differ only by their culprit belong to one family (one event per family). */
    private static String eventFamily(String key) {
        return key.startsWith(CONVERGENCE_KEY) ? CONVERGENCE_KEY : key;
    }

    /**
     * Records an event. A repeat is folded: the same kind and key with the same culprit, and
     * every further {@code Convergence failed!} event of the same kind (the first culprit is
     * kept, [SP_AGA_03_06] "each code once"). The cap only drops warnings of a family already
     * listed: stops and the first event of every family are always kept.
     */
    private void recordEvent(String key, String text, boolean stop, CircuitElm ce) {
        SolverEvent e = new SolverEvent(key, text, stop, ce);
        if (!stop) {
            lastWarningEvent = e;
        }
        String family = eventFamily(key);
        boolean familyListed = false;
        for (SolverEvent old : solverEvents) {
            if (old.stop != stop || !eventFamily(old.key).equals(family)) {
                continue;
            }
            if (CONVERGENCE_KEY.equals(family) || (old.culprit == ce && old.key.equals(key))) {
                return;
            }
            familyListed = true;
        }
        if (solverEvents.size() < MAX_SOLVER_EVENTS || stop || !familyListed) {
            solverEvents.add(e);
        }
    }

    /** @return the solver events since the last analysis, oldest first (read-only view) */
    public java.util.List<SolverEvent> getSolverEvents() {
        return java.util.Collections.unmodifiableList(solverEvents);
    }

    /** @return the most recent warning event since the last analysis, or null */
    public SolverEvent getLastWarningEvent() {
        return lastWarningEvent;
    }

    /** @return the translated stop message, or null when the solver is not in a stop state */
    public String getStopMessage() {
        return stopMessage;
    }

    /** @return the untranslated key of the stop message, or null */
    public String getStopKey() {
        return stopKey;
    }

    /** @return the element named by the stop, or null */
    public CircuitElm getStopElm() {
        return stopElm;
    }

    /** @return the element to point at: the one that stopped the simulation, or that a wiring warning names; null for none */
    CircuitElm getFaultElm() {
        if (stopMessage != null) {
            return stopElm;
        }
        return FindPathInfo.isWiringFault(warningKey) ? warningElm : null;
    }

    /**
     * @return true while the non-convergence recovery is engaged for this document: a panic level
     *         above 0 (convergence stabilisers) or the singular-matrix stabilisers active
     */
    public boolean isRecoveryEngaged() {
        return nonConvergenceRecoveryEnabled && (nonConvergencePanicLevel > 0 || singularStabilizersActive);
    }

    /** Analyses started so far ({@link #analyzeCircuit()} calls); identifies one analysis. */
    private int analysisCount;

    public int getAnalysisCount() {
        return analysisCount;
    }

    /** {@link #analysisCount} of the analysis whose circuit last completed a timestep; -1: none. */
    private int solvedAnalysis = -1;

    /**
     * [SP_AGA_02_10] First sample: whether the node voltages are a solution of the present circuit,
     * i.e. a timestep has completed since the last analysis and the last solver reset. False after
     * an import, an edit or a reset until the first timestep completes.
     */
    public boolean isSolved() {
        return solvedAnalysis == analysisCount && nodeVoltages != null;
    }

    public void warn(String message, CircuitElm ce) {
        warn(message, "", ce);
    }

    /** @param detail what the message is about, shown after it and not translated */
    private void warn(String message, String detail, CircuitElm ce) {
        String ls = Locale.LS(message) + detail;
        recordEvent(message + detail, ls, false, ce);
        if (FindPathInfo.isWiringFault(warningKey) && !FindPathInfo.isWiringFault(message)) {
            return; // what follows from the wiring fault must not hide the message that names its cause
        }
        if (warningMessage == null || !warningMessage.equals(ls) || warningElm != ce) {
            warningMessage = ls;
            warningKey = message + detail;
            warningElm = ce;
            console(ls);
        }
    }

    public void stop(String message, CircuitElm ce) {
        stopMessage = Locale.LS(message);
        stopKey = message;
        stopElm = ce;
        recordEvent(message, stopMessage, true, ce);

        linearSystem.drop();

        // the simulation itself goes on without the operating point
        if (!circuitInfo().dcAnalysisFlag)
            getActiveDocument().stop(message, ce);
    }

    /**
     * Clears any active stop/error state (message + element) without changing circuit contents.
     * Useful when loading a new circuit so a previous stop does not block starting.
     */
    public void clearStopState() {
        stopMessage = null;
        stopKey = null;
        stopElm = null;
        warningMessage = null;
        warningKey = null;
        warningElm = null;
    }

    /**
     * Clears solver/analysis transient state so the next start performs a clean analyze+stamp.
     * Intended for use by resetSimulation().
     */
    public void resetSolverState() {
        clearStopState();
        solverRandom.setSeed(SOLVER_SEED);
        singularStabilizersActive = false;

        // Force full re-stamp on next run.
        needsStamp = true;
        nodesAnalysedFor = -1;

        // Drop any existing matrix/voltage state so nothing "leaks" across resets.
        linearSystem.drop();
        nodeVoltages = null;
        lastNodeVoltages = null;
        solvedAnalysis = -1;

        circuitNonLinear = false;
        voltageSourceCount = 0;
    }

    int locateElm(CircuitElm elm) {
        return elmList.indexOf(elm);
    }

    /**
     * Index of {@code elm} among the element lines of a text dump, i.e. the index it gets back on
     * reload. Elements without a dump line (standalone CustomCompositeChip, unassigned scope) are
     * skipped by the exporter, so they must not be counted. -1 if the element is not in the circuit
     * or has no dump line itself (a reference to it cannot survive a reload).
     */
    public int locateElmForDump(CircuitElm elm) {
        int n = 0;
        for (int i = 0; i < elmList.size(); i++) {
            CircuitElm ce = elmList.get(i);
            if (ce == elm) {
                return ce.hasDumpLine() ? n : -1;
            }
            if (ce.hasDumpLine()) {
                n++;
            }
        }
        return -1;
    }

    public CircuitElm getElm(int n) {
        if (n < 0 || n >= elmList.size()) {
            CirSim.console("getElm: invalid index " + n + ", size=" + elmList.size());
            return null;
        }
        return elmList.get(n);
    }

    public double getNodeVoltages(int node) {
        return nodeVoltages[node];
    }

    int countSelected() {
        int count = 0;
        for (CircuitElm ce : elmList) {
            if (ce.isSelected()) {
                count++;
            }
        }
        return count;
    }

    public void deleteUnusedScopeElms() {
        // Remove any scopeElms for elements that no longer exist
        for (int i = elmList.size() - 1; i >= 0; i--) {
            CircuitElm ce = elmList.get(i);
            if (ce instanceof ScopeElm && (((ScopeElm) ce).elmScope.needToRemove())) {
                ce.delete();
                elmList.remove(i);

                // need to rebuild scopeElmArr
                cirSim.needAnalyze();
            }
        }

    }

    // find groups of nodes connected by wire equivalents and map them to the same
    // node. this speeds things
    // up considerably by reducing the size of the matrix. We do this for wires,
    // labeled nodes, and ground.
    // The actual node we map to is not assigned yet. Instead we map to the same
    // NodeMapEntry.
    void calculateWireClosure() {
        LabeledNodeElm.resetNodeList();
        GroundElm.resetNodeList();

        nodeMap.clear();
        wireInfoList.clear();
        // every entry created here lists its keys (closureKeys) until the closure is done
        ArrayList<NodeMapEntry> entries = new ArrayList<>();

        for (int i = 0; i < elmList.size(); i++) {
            CircuitElm ce = elmList.get(i);
            if (!ce.isRemovableWire()) {
                continue;
            }
            ce.hasWireInfo = false;
            wireInfoList.add(new WireInfo(ce));
            Point p0 = ce.getPost(0);
            NodeMapEntry cn = nodeMap.get(p0);

            // what post are we connected to
            Point p1 = ce.getConnectedPost();
            if (p1 == null) {
                // no connected post (true for labeled node the first time it's encountered, or
                // ground)
                if (cn == null) {
                    cn = newClosureEntry(entries);
                    putClosureKey(p0, cn);
                }
                continue;
            }
            NodeMapEntry cn2 = nodeMap.get(p1);
            if (cn != null && cn2 != null) {
                // merge nodes: every key pointing to one entry now points to the other. Which
                // entry survives does not matter (all closure entries are unallocated, node -1),
                // so the smaller group is re-pointed instead of scanning the whole map.
                if (cn != cn2) {
                    NodeMapEntry keep = cn.closureKeys.size() >= cn2.closureKeys.size() ? cn : cn2;
                    NodeMapEntry gone = keep == cn ? cn2 : cn;
                    for (Point key : gone.closureKeys) {
                        nodeMap.put(key, keep);
                        keep.closureKeys.add(key);
                    }
                    gone.closureKeys.clear();
                }
                continue;
            }
            if (cn != null) {
                putClosureKey(p1, cn);
                continue;
            }
            if (cn2 != null) {
                putClosureKey(p0, cn2);
                continue;
            }
            // new entry
            cn = newClosureEntry(entries);
            putClosureKey(p0, cn);
            putClosureKey(p1, cn);
        }
        for (NodeMapEntry e : entries) {
            e.closureKeys = null;
        }

        // console("got " + (groupCount-mergeCount) + " groups with " + nodeMap.size() +
        // " nodes " + mergeCount);
    }

    private static NodeMapEntry newClosureEntry(ArrayList<NodeMapEntry> entries) {
        NodeMapEntry e = new NodeMapEntry();
        e.closureKeys = new ArrayList<>();
        entries.add(e);
        return e;
    }

    /** Maps {@code key} (not yet in the map) to the closure entry {@code e}. */
    private void putClosureKey(Point key, NodeMapEntry e) {
        nodeMap.put(key, e);
        e.closureKeys.add(key);
    }

    // generate info we need to calculate wire currents. Most other elements
    // calculate currents using
    // the voltage on their terminal nodes. But wires have the same voltage at both
    // ends, so we need
    // to use the neighbors' currents instead. We used to treat wires as zero
    // voltage sources to make
    // this easier, but this is very inefficient, since it makes the matrix 2 rows
    // bigger for each wire.
    // We create a list of WireInfo objects instead to help us calculate the wire
    // currents instead,
    // so we make the matrix less complex, and we only calculate the wire currents
    // when we need them
    // (once per frame, not once per subiteration). We need the WireInfos arranged
    // in the correct order,
    // each one containing a list of neighbors and which end to use (since one end
    // may be ready before
    // the other)
    /**
     * The links of one node grouped by the point of their post, each group in link order, and
     * its labeled-node links in link order: {@link #calcWireInfo} looks a wire's neighbours up
     * here instead of scanning every link of the node per wire (a node with thousands of Ground
     * elements made that quadratic, PL_SLV P6).
     */
    private static final class NodeLinks {
        final HashMap<Point, ArrayList<CircuitNodeLink>> byPoint = new HashMap<>();
        final ArrayList<CircuitNodeLink> labeled = new ArrayList<>();

        NodeLinks(CircuitNode cn) {
            for (CircuitNodeLink cnl : cn.links) {
                Point pt = cnl.elm.getPost(cnl.num);
                Point key = new Point(pt.x, pt.y);
                ArrayList<CircuitNodeLink> l = byPoint.get(key);
                if (l == null) {
                    l = new ArrayList<>();
                    byPoint.put(key, l);
                }
                l.add(cnl);
                if (cnl.elm instanceof LabeledNodeElm) {
                    labeled.add(cnl);
                }
            }
        }

        ArrayList<CircuitNodeLink> at(int x, int y) {
            ArrayList<CircuitNodeLink> l = byPoint.get(new Point(x, y));
            return l != null ? l : EMPTY_LINKS;
        }
    }

    private static final ArrayList<CircuitNodeLink> EMPTY_LINKS = new ArrayList<>();

    void calcWireInfo() {
        int moved = 0;
        // the neighbour lookups of each node, built on first use (same neighbours, same order)
        HashMap<CircuitNode, NodeLinks> linkIndex = new HashMap<>();

        for (int i = 0; i != wireInfoList.size(); i++) {
            WireInfo wi = wireInfoList.get(i);
            CircuitElm wire = wi.wire;
            CircuitNode cn1 = nodeList.get(wire.getNode(0)); // both ends of wire have same node #
            NodeLinks index = linkIndex.get(cn1);
            if (index == null) {
                index = new NodeLinks(cn1);
                linkIndex.put(cn1, index);
            }

            Vector<CircuitElm> neighbors0 = new Vector<>();
            Vector<CircuitElm> neighbors1 = new Vector<>();

            // assume each end is ready (except ground nodes which have one end)
            // labeled nodes are treated as having 2 terminals, see below
            boolean isReady0 = true, isReady1 = !(wire instanceof GroundElm);

            // go through elements sharing a post point with this wire (they share its node,
            // possibly through other wires); a wire that has no wire info yet can't be used:
            // that side isn't ready (a circular dependency otherwise)
            int wx = wire.getX();
            int wy = wire.getY();
            for (CircuitNodeLink cnl : index.at(wx, wy)) {
                CircuitElm ce = cnl.elm;
                if (ce == wire) {
                    continue;
                }
                neighbors0.add(ce);
                if (ce.isRemovableWire() && !ce.hasWireInfo) {
                    isReady0 = false;
                }
            }
            if (wire.getPostCount() > 1) {
                Point p2 = wire.getConnectedPost();
                // a link at the first post's point belongs to that side only
                if (p2.x != wx || p2.y != wy) {
                    for (CircuitNodeLink cnl : index.at(p2.x, p2.y)) {
                        CircuitElm ce = cnl.elm;
                        if (ce == wire) {
                            continue;
                        }
                        neighbors1.add(ce);
                        if (ce.isRemovableWire() && !ce.hasWireInfo) {
                            isReady1 = false;
                        }
                    }
                }
            } else if (wire instanceof LabeledNodeElm) {
                // labeled nodes with matching labels elsewhere on the node: treat them as neighbors
                String text = ((LabeledNodeElm) wire).text;
                for (CircuitNodeLink cnl : index.labeled) {
                    CircuitElm ce = cnl.elm;
                    if (ce == wire) {
                        continue;
                    }
                    Point pt = ce.getPost(cnl.num);
                    if ((pt.x != wx || pt.y != wy) && ((LabeledNodeElm) ce).text.equals(text)) {
                        neighbors1.add(ce);
                        if (ce.isRemovableWire() && !ce.hasWireInfo) {
                            isReady1 = false;
                        }
                    }
                }
            }

            // does one of the posts have all information necessary to calculate current?
            if (isReady0) {
                wi.neighbors = neighbors0;
                wi.post = 0;
                wire.hasWireInfo = true;
                moved = 0;
            } else if (isReady1) {
                wi.neighbors = neighbors1;
                wi.post = 1;
                wire.hasWireInfo = true;
                moved = 0;
            } else {
                // no, so move to the end of the list and try again later
                wireInfoList.add(wireInfoList.remove(i--));
                moved++;
                if (moved >= wireInfoList.size() - (i + 1)) {
                    // every wire left waits for another one: some of them form rings
                    i += cutWireRings(i + 1);
                    moved = 0;
                }
            }
        }
    }

    /**
     * [SP_NET_02_03] Cuts the rings among the wires without current info (from index
     * {@code start} on). The current around a ring of ideal wires is arbitrary, and the ring is
     * one node for the solver, so one wire of each ring gets no current. Only a wire that closes
     * a ring may be cut: the wire between two rings carries a real current. The cut wires are
     * moved to {@code start}; the ones left form no ring.
     *
     * @return the number of wires cut, at least 1
     */
    private int cutWireRings(int start) {
        List<WireInfo> waiting = new ArrayList<>(wireInfoList.subList(start, wireInfoList.size()));
        List<WireInfo> cut = new ArrayList<>();
        HashMap<Object, Object> parents = new HashMap<>();
        // grounds and labels first, so that the one that closes a ring is a wire if possible
        for (int pass = 0; pass < 2; pass++) {
            for (WireInfo wi : waiting) {
                Object far = getSharedWireEnd(wi.wire);
                if ((far != null) != (pass == 0)) {
                    continue;
                }
                Object root1 = findRoot(parents, wi.wire.getPost(0));
                Object root2 = findRoot(parents, far != null ? far : wi.wire.getConnectedPost());
                if (root1.equals(root2)) {
                    cut.add(wi);
                } else {
                    parents.put(root1, root2);
                }
            }
        }
        if (cut.isEmpty()) {
            cut.add(waiting.get(0)); // cannot happen: wires without a ring do not wait for each other
        }
        for (WireInfo wi : cut) {
            wi.neighbors = new Vector<>();
            wi.post = 0;
            wi.wire.hasWireInfo = true;
            // no message to the user: voltages and all other currents are right
            String key = "wire loop detected";
            recordEvent(key, Locale.LS(key), false, wi.wire);
        }
        waiting.removeAll(cut);
        for (int i = 0; i < cut.size(); i++) {
            wireInfoList.set(start + i, cut.get(i));
        }
        for (int i = 0; i < waiting.size(); i++) {
            wireInfoList.set(start + cut.size() + i, waiting.get(i));
        }
        return cut.size();
    }

    /** @return the end that all grounds, or all labeled nodes with one text, have in common; null for a wire */
    private static Object getSharedWireEnd(CircuitElm wire) {
        if (wire instanceof GroundElm) {
            return "ground";
        }
        return wire instanceof LabeledNodeElm ? "label " + ((LabeledNodeElm) wire).text : null;
    }

    private static Object findRoot(HashMap<Object, Object> parents, Object end) {
        Object root = end;
        for (Object p = parents.get(root); p != null; p = parents.get(root)) {
            root = p;
        }
        while (!end.equals(root)) { // shorten the way for the next search
            Object next = parents.put(end, root);
            end = next;
        }
        return root;
    }

    // find or allocate ground node
    void setGroundNode(boolean subcircuit) {
        boolean gotGround = false;
        boolean gotRail = false;
        CircuitElm volt = null;
        CircuitElm battery = null;

        // System.out.println("ac1");
        // look for voltage or ground element
        for (CircuitElm ce : elmList) {
            if (ce instanceof GroundElm) {
                gotGround = true;

                // Set ALL ground symbols to node 0.
                // Normally GroundElm instances are merged via wire-closure, but mapping all
                // grounds here makes the solver robust for circuits that contain multiple
                // disconnected subcircuits, each with its own ground symbol.
                Point pt = ce.getPost(0);
                NodeMapEntry nme = nodeMap.get(pt);
                if (nme != null) {
                    nme.node = 0;
                } else {
                    nodeMap.put(pt, new NodeMapEntry(0));
                }
                continue;
            }
            if (ce instanceof RailElm) {
                gotRail = true;
            }
            if (volt == null && ce instanceof VoltageElm) {
                volt = ce;
            }
            if (battery == null && ce instanceof BatteryElm) {
                battery = ce;
            }
        }
        if (volt == null) {
            volt = battery;
        }

        // if no ground, and no rails, then the voltage elm's first terminal
        // (without one, the battery's) is ground (but not for subcircuits)
        if (!subcircuit && !gotGround && volt != null && !gotRail) {
            CircuitNode cn = new CircuitNode();
            Point pt = volt.getPost(0);
            nodeList.add(cn);

            // update node map
            NodeMapEntry cln = nodeMap.get(pt);
            if (cln != null) {
                cln.node = 0;
            } else {
                nodeMap.put(pt, new NodeMapEntry(0));
            }
        } else {
            // otherwise allocate extra node for ground
            CircuitNode cn = new CircuitNode();
            nodeList.add(cn);
        }
    }

    public CircuitNode getCircuitNode(int n) {
        if (n >= nodeList.size()) {
            return null;
        }
        return nodeList.get(n);
    }

    // make list of nodes
    void makeNodeList() {
        int j;
        int vscount = 0;
        for (CircuitElm ce : elmList) {
            int inodes = ce.getInternalNodeCount();
            int ivs = ce.getVoltageSourceCount();
            int posts = ce.getPostCount();

            // allocate a node for each post and match posts to nodes
            for (j = 0; j != posts; j++) {
                Point pt = ce.getPost(j);
                NodeMapEntry cln = nodeMap.get(pt);

                // is this node not in map yet? or is the node number unallocated?
                // (we don't allocate nodes before this because changing the allocation order
                // of nodes changes circuit behavior and breaks backward compatibility;
                // the code below to connect unconnected nodes may connect a different node to
                // ground)
                if (cln == null || cln.node == -1) {
                    CircuitNode cn = new CircuitNode();
                    CircuitNodeLink cnl = new CircuitNodeLink();
                    cnl.num = j;
                    cnl.elm = ce;
                    cn.links.add(cnl);
                    ce.setNode(j, nodeList.size());
                    if (cln != null) {
                        cln.node = nodeList.size();
                    } else {
                        nodeMap.put(pt, new NodeMapEntry(nodeList.size()));
                    }
                    nodeList.add(cn);
                } else {
                    int n = cln.node;
                    CircuitNodeLink cnl = new CircuitNodeLink();
                    cnl.num = j;
                    cnl.elm = ce;
                    getCircuitNode(n).links.add(cnl);
                    ce.setNode(j, n);
                    // if it's the ground node, make sure the node voltage is 0,
                    // cause it may not get set later
                    if (n == 0) {
                        ce.setNodeVoltage(j, 0);
                    }
                }
            }
            for (j = 0; j != inodes; j++) {
                CircuitNode cn = new CircuitNode();
                cn.internal = true;
                CircuitNodeLink cnl = new CircuitNodeLink();
                cnl.num = j + posts;
                cnl.elm = ce;
                cn.links.add(cnl);
                ce.setNode(cnl.num, nodeList.size());
                nodeList.add(cn);
            }

            // also count voltage sources so we can allocate array
            vscount += ivs;
        }

        voltageSources = new CircuitElm[vscount];
    }

    final ArrayList<Integer> unconnectedNodes = new ArrayList<>();
    final ArrayList<CircuitElm> nodesWithGroundConnection = new ArrayList<>();
    int nodesWithGroundConnectionCount;

    /**
     * [SP_AGA_03_05] isolated_group: for every node, the index into {@link #unconnectedNodes} of
     * the group that was tied to ground through that seed, or -1 when the node reaches ground.
     */
    private int[] unconnectedGroupOf = new int[0];

    /**
     * @return the isolated group of {@code node} found by the last analysis (the index of the
     *         seed node tied to ground through 100 MOhm), or -1 when the node reaches ground
     */
    public int getUnconnectedGroup(int node) {
        return node >= 0 && node < unconnectedGroupOf.length ? unconnectedGroupOf[node] : -1;
    }

    /** @return the posts the last analysis found touching another element's body (read-only) */
    public java.util.List<Point> getBadConnections() {
        return java.util.Collections.unmodifiableList(badConnectionList);
    }

    /**
     * Determines the nodes that are not connected indirectly to ground (all nodes must be, or
     * the matrix is singular): the closure from node 0 and every post with a ground connection
     * over the element connections ({@code getConnection(j, k)}: node j reaches node k; wires
     * are skipped, their posts share one node). Every node outside the closure that is not
     * internal becomes, in ascending order, the seed of an unconnected group
     * ({@link #unconnectedNodes}, tied to ground through 100 MOhm later), and the nodes it
     * reaches join that group ({@link #getUnconnectedGroup}).
     * <p>
     * One breadth-first pass over the connection graph: the result equals the original
     * fixpoint iteration (a full pass over every element until nothing changes, then one seed
     * and the passes again), which was quadratic in the number of unconnected groups.
     * {@link #nodesWithGroundConnection} lists every element with a ground connection once,
     * in element order (the passes appended it once per pass; its users only test membership
     * and emptiness).
     */
    void findUnconnectedNodes() {
        int nodeCount = nodeList.size();
        boolean[] closure = new boolean[nodeCount];
        unconnectedNodes.clear();
        nodesWithGroundConnection.clear();
        unconnectedGroupOf = new int[nodeCount];
        java.util.Arrays.fill(unconnectedGroupOf, -1);

        // the connection graph as adjacency lists (CSR): edge j -> k of every element
        int[] degree = new int[nodeCount + 1];
        int edgeCount = 0;
        for (CircuitElm ce : elmList) {
            if (ce instanceof WireElm) {
                continue;
            }
            int cnc = ce.getConnectionNodeCount();
            for (int j = 0; j < cnc; j++) {
                for (int k = 0; k != cnc; k++) {
                    if (j != k && ce.getConnection(j, k)) {
                        degree[ce.getConnectionNode(j)]++;
                        edgeCount++;
                    }
                }
            }
        }
        int[] start = new int[nodeCount + 1];
        for (int n = 0; n < nodeCount; n++) {
            start[n + 1] = start[n] + degree[n];
        }
        int[] fill = new int[nodeCount];
        int[] target = new int[edgeCount];
        int[] queue = new int[nodeCount];
        int head = 0, tail = 0;
        closure[0] = true;
        queue[tail++] = 0;
        for (CircuitElm ce : elmList) {
            if (ce instanceof WireElm) {
                continue;
            }
            int cnc = ce.getConnectionNodeCount();
            boolean hasGround = false;
            for (int j = 0; j < cnc; j++) {
                int nj = ce.getConnectionNode(j);
                if (ce.hasGroundConnection(j)) {
                    hasGround = true;
                    if (!closure[nj]) {
                        closure[nj] = true;
                        queue[tail++] = nj;
                    }
                }
                for (int k = 0; k != cnc; k++) {
                    if (j != k && ce.getConnection(j, k)) {
                        target[start[nj] + fill[nj]++] = ce.getConnectionNode(k);
                    }
                }
            }
            if (hasGround) {
                nodesWithGroundConnection.add(ce);
            }
        }
        // the ground closure (no group), then one group per seed in ascending node order
        int group = -1;
        for (int seed = 0; ; ) {
            while (head < tail) {
                int n = queue[head++];
                for (int e = start[n]; e < start[n + 1]; e++) {
                    int kn = target[e];
                    if (!closure[kn]) {
                        closure[kn] = true;
                        if (group >= 0) {
                            unconnectedGroupOf[kn] = group;
                        }
                        queue[tail++] = kn;
                    }
                }
            }
            while (seed < nodeCount && (closure[seed] || getCircuitNode(seed).internal)) {
                seed++;
            }
            if (seed == nodeCount) {
                break;
            }
            unconnectedNodes.add(seed);
            group = unconnectedNodes.size() - 1;
            unconnectedGroupOf[seed] = group;
            console("node " + seed + " unconnected");
            // stampResistor(0, i, 1e8); // do this later in connectUnconnectedNodes()
            closure[seed] = true;
            queue[tail++] = seed;
        }
    }

    // take list of unconnected nodes, which we identified earlier, and connect them
    // to ground
    // with a big resistor. otherwise we will get matrix errors. The resistor has to
    // be big,
    // otherwise circuits like 555 Square Wave will break
    void connectUnconnectedNodes() {
        for (int n : unconnectedNodes) {
            stampResistor(0, n, 1e8);
        }
    }

    // do the rest of the pre-stamp circuit analysis
    boolean preStampCircuit(boolean subcircuit) {
        return preStampCircuit(subcircuit, true);
    }

    /**
     * @param full false: the node allocation only ([SP_AGA_01_13] read-only subcircuit build) —
     *             no element validation (which resets inductors without a current path, marks
     *             current sources broken and records solver events), no time-step reset and no
     *             analysis hook
     */
    boolean preStampCircuit(boolean subcircuit, boolean full) {
        nodesAnalysedFor = -1;
        nodeList.clear();

        calculateWireClosure();
        setGroundNode(subcircuit);

        // allocate nodes and voltage sources
        makeNodeList();

        calcWireInfo();
        nodeMap.clear(); // done with this

        int vscount = 0;
        circuitNonLinear = false;

        // determine if circuit is nonlinear. also set voltage sources
        for (CircuitElm ce : elmList) {
            if (ce.nonLinear()) {
                circuitNonLinear = true;
            }
            int ivs = ce.getVoltageSourceCount();
            for (int j = 0; j != ivs; j++) {
                voltageSources[vscount] = ce;
                ce.setVoltageSource(j, vscount++);
            }
        }
        voltageSourceCount = vscount;

        // show resistance in voltage sources if there's only one.
        // can't use voltageSourceCount here since that counts internal voltage sources,
        // like the one in GroundElm
        boolean gotVoltageSource = false;
        circuitInfo().showResistanceInVoltageSources = true;
        for (CircuitElm ce : elmList) {
            if (ce instanceof VoltageElm) {
                if (gotVoltageSource) {
                    circuitInfo().showResistanceInVoltageSources = false;
                } else {
                    gotVoltageSource = true;
                }
            }
        }

        findUnconnectedNodes();
        if (full && !validateCircuit()) {
            return false;
        }

        nodesWithGroundConnectionCount = nodesWithGroundConnection.size();
        // only need this for validation
        nodesWithGroundConnection.clear();

        needsStamp = true;
        if (!full) {
            return true;
        }
        timeStep = maxTimeStep;
        goodIterations = 0;

        if (!circuitInfo().dcAnalysisFlag) {
            CirSim cirSim = (CirSim) this.cirSim;
            cirSim.callAnalyzeHook();
        }
        return true;
    }

    /**
     * The analysis count whose node allocation {@link #analyseNodes()} made current and that no
     * stamp has used yet, or -1. Cleared by every {@link #preStampCircuit(boolean, boolean)}
     * call (a subcircuit build reallocates), by {@link #preStampAndStampCircuit()} (which
     * consumes it) and by {@link #resetSolverState()}; a new analysis changes the count.
     */
    private int nodesAnalysedFor = -1;

    /**
     * The node allocation and element validation of the current analysis without the stamp
     * ([SP_AGA_02_06]): what the connectivity, the element records and an agent mutation need.
     * The stamp (dense matrix, simplification and, for a linear circuit, the LU factorization,
     * which grows with the cube of the node count) is left to the next
     * {@link #preStampAndStampCircuit()}, which then stamps without allocating the nodes again,
     * so the order of effects (validation, time step, analysis hook, stamp) is the one of a
     * single {@link #preStampAndStampCircuit()} call.
     *
     * @return false when the allocation stopped or hit the retry limit (as
     *         {@link #preStampAndStampCircuit()})
     */
    boolean analyseNodes() {
        if (nodesAnalysedFor == analysisCount) {
            return true;
        }
        if (!preStampWithRetries()) {
            return false;
        }
        nodesAnalysedFor = analysisCount;
        // the drawn results of the stamp (current source, potentiometer), as the stamp sets them
        for (CircuitElm ce : elmList) {
            ce.applyStampedValues();
        }
        return true;
    }

    /**
     * @return true when {@link #analyseNodes()} allocated the nodes of the current analysis and
     *         the stamp it left for later has not run yet (before PL_AGA backlog "importCircuit
     *         scales" that stamp ran right away)
     */
    boolean isStampDeferred() {
        return nodesAnalysedFor == analysisCount && needsStamp;
    }

    // do pre-stamping and then stamp circuit
    boolean preStampAndStampCircuit() {
        // the allocation analyseNodes() did for this analysis is used once, as if done here
        boolean allocated = nodesAnalysedFor == analysisCount && stopMessage == null;
        nodesAnalysedFor = -1;
        if (!allocated && !preStampWithRetries()) {
            return false;
        }

        stampCircuit();
        return stopMessage == null && !needsStamp;
    }

    private boolean preStampWithRetries() {
        int i;

        // preStampCircuit returns false if there's an error. It can return false if we
        // have capacitor loops
        // but we just need to try again in that case. Try again 10 times to avoid
        // infinite loop.
        for (i = 0; i != 10; i++) {
            if (preStampCircuit(false) || stopMessage != null) {
                break;
            }
        }
        if (stopMessage != null) {
            return false;
        }
        if (i == 10) {
            if (nonConvergenceRecoveryEnabled) {
                warn("Failed to analyze circuit (retry limit)", null);
                singularStabilizersActive = true;
            } else {
                stop("Failed to analyze circuit", null);
            }
            return false;
        }
        return true;
    }

    // stamp the matrix, meaning populate the matrix as required to simulate the
    // circuit (for all linear elements, at least).
    // this gets called after something changes in the circuit, and also when
    // auto-adjusting timestep
    /** Armed by the harness diagnostic {@code CircuitJS1Agent.debugFailNextStamp()}; consumed once. */
    private static boolean failNextStamp;

    /**
     * Harness diagnostic: the next {@link #stampCircuit()} throws before stamping (outside the
     * per-element guard), as a matrix-level failure would.
     */
    public static void armFailNextStamp() {
        failNextStamp = true;
    }

    void stampCircuit() {
        if (failNextStamp) {
            failNextStamp = false;
            throw new IllegalStateException("debugFailNextStamp: forced failure of the matrix stamp");
        }
        int matrixSize = nodeList.size() - 1 + voltageSourceCount;
        // [SP_SLV_02_01] a new system for this stamp
        linearSystem.beginStamp(matrixSize, analysisCount);
        nodeVoltages = new double[nodeList.size() - 1];
        if (lastNodeVoltages == null || lastNodeVoltages.length != nodeVoltages.length) {
            lastNodeVoltages = new double[nodeList.size() - 1];
        }

        connectUnconnectedNodes();

        if (singularStabilizersActive) {
            stampSingularMatrixStabilizers();
        }

        if (nonConvergenceRecoveryEnabled && nonConvergencePanicLevel > 0) {
            stampNonConvergenceStabilizers();
        }

        // stamp linear circuit elements
        for (CircuitElm ce : elmList) {
            ce.setParentList(elmList);
            try {
                ce.stamp();
            } catch (Exception e) {
                String id = ce.getElementId();
                String label = (id != null && !id.isEmpty()) ? id : ce.getClass().getSimpleName();
                stop("Exception in " + label + ".stamp(): " + e.getMessage(), ce);
                return;
            }
        }

        if (!reduceSystem()) {
            return;
        }

        // check if we called stop()
        if (!linearSystem.hasSystem()) {
            return;
        }

        // if a matrix is linear, we can do the lu_factor here instead of
        // needing to do it every frame
        if (!circuitNonLinear) {
            if (linearSystem.factor() != null) {
                // In educational mode, try enabling stabilizers rather than stopping.
                if (nonConvergenceRecoveryEnabled && !singularStabilizersActive) {
                    singularStabilizersActive = true;
                    stampCircuit();
                    return;
                }
                if (nonConvergenceRecoveryEnabled) {
                    warn("Singular matrix!", null);
                    needsStamp = true;
                    return;
                }
                stop("Singular matrix!", null);
                return;
            }
        }

        // copy elmList to an array to avoid a bunch of calls to canCast() when doing
        // simulation
        elmArr = new CircuitElm[elmList.size()];
        int scopeElmCount = 0;
        for (int i = 0; i < elmList.size(); i++) {
            elmArr[i] = elmList.get(i);
            if (elmArr[i] instanceof ScopeElm) {
                scopeElmCount++;
            }
        }

        // copy ScopeElms to an array to avoid a second pass over entire list of elms
        // during simulation
        scopeElmArr = new ScopeElm[scopeElmCount];
        int j = 0;
        for (CircuitElm ce : elmList) {
            if (ce instanceof ScopeElm) {
                scopeElmArr[j++] = (ScopeElm) ce;
            }
        }

        needsStamp = false;
    }

    // [SP_SLV_02_04] simplify the matrix (row reduction in the solver); this speeds things up
    // quite a bit, especially for digital circuits. Then [SP_SLV_02_05] the solve path.
    private boolean reduceSystem() {
        if (!linearSystem.reduce()) {
            // This should not happen in a valid circuit. It might indicate a singular matrix.
            if (nonConvergenceRecoveryEnabled) {
                warn("Matrix error", null);
                singularStabilizersActive = true;
                return false;
            }
            stop("Matrix error", null);
            return false;
        }
        // [SP_SLV_02_09] the effective mode of the document (kept during an agent run)
        linearSystem.selectPath(circuitDocument.solverModeForStamp());
        return true;
    }

    /** [SP_SLV_02_10] True when a stamped (reduced) system exists. */
    boolean hasSolverSystem() {
        return linearSystem.hasSystem();
    }

    /**
     * [SP_SLV_02_09] A solver-mode change: stamp only (no validation, no time-step reset, no
     * analysis hook, no new engine analysis); the new stamp takes the document's mode.
     */
    void restampForSolver() {
        stampCircuit();
    }

    /** Another step until the next analysis; the matrix of a circuit with capacitors or coils holds the step. */
    void changeTimeStep(double step) {
        timeStep = step;
        if (!needsStamp && hasSolverSystem() && stopMessage == null && !elmList.isEmpty()) {
            stampCircuit();
        }
    }

    /** [SP_SLV_01_10] Fills the solver-side fields of {@code info}. */
    void fillSolverInfo(SolverInfo info) {
        linearSystem.fillInfo(info);
    }

    // make list of posts we need to draw. posts shared by 2 elements should be
    // hidden, all
    // others should be drawn. We can't use the node list for this purpose anymore
    // because wires
    // have the same node number at both ends.
    void makePostDrawList() {
        HashMap<Point, Integer> postCountMap = new HashMap<>();
        for (CircuitElm ce : elmList) {
            int posts = ce.getPostCount();
            for (int j = 0; j < posts; j++) {
                Point pt = ce.getPost(j);
                postCountMap.compute(pt, (k, v) -> (v == null) ? 1 : v + 1);
            }
        }

        postDrawList.clear();
        postVoltageMap.clear();
        badConnectionList.clear();
        // the bounding boxes of the elements, indexed: a lone post is tested only against the
        // elements whose box may hold it (a scan of every element per lone post was quadratic)
        BoxGrid boxes = null;
        for (Map.Entry<Point, Integer> entry : postCountMap.entrySet()) {
            if (entry.getValue() != 2) {
                postDrawList.add(entry.getKey());
            }

            // look for bad connections, posts not connected to other elements which
            // intersect
            // other elements' bounding boxes
            if (entry.getValue() == 1) {
                boolean bad = false;
                Point cn = entry.getKey();
                if (boxes == null) {
                    boxes = elementBoxes();
                }
                int[] candidates = boxes.at(cn.x, cn.y);
                for (int c = 0; c < candidates.length && !bad; c++) {
                    CircuitElm ce = elmList.get(candidates[c]);
                    if (ce instanceof GraphicElm) {
                        continue;
                    }
                    // does this post intersect elm's bounding box?
                    if (!ce.getBoundingBox().contains(cn.x, cn.y)) {
                        continue;
                    }
                    int k;
                    // does this post belong to the elm?
                    int pc = ce.getPostCount();
                    for (k = 0; k != pc; k++) {
                        if (ce.getPost(k).equals(cn)) {
                            break;
                        }
                    }
                    if (k == pc) {
                        bad = true;
                    }
                }
                if (bad) {
                    badConnectionList.add(cn);
                }
            }
        }
    }

    /** @return the bounding boxes of {@link #elmList}, indexed by element position */
    private BoxGrid elementBoxes() {
        int n = elmList.size();
        int[] x0 = new int[n], y0 = new int[n], x1 = new int[n], y1 = new int[n];
        for (int i = 0; i < n; i++) {
            Rectangle r = elmList.get(i).getBoundingBox();
            // Rectangle.contains: x <= px < x + width (an overflowing end holds every larger
            // px); a zero or negative size holds no point (an empty box, never a candidate)
            x0[i] = r.x;
            y0[i] = r.y;
            x1[i] = r.width <= 0 || r.height <= 0 ? r.x - 1 : (int) Math.min((long) r.x + r.width - 1, Integer.MAX_VALUE);
            y1[i] = r.width <= 0 || r.height <= 0 ? r.y - 1 : (int) Math.min((long) r.y + r.height - 1, Integer.MAX_VALUE);
        }
        return new BoxGrid(n, x0, y0, x1, y1);
    }

    String stopMessage;
    CircuitElm stopElm;

    boolean validateCircuit() {
        boolean valid = true;
        for (CircuitElm ce : elmList) {
            if (!FindPathInfo.validateElement(this, ce)) {
                if (stopMessage != null) {
                    return false;
                }
                // go on: one new analysis is enough for all repaired capacitors
                valid = false;
            }
        }
        for (CircuitElm ce : elmList) {
            String name = ce.getUnknownReference(elmList);
            if (name != null) {
                warn("Unknown name in an expression", ": " + name, ce);
            }
            String broken = ce.getBrokenSubcircuit();
            if (broken != null) {
                warn("The definition of a subcircuit cannot be built", ": " + broken, ce);
            }
            String subcircuit = ce.getMissingSubcircuit();
            if (subcircuit != null && !subcircuit.equals(broken)) {
                warn("The definition of a subcircuit is missing", ": " + subcircuit, ce);
            }
            String part = ce.getMisfitPart();
            if (part != null) {
                warn("The pins of a part do not fit the definition of its subcircuit", ": " + part, ce);
            }
        }
        return valid;
    }

    boolean needsStamp;

    // If we detect a singular matrix during simulation, enable minimal
    // stabilization stamps (gmin + tiny voltage source series conductance)
    // and re-stamp the circuit. This avoids repeated LU failures during
    // nonlinear sub-iterations for idealized circuits.
    boolean singularStabilizersActive;

    // Educational UX: try hard to keep the sim running even if the nonlinear
    // solver struggles (high-Q/near-ideal circuits can be extremely stiff).
    // Instead of stopping on non-convergence, progressively enable temporary
    // stabilizers (node shunts + larger junction gmin), and as a last resort
    // force-advance time using the last stable solution.
    boolean nonConvergenceRecoveryEnabled = true;
    int nonConvergencePanicLevel; // 0=off, higher=more damping
    int nonConvergenceStreak;
    int nonConvergenceCooldown;
    double nonConvergenceExtraGmin; // extra conductance for PN junction models
    double nonConvergenceNodeShuntR; // node-to-ground shunt resistor

    public int getConvergencePanicLevel() {
        return nonConvergencePanicLevel;
    }

    public double getExtraConvergenceGmin() {
        return nonConvergenceExtraGmin;
    }

    private void setNonConvergencePanicLevel(int level) {
        nonConvergencePanicLevel = Math.max(0, Math.min(level, 3));
        switch (nonConvergencePanicLevel) {
            case 0:
                nonConvergenceExtraGmin = 0;
                nonConvergenceNodeShuntR = Double.POSITIVE_INFINITY;
                break;
            case 1:
                nonConvergenceExtraGmin = 1e-9;
                nonConvergenceNodeShuntR = 1e9;
                break;
            case 2:
                nonConvergenceExtraGmin = 1e-6;
                nonConvergenceNodeShuntR = 1e6;
                break;
            default:
                // Strong damping: can noticeably affect waveforms, but keeps the sim alive.
                nonConvergenceExtraGmin = 1e-3;
                nonConvergenceNodeShuntR = 1e3;
                break;
        }
    }

    // analyze the circuit when something changes, so it can be simulated.
    // Most of this has been moved to preStampCircuit() so it can be avoided if the
    // simulation is stopped.
    void analyzeCircuit() {
        stopMessage = null;
        stopKey = null;
        stopElm = null;
        warningMessage = null;
        warningKey = null;
        warningElm = null;
        // [SP_AGA_03_06] the event list covers one analysis
        analysisCount++;
        solverEvents.clear();
        lastWarningEvent = null;
        singularStabilizersActive = false;
        nonConvergenceStreak = 0;
        nonConvergenceCooldown = 0;
        setNonConvergencePanicLevel(0);
        if (elmList.isEmpty()) {
            postDrawList.clear();
            badConnectionList.clear();
            return;
        }
        makePostDrawList();

        needsStamp = true;
    }

    // Numeric safety net: keep the sim alive even if some element tries to
    // stamp NaN/Inf or extreme values into the matrix.
    static final double MAX_STAMP_VALUE = 1e12;

    private double sanitizeStampValue(double x) {
        if (!Double.isFinite(x)) {
            converged = false;
            return 0;
        }
        if (x > MAX_STAMP_VALUE) {
            converged = false;
            return MAX_STAMP_VALUE;
        }
        if (x < -MAX_STAMP_VALUE) {
            converged = false;
            return -MAX_STAMP_VALUE;
        }
        return x;
    }

    // stamp value x in row i, column j, meaning that a voltage change
    // of dv in node j will increase the current into node i by x dv.
    // (Unless i or j is a voltage source node.)
    public void stampMatrix(int i, int j, double x) {
        x = sanitizeStampValue(x);
        if (i > 0 && j > 0) {
            // [SP_SLV_02_02] after reduction a constant column moves to the right side
            RowInfo ri = linearSystem.constColumn(j - 1);
            if (ri != null) {
                linearSystem.subtractRhs(i - 1, sanitizeStampValue(x * ri.value));
                return;
            }
            linearSystem.addEntry(i - 1, j - 1, x);
        }
    }

    // stamp value x on the right side of row i, representing an
    // independent current source flowing into node i
    public void stampRightSide(int i, double x) {
        x = sanitizeStampValue(x);
        if (i > 0) {
            linearSystem.addRhs(i - 1, x);
        }
    }

    // indicate that the value on the right side of row i changes in doStep()
    public void stampRightSide(int i) {
        if (i > 0) {
            linearSystem.markRightSideChanges(i - 1);
        }
    }

    // indicate that the values on the left side of row i change in doStep()
    public void stampNonLinear(int i) {
        if (i > 0) {
            linearSystem.markNonLinear(i - 1);
        }
    }

    // control voltage source vs with voltage from n1 to n2 (must
    // also call stampVoltageSource())
    public void stampVCVS(int n1, int n2, double coef, int vs) {
        int vn = nodeList.size() + vs;
        stampMatrix(vn, n1, coef);
        stampMatrix(vn, n2, -coef);
    }

    // stamp independent voltage source #vs, from n1 to n2, amount v
    public void stampVoltageSource(int n1, int n2, int vs, double v) {
        v = sanitizeStampValue(v);
        int vn = nodeList.size() + vs;
        stampMatrix(vn, n1, -1);
        stampMatrix(vn, n2, 1);
        stampRightSide(vn, v);
        stampMatrix(n1, vn, 1);
        stampMatrix(n2, vn, -1);
    }

    /**
     * An ideal wire inside an element: no voltage between the nodes, its current is the source's.
     * When wires outside join the nodes already, it carries nothing (a source from a node to
     * itself would make the matrix singular).
     */
    public void stampWire(int n1, int n2, int vs) {
        stampWire(n1, n2, vs, 0);
    }

    /** {@link #stampWire(int, int, int)} with a resistance in series. */
    public void stampWire(int n1, int n2, int vs, double resistance) {
        int vn = nodeList.size() + vs;
        if (n1 == n2) {
            stampMatrix(vn, vn, 1);
            stampRightSide(vn, 0);
            return;
        }
        stampVoltageSource(n1, n2, vs, 0);
        if (resistance > 0) {
            stampMatrix(vn, vn, resistance);
        }
    }

    // use this if the amount of voltage is going to be updated in doStep(), by
    // updateVoltageSource()
    public void stampVoltageSource(int n1, int n2, int vs) {
        int vn = nodeList.size() + vs;
        stampMatrix(vn, n1, -1);
        stampMatrix(vn, n2, 1);
        stampRightSide(vn);
        stampMatrix(n1, vn, 1);
        stampMatrix(n2, vn, -1);
    }

    // update voltage source in doStep()
    public void updateVoltageSource(int n1, int n2, int vs, double v) {
        v = sanitizeStampValue(v);
        int vn = nodeList.size() + vs;
        stampRightSide(vn, v);
    }

    public void stampResistor(int n1, int n2, double r) {
        double r0;
        if (!Double.isFinite(r) || r == 0) {
            converged = false;
            r0 = (r < 0) ? -MAX_STAMP_VALUE : MAX_STAMP_VALUE;
        } else {
            r0 = 1 / r;
        }
        r0 = sanitizeStampValue(r0);
        stampMatrix(n1, n1, r0);
        stampMatrix(n2, n2, r0);
        stampMatrix(n1, n2, -r0);
        stampMatrix(n2, n1, -r0);
    }

    public void stampConductance(int n1, int n2, double r0) {
        r0 = sanitizeStampValue(r0);
        stampMatrix(n1, n1, r0);
        stampMatrix(n2, n2, r0);
        stampMatrix(n1, n2, -r0);
        stampMatrix(n2, n1, -r0);
    }

    // specify that current from cn1 to cn2 is equal to voltage from vn1 to 2,
    // divided by g
    public void stampVCCurrentSource(int cn1, int cn2, int vn1, int vn2, double g) {
        stampMatrix(cn1, vn1, g);
        stampMatrix(cn2, vn2, g);
        stampMatrix(cn1, vn2, -g);
        stampMatrix(cn2, vn1, -g);
    }

    public void stampCurrentSource(int n1, int n2, double i) {
        i = sanitizeStampValue(i);
        stampRightSide(n1, -i);
        stampRightSide(n2, i);
    }

    // stamp a current source from n1 to n2 depending on current through vs
    public void stampCCCS(int n1, int n2, int vs, double gain) {
        int vn = nodeList.size() + vs;
        stampMatrix(n1, vn, gain);
        stampMatrix(n2, vn, -gain);
    }

    // set node voltages given right side found by solving matrix
    void applySolvedRightSide(double[] rs) {
        RowInfo[] rowInfo = linearSystem.rowInfo();
        int fullSize = linearSystem.fullSize();
        for (int j = 0; j != fullSize; j++) {
            RowInfo ri = rowInfo[j];
            double res;
            if (ri.type == RowInfo.ROW_CONST) {
                res = ri.value;
            } else {
                res = rs[ri.mapCol];
            }
            if (Double.isNaN(res)) {
                converged = false;
                break;
            }
            if (j < nodeList.size() - 1) {
                nodeVoltages[j] = res;
            } else {
                int ji = j - (nodeList.size() - 1);
                voltageSources[ji].setCurrent(ji, res);
            }
        }

        setNodeVoltages(nodeVoltages);
    }

    /** Puts the circuit back to the end of the last finished step, after an attempt that did not converge. */
    private void undoFailedStep() {
        setNodeVoltages(lastNodeVoltages);
        for (CircuitElm circuitElm : elmArr) {
            circuitElm.stepFailed();
        }
    }

    // set node voltages in each element given an array of node voltages
    void setNodeVoltages(double[] nv) {
        for (int j = 0; j != nv.length; j++) {
            double res = nv[j];
            CircuitNode cn = getCircuitNode(j + 1);
            for (int k = 0; k != cn.links.size(); k++) {
                CircuitNodeLink cnl = cn.links.get(k);
                cnl.elm.setNodeVoltage(cnl.num, res);
            }
        }
    }

    // we removed wires from the matrix to speed things up. in order to display wire
    // currents,
    // we need to calculate them now.
    void calcWireCurrents() {
        for (WireInfo wi : wireInfoList) {
            double cur = 0;
            Point p = wi.wire.getPost(wi.post);
            for (CircuitElm ce : wi.neighbors) {
                int n = ce.getNodeAtPoint(p.x, p.y);
                cur += ce.getCurrentIntoNode(n);
            }
            // get correct current polarity
            // (LabeledNodes may have wi.post == 1, in which case we flip the current sign)
            if (wi.post == 0 || (wi.wire instanceof LabeledNodeElm)) {
                wi.wire.setCurrent(-1, cur);
            } else {
                wi.wire.setCurrent(-1, -cur);
            }
        }
    }

    int countScopeElms() {
        int c = 0;
        for (CircuitElm elm : elmList) {
            if (elm instanceof ScopeElm) {
                c++;
            }
        }
        return c;
    }

    ScopeElm getNthScopeElm(int n) {
        for (CircuitElm elm : elmList) {
            if (elm instanceof ScopeElm) {
                n--;
                if (n < 0) {
                    return (ScopeElm) elm;
                }
            }
        }
        return null;
    }

    public void updateModels() {
        // [SP_SHM_01_05] a model dialog may be applied after a switch to another tab
        CircuitModels bound = CircuitModels.bind(getActiveDocument().getModels());
        try {
            for (CircuitElm elm : elmList) {
                elm.updateModels();
            }
        } finally {
            CircuitModels.bind(bound);
        }
    }

    boolean isSelection() {
        for (CircuitElm elm : elmList) {
            if (elm.isSelected()) {
                return true;
            }
        }
        return false;
    }

    /** The editor's "Create Subcircuit": the selection (or the whole circuit) as a model; problems are alerted. */
    public CustomCompositeModel getCircuitAsComposite() {
        CompositeBuild b = buildComposite(false);
        if (b.problem != null && b.problem.alert != null) {
            Window.alert(b.problem.alert);
        }
        return b.model;
    }

    /** A model built from the circuit, or the reason why none could be built. */
    public static final class CompositeBuild {
        /** The built model (no name, no catalogue entry), or null. */
        public final CustomCompositeModel model;
        /** Why no model was built, or null. */
        public final CustomCompositeModel.BuildProblem problem;

        CompositeBuild(CustomCompositeModel model, CustomCompositeModel.BuildProblem problem) {
            this.model = model;
            this.problem = problem;
        }
    }

    /**
     * [SP_AGA_01_13] "Subcircuit source": the whole circuit as a model, read-only. The selection is
     * ignored. The build allocates the nodes the subcircuit way (no ground at a
     * voltage source), without the element validation of an analysis (which would reset an
     * inductor that has no current path in the subcircuit allocation); afterwards the circuit is
     * analysed again with the normal node allocation, which gives every element the node and
     * voltage-source numbers it had, so a circuit that was stamped keeps its stamp and the
     * simulation goes on as if nothing happened (simulated time, time step, stop state, solver
     * events, node voltages and element states are unchanged — R1 of [SP_AGA_03_08] when this
     * is the active document). Call it while the document is bound.
     */
    public CompositeBuild buildCompositeReadOnly() {
        boolean stamped = !needsStamp;
        // an allocation analyseNodes() made for a later stamp is kept the same way as a stamp
        boolean allocated = nodesAnalysedFor == analysisCount;
        boolean pending = circuitInfo().analyzeFlag;
        int nodeCount = nodeList.size();
        int vsCount = voltageSourceCount;
        // the wire analysis of both passes may warn (a wire loop under recovery): the solver's
        // warning and event state is put back afterwards, so the events stay those of the last analysis
        ArrayList<SolverEvent> savedEvents = new ArrayList<>(solverEvents);
        SolverEvent savedLastWarning = lastWarningEvent;
        String savedWarningMessage = warningMessage;
        String savedWarningKey = warningKey;
        CircuitElm savedWarningElm = warningElm;
        String savedStopMessage = stopMessage;
        String savedStopKey = stopKey;
        CircuitElm savedStopElm = stopElm;
        boolean savedStabilizers = singularStabilizersActive;
        CompositeBuild b;
        try {
            b = buildComposite(true);
        } finally {
            // the normal node allocation again (deterministic: the same numbers as before the build);
            // like the build, without element validation, time-step reset or analysis hook
            boolean ok = preStampCircuit(false, false);
            boolean same = ok && !pending && nodeList.size() == nodeCount && voltageSourceCount == vsCount;
            if (same && stamped) {
                // the stamped matrices still describe this allocation
                needsStamp = false;
            }
            if (same && allocated) {
                // the validated allocation stays usable: no second validation or analysis hook
                nodesAnalysedFor = analysisCount;
            }
            solverEvents.clear();
            solverEvents.addAll(savedEvents);
            lastWarningEvent = savedLastWarning;
            warningMessage = savedWarningMessage;
            warningKey = savedWarningKey;
            warningElm = savedWarningElm;
            stopMessage = savedStopMessage;
            stopKey = savedStopKey;
            stopElm = savedStopElm;
            singularStabilizersActive = savedStabilizers;
        }
        return b;
    }

    /**
     * The shared builder of a subcircuit model: external pins are the non-internal label texts,
     * also several on one node (pin side from the direction of the first label); wires, labels,
     * scopes, graphics and ground are not part of the model; ground becomes the model's ground node. Never alerts: problems carry
     * the editor's alert text and the agent's reason.
     *
     * @param readOnly           true (agent): ignore the selection, and allocate the nodes without
     *                           element validation ({@link #preStampCircuit(boolean, boolean)});
     *                           false (editor): the selection when there is one, as before
     */
    CompositeBuild buildComposite(boolean readOnly) {
        String nodeDump;
        String dump;
        // String models = "";
        CustomLogicModel.clearDumpedFlags();
        DiodeModel.clearDumpedFlags();
        TransistorModel.clearDumpedFlags();
        @SuppressWarnings("unchecked")
        Vector<LabeledNodeElm>[] sideLabels = new Vector[] {
                new Vector<>(), new Vector<>(),
                new Vector<>(), new Vector<>()
        };
        Vector<ExtListEntry> extList = new Vector<>();
        boolean sel = !readOnly && isSelection();

        // redo node allocation to avoid auto-assigning ground
        if (!preStampCircuit(true, !readOnly)) {
            // [SP_AGA_01_13] node allocation failure: the editor shows nothing (as before)
            return new CompositeBuild(null, new CustomCompositeModel.BuildProblem(null,
                    "the node allocation of the source circuit failed (its wire analysis reports an error"
                            + (stopMessage != null ? ": " + stopMessage : "") + ")"));
        }

        boolean[] used = new boolean[nodeList.size()];
        boolean[] extnodes = new boolean[nodeList.size()];
        java.util.HashSet<String> extNames = new java.util.HashSet<>();

        // find all the labeled nodes, get a list of them, and create a node number map
        for (CircuitElm ce : elmList) {
            if (sel && !ce.isSelected()) {
                continue;
            }
            if (ce.getUnresolvedModelName() != null && ce.getMissingSubcircuit() != null) {
                // [SP_ELB_02_06] what is on its pins is not known
                boolean broken = ce.getBrokenSubcircuit() != null;
                return new CompositeBuild(null, new CustomCompositeModel.BuildProblem(
                        Locale.LS(broken ? "The definition of a subcircuit cannot be built" : "The definition of a subcircuit is missing")
                                + ": " + ce.getMissingSubcircuit(),
                        "the definition of subcircuit " + ce.getMissingSubcircuit() + (broken ? " cannot be built" : " is missing")));
            }
            if (ce instanceof LabeledNodeElm) {
                LabeledNodeElm lne = (LabeledNodeElm) ce;
                if (lne.isInternal()) {
                    continue;
                }

                // already added to list? (labels with one text are one pin)
                if (!extNames.add(lne.text)) {
                    continue;
                }

                int side = ChipElm.SIDE_W;
                int _dx = ce.getDx();
                int _dy = ce.getDy();
                if (Math.abs(_dx) >= Math.abs(_dy) && _dx > 0) {
                    side = ChipElm.SIDE_E;
                }
                if (Math.abs(_dx) <= Math.abs(_dy) && _dy < 0) {
                    side = ChipElm.SIDE_N;
                }
                if (Math.abs(_dx) <= Math.abs(_dy) && _dy > 0) {
                    side = ChipElm.SIDE_S;
                }

                // create ext list entry for external nodes
                sideLabels[side].add(lne);
                if (extnodes[ce.getNode(0)]) {
                    // [SP_ELB_02_06] pins joined by wires are a use of the node
                    used[ce.getNode(0)] = true;
                }
                extnodes[ce.getNode(0)] = true;
                if (ce.getNode(0) == 0) {
                    return new CompositeBuild(null, new CustomCompositeModel.BuildProblem(
                            "Node \"" + lne.text + "\" can't be connected to ground",
                            "node " + lne.text + " can't be connected to ground"));
                }
            }
        }

        sideLabels[ChipElm.SIDE_W].sort((a, b) -> Integer.signum(a.getY() - b.getY()));
        sideLabels[ChipElm.SIDE_E].sort((a, b) -> Integer.signum(a.getY() - b.getY()));
        sideLabels[ChipElm.SIDE_N].sort((a, b) -> Integer.signum(a.getX() - b.getX()));
        sideLabels[ChipElm.SIDE_S].sort((a, b) -> Integer.signum(a.getX() - b.getX()));

        for (int side = 0; side < sideLabels.length; side++) {
            for (int pos = 0; pos < sideLabels[side].size(); pos++) {
                LabeledNodeElm lne = sideLabels[side].get(pos);
                ExtListEntry ent = new ExtListEntry(lne.text, lne.getNode(0), pos, side);
                extList.add(ent);
            }
        }

        // output all the elements
        StringBuilder nodeDumpBuilder = new StringBuilder();
        StringBuilder dumpBuilder = new StringBuilder();
        java.util.HashSet<String> keptLabels = new java.util.HashSet<>();
        CompositeLayout layout = new CompositeLayout();
        for (CircuitElm ce : elmList) {
            if (sel && !ce.isSelected()) {
                continue;
            }
            // [SP_ELB_02_06] of the labels only those that an expression names are part of the model
            if (ce instanceof LabeledNodeElm && (keptLabels.contains(((LabeledNodeElm) ce).text)
                    || !isNamed((LabeledNodeElm) ce, sel) || !keptLabels.add(((LabeledNodeElm) ce).text))) {
                layout.addOther(ce.dump());
                continue;
            }
            // don't need these elements dumped
            if (ce instanceof ScopeElm) {
                continue;
            }
            if (ce instanceof WireElm || ce instanceof GraphicElm || ce instanceof GroundElm) {
                layout.addOther(ce.dump());
                continue;
            }
            int j;
            if (!nodeDumpBuilder.toString().isEmpty()) {
                nodeDumpBuilder.append("\r");
            }
            nodeDumpBuilder.append(ce.getClass().getSimpleName());
            for (j = 0; j != ce.getPostCount(); j++) {
                int n = ce.getNode(j);
                used[n] = true;
                nodeDumpBuilder.append(" ").append(n);
            }

            String tstring = ce.dump();
            layout.addPart(tstring);
            // remove unused type + x1 y1 x2 y2 coords for internal components
            tstring = tstring.replaceFirst("[A-Za-z0-9]+ -?\\d+ -?\\d+ -?\\d+ -?\\d+ ", "");
            if (!dumpBuilder.toString().isEmpty()) {
                dumpBuilder.append(" ");
            }
            dumpBuilder.append(CustomLogicModel.escape(tstring));
        }
        dump = dumpBuilder.toString();
        nodeDump = nodeDumpBuilder.toString();

        for (ExtListEntry ent : extList) {
            if (!used[ent.node]) {
                return new CompositeBuild(null, new CustomCompositeModel.BuildProblem(
                        "Node \"" + ent.name + "\" is not used!", "node " + ent.name + " is not used"));
            }
        }

        boolean first = true;
        for (int q : unconnectedNodes) {
            if (!extnodes[q] && used[q]) {
                if (nodesWithGroundConnectionCount == 0 && first) {
                    first = false;
                    continue;
                }
                return new CompositeBuild(null, new CustomCompositeModel.BuildProblem(
                        "Some nodes are unconnected!", "some nodes are unconnected"));
            }
        }

        CustomCompositeModel built = CustomCompositeModel.createDetached(nodeDump, dump, extList);
        built.layout = layout.toString();
        return new CompositeBuild(built, null);
    }

    /** Whether an expression of the circuit, or of its selected elements, reads the voltage of a label. */
    private boolean isNamed(LabeledNodeElm label, boolean selected) {
        for (CircuitElm ce : elmList) {
            if ((!selected || ce.isSelected()) && ce.readsVoltage(label.text)) {
                return true;
            }
        }
        return false;
    }

    public boolean converged; // TODO: Add checkConverged()
    /** Steps that ended with a solution; unchanged while a step is retried or forced through without one. */
    public int finishedSteps;
    public int subIterations;

    boolean dumpMatrix;
    public long lastIterTime;
    int steps = 0;

    // Per-step solver diagnostics fire on most frames of an adaptive-timestep circuit; build
    // and log them only in developer mode so they do not evict real errors from the log.
    private boolean traceSteps() {
        return circuitInfo().developerMode;
    }

    // [SP_SLV_02_03] the reduced system's assembled values, row by row
    void dumpCircuitMatrix() {
        int size = linearSystem.size();
        for (int j = 0; j < size; j++) {
            StringBuilder xBuilder = new StringBuilder();
            for (int i = 0; i < size; i++) {
                xBuilder.append(linearSystem.assembledValue(j, i)).append(",");
            }
            console(xBuilder.toString());
        }
        console("done");
    }

    void runCircuit(boolean didAnalyze) {
        if (!linearSystem.hasSystem() || elmList.isEmpty()) {
            linearSystem.drop();
            return;
        }

        long stepRate = (long) (160 * cirSim.getIterCount());
        long tm = System.currentTimeMillis();
        long frameStart = tm; // Capture start time of this simulation step
        long lit = lastIterTime;
        if (lit == 0) {
            lastIterTime = tm;
            return;
        }

        // Check if we don't need to run simulation (for very slow simulation speeds).
        // If the circuit changed, do at least one iteration to make sure everything is
        // consistent.
        if (1000 >= stepRate * (tm - lastIterTime) && !didAnalyze) {
            return;
        }

        boolean delayWireProcessing = scopeManager().canDelayWireProcessing();

        FramePacing pacing = new FramePacing(stepRate, frameStart, (int) (1000 / minFrameRate), lit);
        if (stepLoop(!delayWireProcessing, pacing)) {
            lastIterTime = pacing.lit;
            if (delayWireProcessing) {
                calcWireCurrents();
            }
        }
        // System.out.println((System.currentTimeMillis()-lastFrameTime)/(double) iter);
    }

    /**
     * Decides after every completed timestep whether {@link #stepLoop} takes another one: the
     * wall-clock pacing of a free-running frame, or the end conditions of an agent run.
     */
    public interface StepObserver {
        /**
         * Called after a timestep completed: time advanced, elements, wire currents (when computed
         * per step), scopes and the last node voltages are updated.
         *
         * @return true to take another timestep
         */
        boolean afterStep();

        /**
         * Called after a step forced through without convergence (non-convergence recovery): time
         * advanced, the node voltages are the last stable solution, elements and scopes were not
         * updated. The loop then ends the frame.
         */
        default void afterForcedStep() {
        }
    }

    /**
     * Wall-clock pacing of one free-running frame: the speed bar's step rate, at most
     * {@code 1000 / minFrameRate} ms of computation per frame, and a stop request.
     */
    private final class FramePacing implements StepObserver {
        private final long stepRate;
        private final long frameStart;
        private final int frameTimeLimit;
        private final int timeStepCountAtFrameStart;
        /** Wall time of the last completed timestep (becomes {@code lastIterTime}). */
        long lit;

        FramePacing(long stepRate, long frameStart, int frameTimeLimit, long lit) {
            this.stepRate = stepRate;
            this.frameStart = frameStart;
            this.frameTimeLimit = frameTimeLimit;
            this.timeStepCountAtFrameStart = timeStepCount;
            this.lit = lit;
        }

        @Override
        public boolean afterStep() {
            long tm = System.currentTimeMillis();
            lit = tm;
            // Check whether enough time has elapsed to perform an *additional* iteration after
            // those we have already completed. But limit total computation time to 50ms (20fps)
            // by default
            if ((long) (timeStepCount - timeStepCountAtFrameStart) * 1000 >= stepRate * (tm - lastIterTime)
                    || (tm - frameStart > frameTimeLimit)) {
                return false;
            }
            return simRunning;
        }
    }

    /**
     * [SP_AGA_02_10] Stepping of an agent run: takes timesteps of the analysed and stamped circuit
     * until {@code observer} declines another one, the solver stops or a frame-ending recovery
     * path is taken (a re-stamp after enabling the singular-matrix stabilisers, a forced
     * non-converged step). No repaint and no wall-clock pacing: the speed bar and the running
     * flag do not apply. The caller checks the stop state and calls again as needed.
     *
     * @param wireCurrentsEachStep compute wire currents after every step (a probe reads them);
     *                             otherwise they may be computed once at the end, as a free-running
     *                             frame does when no scope views a wire
     */
    public void runSteps(StepObserver observer, boolean wireCurrentsEachStep) {
        if (!linearSystem.hasSystem() || elmList.isEmpty()) {
            linearSystem.drop();
            return;
        }
        boolean delay = !wireCurrentsEachStep && scopeManager().canDelayWireProcessing();
        if (stepLoop(!delay, observer) && delay) {
            calcWireCurrents();
        }
    }

    /** @return true while {@link #findOperatingPoint} runs */
    public boolean isDcAnalysis() {
        return circuitInfo().dcAnalysisFlag;
    }

    /** Steps after which a circuit does not settle: an oscillator, or a model that runs away. */
    private static final int MAX_OPERATING_POINT_STEPS = 50;

    /** The end of {@link #findOperatingPoint}: two steps in a row change no node voltage. */
    private final class OperatingPointObserver implements StepObserver {
        int steps;
        private int quietSteps;
        boolean failed;

        @Override
        public boolean afterStep() {
            steps++;
            quietSteps = lastNodeChange < 1e-6 ? quietSteps + 1 : 0;
            return !isDone();
        }

        @Override
        public void afterForcedStep() {
            failed = true;
        }

        boolean isDone() {
            return isSettled() || steps >= MAX_OPERATING_POINT_STEPS;
        }

        boolean isSettled() {
            return quietSteps >= 2;
        }
    }

    /** The largest change of a node voltage in the last step of {@link #findOperatingPoint}. */
    private double lastNodeChange;

    /**
     * [SP_SIM_02_07] Puts the circuit, which was just reset, at its DC operating point: capacitors are
     * open, coils are short circuits, periodic sources give their offset, and the time stands still.
     * The capacitors then have the voltages and the coils the currents to start from. The caller
     * analyses the circuit again, because the matrix is that of the DC mode.
     *
     * @return false when there is none or the solver found none: the state of the circuit is then of no use
     */
    boolean findOperatingPoint() {
        if (elmList.isEmpty()) {
            return true;
        }
        OperatingPointObserver observer = new OperatingPointObserver();
        circuitInfo().dcAnalysisFlag = true;
        try {
            analyzeCircuit();
            // a call of the loop that enables the stabilizers for a singular matrix ends without a step
            for (int i = 0; i != 5 && !observer.isDone() && !observer.failed && stopMessage == null; i++) {
                if (!needsStamp || preStampAndStampCircuit()) {
                    runSteps(observer, true);
                }
            }
        } catch (Exception e) {
            console("Exception while looking for the DC operating point: " + e.getMessage());
            observer.failed = true;
        } finally {
            circuitInfo().dcAnalysisFlag = false;
        }
        return observer.isSettled() && !observer.failed && stopMessage == null;
    }

    /**
     * For {@link CircuitElm#stepFinished()}, before the step's voltages replace the previous ones.
     *
     * @return the largest change of a node voltage from the previous finished step to this one, in volts
     */
    public double getLargestNodeChange() {
        double largest = 0;
        for (int i = 0; i != nodeVoltages.length; i++) {
            largest = Math.max(largest, Math.abs(nodeVoltages[i] - lastNodeVoltages[i]));
        }
        return largest;
    }

    // steps since the last one with convergence issues: three let the time step grow. Kept between calls
    // of stepLoop, whose length depends on the clock
    private int goodIterations;

    /**
     * The timestep loop shared by free-running frames ({@link #runCircuit}) and agent runs
     * ({@link #runSteps}): Newton iteration, time-step halving/doubling, non-convergence recovery
     * and the per-step updates, until {@code observer} declines another step.
     *
     * @return true when the loop ended normally; false when it returned early (stop, or a
     *         re-stamp that ends the frame), in which case the frame's trailing work is skipped
     */
    private boolean stepLoop(boolean wireCurrentsEachStep, StepObserver observer) {
        boolean debugPrint = dumpMatrix;
        dumpMatrix = false;
        // [SP_SIM_02_07] the time stands still, nothing records
        final boolean dcAnalysis = circuitInfo().dcAnalysisFlag;

        for (;;) {
            if (goodIterations >= 3 && timeStep < maxTimeStep) {
                // things are going well, double the time step
                timeStep = Math.min(timeStep * 2, maxTimeStep);
                if (traceSteps())
                    console("timestep up = " + timeStep + " at " + t);
                stampCircuit();
                goodIterations = 0;
            }
            // an in-loop re-stamp (time step, recovery) that ended without a system (a warned
            // matrix error) leaves nothing to step
            if (!linearSystem.hasSystem()) {
                return false;
            }

            CircuitElm[] elmArr = this.elmArr;
            for (CircuitElm circuitElm : elmArr) {
                circuitElm.startIteration();
            }

            steps++;

            int subIterCount;
            if (nonConvergenceRecoveryEnabled && nonConvergencePanicLevel > 0) {
                // In panic mode, don't burn thousands of Newton iterations.
                // Try a smaller budget, then escalate stabilizers if needed.
                subIterCount = 300;
            } else {
                subIterCount = dcAnalysis ? 300 : (adjustTimeStep && timeStep / 2 > minTimeStep) ? 100 : 5000;
            }
            int subIter = 0;

            boolean matrixFailureThisIteration = false;

            CircuitElm firstNonConvergedElm = null;

            final LinearSystem system = linearSystem;

            for (subIter = 0; subIter < subIterCount; subIter++) {
                converged = true;
                subIterations = subIter;
                firstNonConvergedElm = null;

                // [SP_SLV_01_05] the constant part (rhs always; matrix for a nonlinear circuit)
                system.restoreSnapshot(circuitNonLinear);

                for (CircuitElm circuitElm : elmArr) {
                    circuitElm.doStep();
                    if (!converged && firstNonConvergedElm == null) {
                        firstNonConvergedElm = circuitElm;
                    }
                }

                if (stopMessage != null) {
                    undoFailedStep();
                    return false;
                }

                if (debugPrint) {
                    debugPrint = false;
                    dumpCircuitMatrix();
                }

                if (circuitNonLinear) {
                    // stop if converged (elements check for convergence in doStep())
                    if (converged && subIter > 0) {
                        break;
                    }
                    SingularityReport singular = system.factor();
                    if (singular != null) {
                        matrixFailureThisIteration = true;
                        // If LU factorization fails, enable persistent stabilizers and re-stamp.
                        // This handles idealized/legacy configurations that are structurally singular.
                        if (!singularStabilizersActive) {
                            singularStabilizersActive = true;
                            console("Enabling singular-matrix stabilizers and re-stamping circuit");
                            undoFailedStep(); // the next frame starts this step anew
                            stampCircuit();
                            return false;
                        }

                        // Stabilizers active and still singular: escalate (SP_SIM_02 SINGULAR). Do not
                        // stamp and re-factor here: stampCircuit already adds the stabilizers while
                        // singularStabilizersActive (the recovery below re-stamps).
                        // [SP_SLV_01_09] the report names the unknown of the failed reduced column.
                        int matrixSize = system.size();
                        console("Singular matrix: pivot failed with stabilizers at col=" + singular.column +
                                " row=" + singular.row + " abs=" + singular.pivotAbs + " var=" + describeMatrixVariable(singular));
                        if (matrixSize > 0 && matrixSize <= 12) {
                            console("lu_factor failed (stabilized): matrixSize=" + matrixSize +
                                    ", nodeListSize=" + nodeList.size() + ", voltageSourceCount=" + voltageSourceCount);
                            dumpCircuitMatrix();
                        }
                        if (nonConvergenceRecoveryEnabled) {
                            // Treat as a hard numeric condition; apply strong damping and try again.
                            if (nonConvergencePanicLevel < 3) {
                                setNonConvergencePanicLevel(3);
                            }
                            warn("Singular matrix!", null);
                            undoFailedStep();
                            stampCircuit();
                            // Fall back into the standard recovery path by treating this as a failed iteration.
                            subIter = subIterCount;
                            break;
                        }
                        stop("Singular matrix!", null);
                        return false;
                    }
                }

                applySolvedRightSide(system.solve());

                if (!circuitNonLinear) {
                    break;
                }
            }

            if (subIter == subIterCount) {
                // convergence failed
                goodIterations = 0;

                boolean canReduceTimeStep = !dcAnalysis && !matrixFailureThisIteration && adjustTimeStep && (timeStep / 2 > minTimeStep);
                if (canReduceTimeStep) {
                    timeStep /= 2;
                    if (traceSteps())
                        console("timestep down to " + timeStep + " at " + t);
                    // we reduced the timestep. reset circuit state to the way it was at start of iteration
                    undoFailedStep();
                    stampCircuit();
                    continue;
                }

                // We are at/near minTimeStep or cannot reduce further.
                if (nonConvergenceRecoveryEnabled) {
                    nonConvergenceStreak++;
                    nonConvergenceCooldown = 0;

                    // Escalate damping/stabilization.
                    if (nonConvergencePanicLevel < 3) {
                        setNonConvergencePanicLevel(nonConvergencePanicLevel + 1);
                    }

                    // Clamp timestep so we don't go below minTimeStep.
                    if (timeStep < minTimeStep) {
                        timeStep = minTimeStep;
                    }
                    if (maxTimeStep < timeStep) {
                        maxTimeStep = timeStep;
                    }

                    // If we keep failing even at max panic level, force-advance time using the
                    // last stable solution instead of stopping. This sacrifices accuracy on the
                    // spike, but keeps the simulation responsive and running.
                    if (nonConvergencePanicLevel >= 3 && nonConvergenceStreak >= 3) {
                        console("non-convergence: forcing step at t=" + t + " (" + subIter + " iters, elm="
                                + (firstNonConvergedElm != null ? firstNonConvergedElm.getElementId() : "?") + ")");
                        // [SP_AGA_03_06] a step forced through without convergence is an event
                        // naming the first non-converged element (no stop, no warning slot)
                        String key = firstNonConvergedElm != null
                                ? "Convergence failed! Element: " + firstNonConvergedElm.getElementId()
                                : "Convergence failed!";
                        recordEvent(key, Locale.LS(key), false, firstNonConvergedElm);
                        undoFailedStep();
                        if (dcAnalysis) {
                            observer.afterForcedStep();
                            break;
                        }
                        this.t += timeStep;
                        timeStepAccum += timeStep;
                        if (timeStepAccum >= maxTimeStep) {
                            timeStepAccum -= maxTimeStep;
                            timeStepCount++;
                        }
                        // Skip element updates/scopes for this forced step; we didn't obtain a new solution.
                        observer.afterForcedStep();
                        break;
                    }

                    // Try again with extra stabilizers.
                    undoFailedStep();
                    stampCircuit();
                    continue;
                }

                // Legacy behavior (stop) if recovery disabled.
                console("convergence failed after " + subIter + " iterations");
                if (firstNonConvergedElm != null) {
                    String id = firstNonConvergedElm.getElementId();
                    stop("Convergence failed! Element: " + id, firstNonConvergedElm);
                } else {
                    stop("Convergence failed!", null);
                }
                break;
            }

            if (traceSteps() && (subIter > 5 || timeStep < maxTimeStep)) {
                console("converged after " + subIter + " iterations, timeStep = " + timeStep);
            }

            if (subIter < 3) {
                goodIterations++;
            } else {
                goodIterations = 0;
            }

            // Successful convergence: gradually relax panic stabilizers.
            if (nonConvergenceRecoveryEnabled && nonConvergencePanicLevel > 0) {
                nonConvergenceStreak = 0;
                // Only cool down when convergence is reasonably fast.
                if (subIter < 8) {
                    nonConvergenceCooldown++;
                    if (nonConvergenceCooldown >= 30) {
                        setNonConvergencePanicLevel(nonConvergencePanicLevel - 1);
                        nonConvergenceCooldown = 0;
                    }
                } else {
                    nonConvergenceCooldown = 0;
                }
            }

            if (!dcAnalysis) {
                this.t += timeStep;
                timeStepAccum += timeStep;
                if (timeStepAccum >= maxTimeStep) {
                    timeStepAccum -= maxTimeStep;
                    timeStepCount++;
                }
            }
            finishedSteps++;
            for (CircuitElm circuitElm : elmArr) {
                circuitElm.stepFinished();
            }
            if (wireCurrentsEachStep) {
                calcWireCurrents();
            }
            if (dcAnalysis) {
                lastNodeChange = getLargestNodeChange();
            } else {
                ScopeManager scopeManager = scopeManager();
                for (int i = 0; i < scopeManager.scopeCount; i++) {
                    scopeManager.scopes[i].timeStep();
                }
                for (ScopeElm scopeElm : scopeElmArr) {
                    scopeElm.stepScope();
                }
                CirSim cirSim = (CirSim) this.cirSim;
                cirSim.callTimeStepHook();
                if (nodeVoltages == null) {
                    return false; // the hook loaded another circuit or reset this one: nothing of this step is left
                }
            }

            // save last node voltages so we can restart the next iteration if necessary
            // a plain loop [SP_SLV_02_10]: cheaper than the compiled System.arraycopy for a per-step copy
            final double[] nv = nodeVoltages;
            final double[] last = lastNodeVoltages;
            for (int i = 0, n = last.length; i < n; i++) {
                last[i] = nv[i];
            }
            // console("set lastrightside at " + t + " " + lastNodeVoltages);
            solvedAnalysis = analysisCount;

            if (!observer.afterStep()) {
                break;
            }
        } // for (iter = 1; ; iter++)
        return true;
    }

    /**
     * Stamp very large resistors from each non-internal node to ground.
     * This adds a tiny conductance (gmin-like) to help avoid singular matrices.
     *
     * Also adds a tiny series resistance to each voltage source by stamping a small
     * diagonal term on the corresponding current-variable row/column. This helps in
     * idealized configurations where the matrix becomes structurally singular due to
     * unconstrained voltage-source currents.
     */
    private void stampSingularMatrixStabilizers() {
        // 1e12 ohm gives 1e-12 S conductance, small enough to not affect most circuits.
        final double rStabilize = 1e12;
        final double gStabilize = 1.0 / rStabilize;
        for (int n = 1; n < nodeList.size(); n++) {
            if (getCircuitNode(n).internal) {
                continue;
            }
            stampResistor(0, n, rStabilize);
        }

        // Add a tiny diagonal for each voltage-source current variable.
        // Voltage-source current variables use the pseudo-node numbering:
        // vn = nodeList.size() + vsIndex
        for (int vs = 0; vs < voltageSourceCount; vs++) {
            int vn = nodeList.size() + vs;
            stampMatrix(vn, vn, gStabilize);
        }
    }

    /**
     * Stamp temporary stabilizers when the nonlinear solver fails to converge.
     * This intentionally trades accuracy on spikes for robustness.
     */
    private void stampNonConvergenceStabilizers() {
        if (!Double.isFinite(nonConvergenceNodeShuntR)) {
            return;
        }

        double r = nonConvergenceNodeShuntR;
        for (int n = 1; n < nodeList.size(); n++) {
            if (getCircuitNode(n).internal) {
                continue;
            }
            stampResistor(0, n, r);
        }

        double g = 1.0 / r;
        for (int vs = 0; vs < voltageSourceCount; vs++) {
            int vn = nodeList.size() + vs;
            stampMatrix(vn, vn, g);
        }
    }

    // [SP_SLV_01_09] the unknown of a singularity report's reduced column, as text (also kept in
    // the report's variable)
    private String describeMatrixVariable(SingularityReport report) {
        if (report.column < 0) {
            return "(unknown)";
        }
        if (report.unknown < 0) {
            return "(out-of-range col=" + report.column + ")";
        }
        report.variable = unknownText(report.unknown);
        return report.variable;
    }

    // node voltages first, then voltage-source currents
    private String unknownText(int unknown) {
        int nodeVarCount = nodeList.size() - 1;
        if (unknown < nodeVarCount) {
            int nodeIndex = unknown + 1;
            return "nodeVoltage(node=" + nodeIndex + ")";
        }
        int vsIndex = unknown - nodeVarCount;
        if (vsIndex >= 0 && vsIndex < voltageSourceCount) {
            CircuitElm src = voltageSources[vsIndex];
            String name = (src != null) ? src.getClass().getSimpleName() : "null";
            String id = (src != null) ? src.getElementId() : "";
            return "voltageSourceCurrent(vs=" + vsIndex + ", elm=" + name + ", id=" + id + ")";
        }
        return "(out-of-range col=" + unknown + ")";
    }

    String dumpSelectedItems() {
        StringBuilder data = new StringBuilder();
        for (int i = elmList.size() - 1; i >= 0; i--) {
            CircuitElm ce = elmList.get(i);
            String m = ce.dumpModel();
            if (m != null && !m.isEmpty()) {
                data.append(m).append("\n");
            }
            // See notes on do cut why we don't copy ScopeElms.
            if (ce.isSelected() && !(ce instanceof ScopeElm)) {
                // same line as the text exporter (with description); nothing for dump-less elements
                String elmDump = CircuitElm.dumpElm(ce);
                if (elmDump != null) {
                    data.append(elmDump).append("\n");
                }
            }
        }
        return data.toString();
    }

}
