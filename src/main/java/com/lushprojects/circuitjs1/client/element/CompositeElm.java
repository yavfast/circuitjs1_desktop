package com.lushprojects.circuitjs1.client.element;

import jsinterop.annotations.JsMethod;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitElmCreator;
import com.lushprojects.circuitjs1.client.CircuitNode;
import com.lushprojects.circuitjs1.client.CircuitNodeLink;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.SymbolFlags;
import com.lushprojects.circuitjs1.client.io.json.CircuitElementFactory;

import java.util.ArrayList;
import java.util.Map;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map.Entry;

// Circuit element made up of a composition of other circuit elements
// Using this will be (relatively) inefficient in terms of simulation performance because
// all the internal workings of the element are simulated from the individual components.
// However, it may allow some types of components to be more quickly programed in to the simulator
// than writing each component from scratch.
//
// It also provides a path to allow user created circuits to be 
// re-imported in to the simuation as new circuit elements.

// Instatiations should:
// - Set the variable "diagonal" in the constructors
// - Override constructors to set up the elements posts/leads etc. and configure the contents of the CompositeElm
// - Override getDumpType, dump, draw, getInfo, setPoints, canViewInScope

public abstract class CompositeElm extends CircuitElm {

    protected static class VoltageSourceRecord {
        int vsNumForElement;
        int vsNode;
        CircuitElm elm; // null for the wire of a shared pin
        // [SP_ELB_02_06] the source is an ideal wire: from a pin to the first pin on its inner
        // node (post), or through a switch while it is closed
        boolean wire;
        int post;
        double current;
    }

    // need to use escape() instead of converting spaces to _'s so composite elements can be nested
    static final int FLAG_ESCAPE = 1;

    // list of elements contained in this subcircuit
    ArrayList<CircuitElm> compElmList;

    // list of nodes, mapping each one to a list of elements that reference that node
    protected ArrayList<CircuitNode> compNodeList;

    protected int numPosts = 0;
    protected int numNodes = 0;
    protected int[] nodes;
    protected Point[] posts;
    // [SP_ELB_02_06] for each post the first post on the same inner node (itself when it is alone).
    // Every post has a node of its own outside; a wire joins the others to the first one.
    private int[] sharedPost;
    protected ArrayList<VoltageSourceRecord> voltageSources;

    CompositeElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public CompositeElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f) {
        super(circuitDocument, xa, ya, xb, yb, f);
    }

    CompositeElm(CircuitDocument circuitDocument, int xx, int yy, String s, int[] externalNodes) {
        super(circuitDocument, xx, yy);
        loadComposite(null, s, externalNodes);
        allocNodes();
    }

    public CompositeElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st, String s, int[] externalNodes) {
        super(circuitDocument, xa, ya, xb, yb, f);
        loadComposite(st, s, externalNodes);
        allocNodes();
    }

    @Override
    public void setCircuitDocument(com.lushprojects.circuitjs1.client.CircuitDocument circuitDocument) {
        super.setCircuitDocument(circuitDocument);
        // Propagate to all internal elements
        if (compElmList != null) {
            for (CircuitElm elm : compElmList) {
                elm.setCircuitDocument(circuitDocument);
            }
        }
    }

    /** The values of the parts in their order, each list after its length. */
    @Override
    public double[] getUnsavedState() {
        if (compElmList == null) {
            return null;
        }
        ArrayList<Double> all = new ArrayList<>();
        boolean any = false;
        for (CircuitElm part : compElmList) {
            double[] values = part.getUnsavedState();
            any |= values != null;
            all.add(values == null ? 0. : values.length);
            for (int i = 0; values != null && i < values.length; i++) {
                all.add(values[i]);
            }
        }
        if (!any) {
            return null;
        }
        double[] result = new double[all.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = all.get(i);
        }
        return result;
    }

    @Override
    public void setUnsavedState(double[] values) {
        int next = 0;
        for (CircuitElm part : compElmList) {
            double[] own = new double[(int) values[next++]];
            for (int i = 0; i < own.length; i++) {
                own[i] = values[next++];
            }
            if (own.length > 0) {
                part.setUnsavedState(own);
            }
        }
    }

    boolean useEscape() {
        return (flags & FLAG_ESCAPE) != 0;
    }

    /** A part as the program defines it, not with the model or option the user chose last for a new element. */
    private CircuitElm constructPart(String type) {
        LastUsedValues chosen = LastUsedValues.resetToInitial();
        try {
            return CircuitElmCreator.constructElement(circuitDocument, type, 0, 0);
        } finally {
            chosen.restore();
        }
    }

    /** The line of a part without its type and coordinates; a transformer sets an end point of its own. */
    private static String withoutPlace(String line) {
        return CompositeLayout.withoutPlace(line);
    }

    /** Lines saved before the place of a transformer was left out begin with it: "T 0 0 0 32", "406 0 0 0 -32". */
    static String partSettings(int type, String entry) {
        return type == 'T' && entry.startsWith("T 0 0 ") || type == 406 && entry.startsWith("406 0 0 ")
                ? withoutPlace(entry) : entry;
    }

    /** Builds a part from its settings; a part, never drawn, does not change the look of the circuit's own transistors. */
    private CircuitElm createPart(int type, int flags, StringTokenizer st) {
        SymbolFlags look = symbolFlags().copy();
        try {
            return CircuitElmCreator.createCe(circuitDocument, type, 0, 0, 0, 0, flags, st);
        } finally {
            symbolFlags().set(look);
        }
    }

    public void loadComposite(StringTokenizer stIn, String model, int[] externalNodes) {
        StringTokenizer modelLinet = new StringTokenizer(model, "\r");
        compElmList = new ArrayList<>();

        while (modelLinet.hasMoreTokens()) {
            String line = modelLinet.nextToken();
            StringTokenizer stModel = new StringTokenizer(line, " +\t\n\r\f");
            String ceType = stModel.nextToken();
            CircuitElm newce = constructPart(ceType);
            if (stIn != null) {
                int tint = newce.getDumpType();
                String dumpedCe = stIn.nextToken();
                if (useEscape())
                    dumpedCe = partSettings(tint, CustomLogicModel.unescape(dumpedCe));
                StringTokenizer stCe = new StringTokenizer(dumpedCe, useEscape() ? " " : "_");
                int flags = parseInt(stCe.nextToken());
                newce = createPart(tint, flags, stCe);
                if (newce instanceof CompositeElm)
                    ((CompositeElm) newce).fitPins(stModel.countTokens());
            }
            if (newce instanceof GroundElm)
                ((GroundElm) newce).setOldStyle();
            compElmList.add(newce);
        }
        connectParts(model, externalNodes);
    }

    // what connectParts() was called with
    private String partNodes;
    private int[] pinNodes;
    // [SP_ELB_02_06] "Pins that do not fit": the nodes such a pin leaves open, and the first part with one
    private ArrayList<CircuitNode> openNodes = new ArrayList<>();
    private CircuitElm misfitPart;

    /**
     * Builds the nodes and voltage sources from the parts as they are now: their settings decide
     * how many of both they have inside.
     */
    private void connectParts(String model, int[] externalNodes) {
        partNodes = model;
        pinNodes = externalNodes;
        HashMap<Integer, CircuitNode> compNodeHash = new HashMap<>();
        StringTokenizer modelLinet = new StringTokenizer(model, "\r");
        CircuitNode cn;
        CircuitNodeLink cnLink;
        VoltageSourceRecord vsRecord;

        compNodeList = new ArrayList<>();
        voltageSources = new ArrayList<>();
        openNodes = new ArrayList<>();
        misfitPart = null;
        ArrayList<CircuitNode> unlistedNodes = new ArrayList<>();

        for (CircuitElm newce : compElmList) {
            StringTokenizer stModel = new StringTokenizer(modelLinet.nextToken(), " +\t\n\r\f");
            stModel.nextToken(); // the type
            int postCount = newce.getPostCount();
            if (stModel.countTokens() != postCount && misfitPart == null)
                misfitPart = newce;
            int thisPost = 0;
            while (stModel.hasMoreTokens()) {
                int nodeOfThisPost = parseInt(stModel.nextToken());

                if (thisPost >= postCount) {
                    // the part has no such pin; the node stays, a pin of this element may be on it
                    if (nodeOfThisPost != 0) {
                        cn = compNodeHash.get(nodeOfThisPost);
                        if (cn == null)
                            compNodeHash.put(nodeOfThisPost, cn = new CircuitNode());
                        openNodes.add(cn);
                    }
                    continue;
                }

                // node = 0 means ground
                if (nodeOfThisPost == 0) {
                    newce.setNode(thisPost, 0);
                    newce.setNodeVoltage(thisPost, 0);
                    thisPost++;
                    continue;
                }
                cnLink = new CircuitNodeLink();
                cnLink.num = thisPost;
                cnLink.elm = newce;
                if (!compNodeHash.containsKey(nodeOfThisPost)) {
                    cn = new CircuitNode();
                    cn.links.add(cnLink);
                    compNodeHash.put(nodeOfThisPost, cn);
                } else {
                    cn = compNodeHash.get(nodeOfThisPost);
                    cn.links.add(cnLink);
                }
                thisPost++;
            }
            for (; thisPost < postCount; thisPost++) {
                cnLink = new CircuitNodeLink();
                cnLink.num = thisPost;
                cnLink.elm = newce;
                cn = new CircuitNode();
                cn.links.add(cnLink);
                unlistedNodes.add(cn);
                openNodes.add(cn);
            }
        }

        // Flatten compNodeHash in to compNodeList
        numPosts = externalNodes.length;
        setupSharedPosts(externalNodes);
        for (int i = 0; i < externalNodes.length; i++) { // External Nodes First
            cn = compNodeHash.remove(externalNodes[i]);
            if (cn == null) {
                // no element is on the node: only pins joined by wires alone may be so
                if (externalNodes[i] == 0 || !isShared(i))
                    throw new IllegalArgumentException();
                cn = new CircuitNode();
            }
            compNodeList.add(cn);
        }
        for (Entry<Integer, CircuitNode> entry : compNodeHash.entrySet()) {
            int key = entry.getKey();
            compNodeList.add(compNodeHash.get(key));
        }
        compNodeList.addAll(unlistedNodes);

        // allocate more nodes for sub-elements' internal nodes
        for (int i = 0; i != compElmList.size(); i++) {
            CircuitElm ce = compElmList.get(i);
            int inodes = ce.getInternalNodeCount();
            for (int j = 0; j != inodes; j++) {
                cnLink = new CircuitNodeLink();
                cnLink.num = j + ce.getPostCount();
                cnLink.elm = ce;
                cn = new CircuitNode();
                cn.links.add(cnLink);
                compNodeList.add(cn);
            }
        }

        numNodes = compNodeList.size();
        nodes = new int[numNodes];

//	CirSim.console("Dumping compNodeList");
//	for (int i = 0; i < numNodes; i++) {
//	    CirSim.console("New node" + i + " Size of links:" + compNodeList.get(i).links.size());
//	}

        posts = new Point[numPosts];

        // Enumerate voltage sources
        for (int i = 0; i < compElmList.size(); i++) {
            int cnt = compElmList.get(i).getVoltageSourceCount();
            for (int j = 0; j < cnt; j++) {
                vsRecord = new VoltageSourceRecord();
                vsRecord.elm = compElmList.get(i);
                vsRecord.vsNumForElement = j;
                voltageSources.add(vsRecord);
            }
            // the solver joins the ends of wires and closed switches of a circuit, not of a subcircuit;
            // a switch has the source when open too: its position may come with the saved state
            CircuitElm ce = compElmList.get(i);
            if ((ce.isRemovableWire() || ce instanceof SwitchElm) && ce.getPostCount() == 2 && cnt == 0) {
                vsRecord = new VoltageSourceRecord();
                vsRecord.elm = compElmList.get(i);
                vsRecord.wire = true;
                voltageSources.add(vsRecord);
            }
        }
        for (int i = 0; i < numPosts; i++) {
            if (sharedPost[i] != i) {
                vsRecord = new VoltageSourceRecord();
                vsRecord.wire = true;
                vsRecord.post = i;
                voltageSources.add(vsRecord);
            }
        }
        forgetPinReach();

        // dump new circuits with escape()
        flags |= FLAG_ESCAPE;
    }

    /** Connects the parts anew: their models may give them other inner nodes or pins now. */
    void reconnectParts(int[] externalNodes) {
        connectParts(partNodes, externalNodes);
        allocNodes();
    }

    /** @return true when the parts were built from that node list */
    boolean hasPartsOf(String nodeList) {
        return nodeList.equals(partNodes);
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        SpiceSheet inner = spiceSheet(sheet.file);
        if (inner == null)
            return false;
        List<String> pins = new ArrayList<>();
        for (int i = 0; i < numPosts; i++)
            pins.add(getSpicePlace(i));
        return sheet.instance(getSpiceName(), inner, pins);
    }

    /** The node of a pin in the sheet of the parts. */
    String getSpicePlace(int post) {
        return "node " + innerNode(post);
    }

    /** @return a sheet of the parts with their nets, or null when they cannot be written */
    SpiceSheet spiceSheet(SpiceNetlist file) {
        if (compElmList.isEmpty() || getMisfitPart() != null)
            return null;
        Map<CircuitElm, String[]> places = new HashMap<>();
        List<String[]> partPlaces = new ArrayList<>();
        for (CircuitElm part : compElmList) {
            String[] at = new String[part.getPostCount()];
            Arrays.fill(at, "0"); // the posts without a link are on the ground
            places.put(part, at);
            partPlaces.add(at);
        }
        for (int n = 0; n < numNodes; n++)
            for (CircuitNodeLink link : compNodeList.get(n).links) {
                String[] at = places.get(link.elm);
                if (at != null && link.num < at.length)
                    at[link.num] = "node " + n;
            }
        SpiceSheet inner = new SpiceSheet(file, compElmList, partPlaces);
        inner.joinNets();
        return inner;
    }

    /** The name of the subcircuit in a SPICE netlist. */
    String getSpiceName() {
        return getJsonTypeName();
    }

    /** No parts, and {@code pins} pins with nothing on them. */
    void loadEmpty(int pins) {
        compElmList = new ArrayList<>();
        voltageSources = new ArrayList<>();
        compNodeList = new ArrayList<>();
        openNodes = new ArrayList<>();
        misfitPart = null;
        sharedPost = new int[pins];
        for (int i = 0; i < pins; i++) {
            compNodeList.add(new CircuitNode());
            sharedPost[i] = i;
        }
        numPosts = numNodes = pins;
        nodes = new int[pins];
        posts = new Point[pins];
        forgetPinReach();
    }

    /**
     * [SP_ELB_02_06] "Missing definition": a part that does not know its pins gets as many as the
     * definition around it connects.
     */
    void fitPins(int count) {
    }

    @Override
    public String getMissingSubcircuit() {
        for (CircuitElm ce : compElmList) {
            String name = ce.getMissingSubcircuit();
            if (name != null)
                return name;
        }
        return null;
    }

    @Override
    public String getBrokenSubcircuit() {
        for (CircuitElm ce : compElmList) {
            String name = ce.getBrokenSubcircuit();
            if (name != null)
                return name;
        }
        return null;
    }

    @Override
    public String getMisfitPart() {
        if (misfitPart != null)
            return misfitPart instanceof CustomCompositeElm ? ((CustomCompositeElm) misfitPart).modelName
                    : misfitPart.getJsonTypeName();
        for (CircuitElm ce : compElmList) {
            String name = ce.getMisfitPart();
            if (name != null)
                return name;
        }
        return null;
    }

    private void setupSharedPosts(int[] externalNodes) {
        sharedPost = new int[externalNodes.length];
        HashMap<Integer, Integer> firstPost = new HashMap<>();
        for (int i = 0; i < externalNodes.length; i++) {
            Integer first = firstPost.get(externalNodes[i]);
            if (first == null)
                firstPost.put(externalNodes[i], i);
            sharedPost[i] = first == null ? i : first;
        }
    }

    /** @return true when another post is on the same inner node */
    private boolean isShared(int post) {
        for (int i = 0; i < sharedPost.length; i++)
            if (i != post && sharedPost[i] == sharedPost[post])
                return true;
        return false;
    }

    /** @return the local node that carries the inner elements of local node n */
    private int innerNode(int n) {
        return n < sharedPost.length ? sharedPost[n] : n;
    }

    @Override
    public boolean hasWires() {
        for (int i = 0; i < sharedPost.length; i++)
            if (sharedPost[i] != i)
                return true;
        return false;
    }

    @Override
    public boolean isWireBetween(int n1, int n2) {
        return innerNode(n1) == innerNode(n2);
    }

    @Override
    public boolean isContact(int n1, int n2) {
        return n1 != n2 && sharedPost[n2] == n1;
    }

    @Override
    public boolean isIdealOutput(int n) {
        for (CircuitNodeLink link : compNodeList.get(innerNode(n)).links)
            if (link.num < link.elm.getPostCount() && link.elm.isIdealOutput(link.num))
                return true;
        return false;
    }

    public boolean nonLinear() {
        for (int i = 0; i < compElmList.size(); i++)
            if (compElmList.get(i).nonLinear())
                return true;
        return false;
    }

    public String dump() {
        return super.dump() + dumpElements();
    }

    public String dumpElements() {
        String dumpStr = "";
        for (int i = 0; i < compElmList.size(); i++) {
            String tstring = compElmList.get(i).dump();
            tstring = withoutPlace(tstring);
            dumpStr += " " + CustomLogicModel.escape(tstring);
        }
        return dumpStr;
    }

    @Override
    public String getUnknownReference(List<CircuitElm> siblings) {
        // the names of the parts are those of the subcircuit
        for (CircuitElm ce : compElmList) {
            String name = ce.getUnknownReference(compElmList);
            if (name != null)
                return name;
        }
        return null;
    }

    // dump subset of elements (some of them may not have any state, and/or may be very long, so we avoid dumping them for brevity)
    public String dumpWithMask(int mask) {
        String dumpStr = super.dump();
        return dumpStr + dumpElements(mask);
    }

    public String dumpElements(int mask) {
        String dumpStr = "";
        for (int i = 0; i < compElmList.size(); i++) {
            if ((mask & (1 << i)) == 0)
                continue;
            String tstring = compElmList.get(i).dump();
            tstring = withoutPlace(tstring);
            dumpStr += " " + CustomLogicModel.escape(tstring);
        }
        return dumpStr;
    }

    /** Where the ways inside lead from a pin. */
    private static class PinReach {
        boolean[] nodes; // by local node
        boolean modelGround; // node 0 of the model
        boolean ground; // node 0 or a grounded part
    }

    // by post; it depends on the parts alone, not on what is on the pins outside
    private PinReach[] pinReach;
    private PinReach[] directCurrentReach; // the ways of a direct current alone

    /** To be called when the parts are others. */
    private void forgetPinReach() {
        pinReach = directCurrentReach = null;
    }

    private PinReach getPinReach(int post) {
        if (pinReach == null)
            pinReach = findPinReach(false);
        return pinReach[post];
    }

    private PinReach getDirectCurrentReach(int post) {
        if (directCurrentReach == null)
            directCurrentReach = findPinReach(true);
        return directCurrentReach[post];
    }

    private PinReach[] findPinReach(boolean directCurrent) {
        // the local node of each post of the parts, -1 for the ground of the model
        HashMap<CircuitElm, int[]> partNodes = new HashMap<>();
        for (CircuitElm ce : compElmList) {
            int[] local = new int[ce.getConnectionNodeCount()];
            Arrays.fill(local, -1);
            partNodes.put(ce, local);
        }
        for (int n = 0; n < numNodes; n++)
            for (CircuitNodeLink link : compNodeList.get(n).links) {
                int[] local = partNodes.get(link.elm);
                if (link.num < local.length)
                    local[link.num] = n;
            }
        PinReach[] result = new PinReach[numPosts];
        for (int i = 0; i < numPosts; i++)
            result[i] = sharedPost[i] == i ? findPinReach(i, partNodes, directCurrent) : result[sharedPost[i]];
        return result;
    }

    private PinReach findPinReach(int post, HashMap<CircuitElm, int[]> partNodes, boolean directCurrent) {
        PinReach reach = new PinReach();
        reach.nodes = new boolean[numNodes];
        ArrayList<Integer> found = new ArrayList<>();
        reach.nodes[post] = true;
        found.add(post);
        for (int i = 0; i < found.size(); i++) {
            for (CircuitNodeLink link : compNodeList.get(found.get(i)).links) {
                if (directCurrent ? link.elm.leadsDirectCurrentToGround(link.num) : link.elm.hasGroundConnection(link.num))
                    reach.ground = true;
                int[] local = partNodes.get(link.elm);
                for (int k = 0; k < local.length; k++) {
                    if (k == link.num || (local[k] >= 0 && reach.nodes[local[k]])
                            || !(directCurrent ? link.elm.passesDirectCurrent(link.num, k) : link.elm.getConnection(link.num, k)))
                        continue;
                    if (local[k] < 0) {
                        reach.ground = reach.modelGround = true;
                        continue;
                    }
                    reach.nodes[local[k]] = true;
                    found.add(local[k]);
                }
            }
        }
        return reach;
    }

    // are n1 and n2 connected internally somehow?
    public boolean getConnection(int n1, int n2) {
        return isJoined(getPinReach(n1), getPinReach(n2), n2);
    }

    private boolean isJoined(PinReach reach, PinReach other, int n2) {
        // a way to ground joins a pin only to the pins that lead to ground too
        return reach.nodes[innerNode(n2)] || (reach.modelGround && other.modelGround);
    }

    @Override
    public boolean passesDirectCurrent(int a, int b) {
        return isJoined(getDirectCurrentReach(a), getDirectCurrentReach(b), b);
    }

    // is n1 connected to ground somehow?
    public boolean hasGroundConnection(int n1) {
        return getPinReach(n1).ground;
    }

    @Override
    public boolean leadsDirectCurrentToGround(int post) {
        return getDirectCurrentReach(post).ground;
    }

    public void reset() {
        for (int i = 0; i < compElmList.size(); i++)
            compElmList.get(i).reset();
    }

    public int getPostCount() {
        return numPosts;
    }

    public int getInternalNodeCount() {
        return numNodes - numPosts;
    }

    public Point getPost(int n) {
        return posts[n];
    }

    void setPost(int n, Point p) {
        posts[n] = p;
    }

    void setPost(int n, int x, int y) {
        posts[n].x = x;
        posts[n].y = y;
    }

    public double getPower() {
        double power;
        power = 0;
        for (int i = 0; i < compElmList.size(); i++)
            power += compElmList.get(i).getPower();
        return power;
    }

    public void stamp() {
        for (int i = 0; i < compElmList.size(); i++) {
            CircuitElm ce = compElmList.get(i);
            ce.setParentList(compElmList);
            ce.stamp();
        }
        for (VoltageSourceRecord vsr : voltageSources) {
            if (!vsr.wire)
                continue;
            if (vsr.elm != null) {
                // an open switch: a wire from ground to ground, which carries nothing
                boolean closed = vsr.elm.isRemovableWire();
                simulator().stampWire(closed ? vsr.elm.getNode(0) : 0, closed ? vsr.elm.getNode(1) : 0, vsr.vsNode);
            } else
                stampContact(nodes[sharedPost[vsr.post]], nodes[vsr.post], vsr.vsNode);
        }
        for (CircuitNode open : openNodes)
            stampOpenPin(nodes[compNodeList.indexOf(open)]);
    }

    public void startIteration() {
        for (int i = 0; i < compElmList.size(); i++)
            compElmList.get(i).startIteration();
    }

    public void doStep() {
        for (int i = 0; i < compElmList.size(); i++)
            compElmList.get(i).doStep();
    }

    @Override
    public void stepFailed() {
        for (int i = 0; i < compElmList.size(); i++)
            compElmList.get(i).stepFailed();
    }

    public void stepFinished() {
        for (int i = 0; i < compElmList.size(); i++)
            compElmList.get(i).stepFinished();
    }

    // called to set node p (local to this element) to equal n (global)
    public void setNode(int p, int n) {
        nodes[p] = n;
        ArrayList<CircuitNodeLink> cnLinks;
        super.setNode(p, n);
        cnLinks = compNodeList.get(p).links;

        // call setNode() for all elements that use that node
        for (int i = 0; i < cnLinks.size(); i++) {
            cnLinks.get(i).elm.setNode(cnLinks.get(i).num, n);
        }

    }

    public void setNodeVoltage(int n, double c) {
        ArrayList<CircuitNodeLink> cnLinks;
        super.setNodeVoltage(n, c);
        cnLinks = compNodeList.get(n).links;
        for (int i = 0; i < cnLinks.size(); i++) {
            cnLinks.get(i).elm.setNodeVoltage(cnLinks.get(i).num, c);
        }
        setNodeVoltageDirect(n, c);
    }

    public boolean canViewInScope() {
        return false;
    }

    public void delete() {
        for (int i = 0; i < compElmList.size(); i++)
            compElmList.get(i).delete();
        super.delete();
    }

    public int getVoltageSourceCount() {
        return voltageSources.size();
    }

    // Find the component with the nth voltage
    // and set the
    // appropriate source in that component
    public void setVoltageSource(int n, int v) {
        // voltSource(n) = v;
        VoltageSourceRecord vsr;
        vsr = voltageSources.get(n);
        if (!vsr.wire)
            vsr.elm.setVoltageSource(vsr.vsNumForElement, v);
        vsr.vsNode = v;
    }

    @Override
    public void setCurrent(int vsn, double c) {
        for (int i = 0; i < voltageSources.size(); i++)
            if (voltageSources.get(i).vsNode == vsn) {
                VoltageSourceRecord vsr = voltageSources.get(i);
                if (vsr.elm != null)
                    vsr.elm.setCurrent(vsn, c);
                else
                    vsr.current = c;
            }

    }

    public double getCurrentIntoNode(int n) {
        double c = 0;
        ArrayList<CircuitNodeLink> cnLinks;
        cnLinks = compNodeList.get(n).links;
        for (int i = 0; i < cnLinks.size(); i++) {
            c += cnLinks.get(i).elm.getCurrentIntoNode(cnLinks.get(i).num);
        }
        // the wire of a shared pin takes its current from the first pin on the node
        for (VoltageSourceRecord vsr : voltageSources) {
            if (vsr.elm == null && vsr.post == n)
                c += vsr.current;
            else if (vsr.elm == null && sharedPost[vsr.post] == n)
                c -= vsr.current;
        }
        return c;
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        // Save state of all sub-elements
        // One entry per sub-element (empty map when it has no state) so that restore can match
        // entries to compElmList by index.
        java.util.List<Object> subStates = new java.util.ArrayList<>();
        boolean anyState = false;
        for (CircuitElm elm : compElmList) {
            java.util.Map<String, Object> subState = elm.getJsonState();
            if (subState == null) {
                subState = new java.util.LinkedHashMap<>();
            }
            anyState |= !subState.isEmpty();
            subStates.add(subState);
        }
        if (anyState) {
            state.put("subElements", subStates);
        }
        return state;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        // Restore state of all sub-elements
        Object subObj = state.get("subElements");
        if (subObj instanceof java.util.List) {
            java.util.List<Object> subStates = (java.util.List<Object>) subObj;
            if (subStates.size() != compElmList.size()) {
                // Saved for a different model layout; keep the freshly reset sub-element state.
                return;
            }
            for (int i = 0; i < subStates.size(); i++) {
                Object subState = subStates.get(i);
                if (subState instanceof java.util.Map) {
                    compElmList.get(i).applyJsonState((java.util.Map<String, Object>) subState);
                }
            }
        }
    }

    // ==================== JSON: settings of the parts ====================

    /**
     * [SP_IOF_02_08] The settings of the parts that differ from those of {@code base}, one entry
     * per part in the order of the model (empty when the part is as in {@code base}).
     *
     * @param base the same element as an import builds it without these settings; it is changed
     * @return null when no part differs
     */
    public List<Object> getJsonParts(CompositeElm base) {
        if (base == null || base.compElmList.size() != compElmList.size())
            return null;
        List<Object> entries = new ArrayList<>();
        boolean differs = false;
        for (int i = 0; i < compElmList.size(); i++) {
            java.util.Map<String, Object> entry = partSettings(compElmList.get(i), base.compElmList.get(i));
            differs |= !entry.isEmpty();
            entries.add(entry);
        }
        return differs ? entries : null;
    }

    private java.util.Map<String, Object> partSettings(CircuitElm part, CircuitElm base) {
        java.util.Map<String, Object> entry = new java.util.LinkedHashMap<>();
        String type = part.getJsonTypeName();
        String modelType = base.getJsonTypeName();
        // the waveform of a source and the polarity of a transistor are in the type alone
        CircuitElm typed = type.equals(modelType) ? null : createPartOfType(type);
        if (typed != null) {
            base = typed;
            entry.put("model_type", modelType);
        }
        java.util.Map<String, Object> props = part.getJsonProperties();
        java.util.Map<String, Object> baseProps = base.getJsonProperties();
        java.util.Map<String, Object> changed = new java.util.LinkedHashMap<>();
        for (Entry<String, Object> p : props.entrySet())
            if (!sameJsonValue(p.getValue(), baseProps.get(p.getKey())))
                changed.put(p.getKey(), p.getValue());
        for (String key : baseProps.keySet())
            if (!props.containsKey(key))
                changed.put(key, part.getJsonConditionalProperties().get(key)); // null: the key is absent
        changed.keySet().removeAll(part.getJsonReadOnlyProperties());

        if (part.getJsonFlags() != base.getJsonFlags())
            entry.put("_flags", part.getJsonFlags());
        if (!changed.isEmpty())
            entry.put("properties", changed);
        if (part instanceof CompositeElm && base instanceof CompositeElm) {
            // the parts of a part are compared after its own settings, as an import applies them
            if (!entry.isEmpty())
                applyPartSettings(base, entry);
            List<Object> inner = ((CompositeElm) part).getJsonParts((CompositeElm) base);
            if (inner != null)
                entry.put("parts", inner);
        }
        if (!entry.isEmpty())
            entry.put("type", typed != null ? type : modelType);
        return entry;
    }

    /** @return a part of a JSON type as an import creates it, or null when there is no such type */
    private CircuitElm createPartOfType(String type) {
        LastUsedValues chosen = LastUsedValues.resetToInitial();
        try {
            return CircuitElementFactory.createDefault(type, circuitDocument, 0, 0);
        } finally {
            chosen.restore();
        }
    }

    private static boolean sameJsonValue(Object a, Object b) {
        if (a instanceof Object[] && b instanceof Object[])
            return Arrays.deepEquals((Object[]) a, (Object[]) b);
        if (a instanceof double[] && b instanceof double[])
            return Arrays.equals((double[]) a, (double[]) b);
        return a == null ? b == null : a.equals(b);
    }

    /** [SP_IOF_02_08] Applies the entries of {@link #getJsonParts}; those of another model are left out. */
    public void applyJsonParts(List<?> entries) {
        if (entries.size() != compElmList.size())
            return;
        boolean changed = false;
        for (int i = 0; i < entries.size(); i++) {
            CircuitElm part = compElmList.get(i);
            if (!(entries.get(i) instanceof java.util.Map))
                continue;
            java.util.Map<?, ?> entry = (java.util.Map<?, ?>) entries.get(i);
            Object modelType = entry.containsKey("model_type") ? entry.get("model_type") : entry.get("type");
            if (entry.isEmpty() || !part.getJsonTypeName().equals(modelType))
                continue;
            CircuitElm typed = part;
            if (entry.containsKey("model_type")) {
                typed = entry.get("type") instanceof String ? createPartOfType((String) entry.get("type")) : null;
                // a text line keeps no class of a part: only one that the model's class reads back
                if (typed == null || typed.getDumpType() != part.getDumpType()
                        || typed.getPostCount() != part.getPostCount())
                    continue;
            }
            String before = part.dump();
            int posts = part.getPostCount();
            applyPartSettings(typed, entry);
            if (typed instanceof CompositeElm)
                ((CompositeElm) typed).fitPins(posts);
            // the model says what is on each pin: a part with another number of them stays as it was
            if (typed.getPostCount() != posts)
                typed = restorePart(part, before, posts);
            compElmList.set(i, typed);
            changed = true;
        }
        if (changed) {
            connectParts(partNodes, pinNodes);
            allocNodes();
        }
    }

    private CircuitElm restorePart(CircuitElm part, String dump, int posts) {
        StringTokenizer st = new StringTokenizer(dump, " ");
        for (int i = 0; i < 5; i++)
            st.nextToken(); // the type and the ends
        int flags = parseInt(st.nextToken());
        CircuitElm restored = createPart(part.getDumpType(), flags, st);
        if (restored instanceof CompositeElm)
            ((CompositeElm) restored).fitPins(posts);
        return restored;
    }

    private static void applyPartSettings(CircuitElm part, java.util.Map<?, ?> entry) {
        java.util.Map<String, Object> props = part.getJsonProperties();
        if (entry.get("_flags") instanceof Number)
            part.applyJsonFlags(((Number) entry.get("_flags")).intValue());
        if (entry.get("properties") instanceof java.util.Map) {
            for (Entry<?, ?> p : ((java.util.Map<?, ?>) entry.get("properties")).entrySet()) {
                if (p.getValue() == null)
                    props.remove(p.getKey());
                else
                    props.put((String) p.getKey(), p.getValue());
            }
            // together with the unchanged ones: an element may take an absent key for its default
            part.applyJsonProperties(props);
        }
        part.allocNodes();
        if (part instanceof CompositeElm && entry.get("parts") instanceof List)
            ((CompositeElm) part).applyJsonParts((List<?>) entry.get("parts"));
    }

    /** [SP_ELB_02_09] @return the voltage of a logic 1 of the parts, 0 when they have different ones, NaN when none has one */
    @Override
    double getLogicVoltage() {
        double shared = Double.NaN;
        if (compElmList == null) // a definition that is missing or cannot be built
            return shared;
        for (CircuitElm part : compElmList) {
            double voltage = part.getLogicVoltage();
            if (Double.isNaN(voltage))
                continue;
            if (!Double.isNaN(shared) && shared != voltage)
                return 0;
            shared = voltage;
        }
        return shared;
    }

    @Override
    void setLogicVoltage(double voltage) {
        for (CircuitElm part : compElmList)
            part.setLogicVoltage(voltage);
    }

    /** The elements inside, in the order of the model. */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public List<CircuitElm> getParts() {
        return java.util.Collections.unmodifiableList(compElmList);
    }

}
