package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitElmCreator;
import com.lushprojects.circuitjs1.client.CircuitNode;
import com.lushprojects.circuitjs1.client.CircuitNodeLink;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.IntPair;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map.Entry;
import java.util.Vector;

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

    public void loadComposite(StringTokenizer stIn, String model, int[] externalNodes) {
        HashMap<Integer, CircuitNode> compNodeHash = new HashMap<>();
        StringTokenizer modelLinet = new StringTokenizer(model, "\r");
        CircuitNode cn;
        CircuitNodeLink cnLink;
        VoltageSourceRecord vsRecord;

        compElmList = new ArrayList<>();
        compNodeList = new ArrayList<>();
        voltageSources = new ArrayList<>();

        // Build compElmList and compNodeHash from input string

        while (modelLinet.hasMoreTokens()) {
            String line = modelLinet.nextToken();
            StringTokenizer stModel = new StringTokenizer(line, " +\t\n\r\f");
            String ceType = stModel.nextToken();
            CircuitElm newce = constructPart(ceType);
            if (stIn != null) {
                int tint = newce.getDumpType();
                String dumpedCe = stIn.nextToken();
                if (useEscape())
                    dumpedCe = CustomLogicModel.unescape(dumpedCe);
                StringTokenizer stCe = new StringTokenizer(dumpedCe, useEscape() ? " " : "_");
                int flags = parseInt(stCe.nextToken());
                newce = CircuitElmCreator.createCe(circuitDocument, tint, 0, 0, 0, 0, flags, stCe);
            }
            if (newce instanceof GroundElm)
                ((GroundElm) newce).setOldStyle();
            compElmList.add(newce);

            int thisPost = 0;
            while (stModel.hasMoreTokens()) {
                int nodeOfThisPost = parseInt(stModel.nextToken());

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
        connectionMap = null;
        groundConnectionMap = null;

        // dump new circuits with escape()
        flags |= FLAG_ESCAPE;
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
            tstring = tstring.replaceFirst("[A-Za-z0-9]+ 0 0 0 0 ", ""); // remove unused tint x1 y1 x2 y2 coords for internal components
            dumpStr += " " + CustomLogicModel.escape(tstring);
        }
        return dumpStr;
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
            tstring = tstring.replaceFirst("[A-Za-z0-9]+ 0 0 0 0 ", ""); // remove unused tint x1 y1 x2 y2 coords for internal components
            dumpStr += " " + CustomLogicModel.escape(tstring);
        }
        return dumpStr;
    }

    // are n1 and n2 connected internally somehow?
    public boolean getConnectionSlow(int n1, int n2) {
        ArrayList<Integer> connectedNodes = new ArrayList<>();

        // keep list of nodes connected to n1
        connectedNodes.add(innerNode(n1));
        n2 = innerNode(n2);
        int i;
        for (i = 0; i < connectedNodes.size(); i++) {
            // next node in list
            int n = connectedNodes.get(i);
            if (n == n2)
                return true;

            // find all elements connected to n
            ArrayList<CircuitNodeLink> cnLinks = compNodeList.get(n).links;
            for (int j = 0; j < cnLinks.size(); j++) {
                CircuitNodeLink link = cnLinks.get(j);
                CircuitElm lelm = link.elm;
                // loop through all other nodes this element has
                for (int k = 0; k != lelm.getConnectionNodeCount(); k++)
                    // are they connected?
                    if (k != link.num && lelm.getConnection(link.num, k)) {
                        int kn = lelm.getConnectionNode(k);
                        if (kn == 0)
                            return true;
                        int m;
                        // find local node number (kn is global) and add it to list
                        for (m = 0; m != nodes.length; m++)
                            if (nodes[m] == kn && !connectedNodes.contains(innerNode(m)))
                                connectedNodes.add(innerNode(m));
                    }
            }
        }
        return false;
    }

    HashMap<IntPair, Boolean> connectionMap;
    HashMap<Integer, Boolean> groundConnectionMap;

    public boolean getConnection(int n1, int n2) {
        if (connectionMap == null)
            connectionMap = new HashMap<IntPair, Boolean>();
        IntPair key = new IntPair(n1, n2);
        Boolean result = connectionMap.get(key);
        if (result != null)
            return result;
        result = getConnectionSlow(n1, n2);
        connectionMap.put(key, result);
        return result;
    }

    // is n1 connected to ground somehow?
    public boolean hasGroundConnection(int n1) {
        if (groundConnectionMap == null)
            groundConnectionMap = new HashMap<Integer, Boolean>();
        Integer key = n1;
        Boolean result = groundConnectionMap.get(key);
        if (result != null)
            return result;
        result = hasGroundConnectionSlow(n1);
        groundConnectionMap.put(key, result);
        return result;
    }

    public boolean hasGroundConnectionSlow(int n1) {
        Vector<Integer> connectedNodes = new Vector<Integer>();

        // keep list of nodes connected to n1
        connectedNodes.add(innerNode(n1));
        int i;
        for (i = 0; i < connectedNodes.size(); i++) {
            // next node in list
            int n = connectedNodes.get(i);
            // find all elements connected to n
            ArrayList<CircuitNodeLink> cnLinks = compNodeList.get(n).links;
            for (int j = 0; j < cnLinks.size(); j++) {
                CircuitNodeLink link = cnLinks.get(j);
                CircuitElm lelm = link.elm;
                if (lelm.hasGroundConnection(link.num))
                    return true;
                // loop through all other nodes this element has
                for (int k = 0; k != lelm.getConnectionNodeCount(); k++)
                    // are they connected?
                    if (k != link.num && lelm.getConnection(link.num, k)) {
                        int kn = lelm.getConnectionNode(k);
                        int m;
                        // find local node number (kn is global) and add it to list
                        for (m = 0; m != nodes.length; m++)
                            if (nodes[m] == kn && !connectedNodes.contains(innerNode(m)))
                                connectedNodes.add(innerNode(m));
                    }
            }
        }
        return false;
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
    }

    public void startIteration() {
        for (int i = 0; i < compElmList.size(); i++)
            compElmList.get(i).startIteration();
    }

    public void doStep() {
        for (int i = 0; i < compElmList.size(); i++)
            compElmList.get(i).doStep();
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

}
