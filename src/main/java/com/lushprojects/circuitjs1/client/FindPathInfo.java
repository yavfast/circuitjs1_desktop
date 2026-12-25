package com.lushprojects.circuitjs1.client;

import static com.lushprojects.circuitjs1.client.CirSim.console;

import com.lushprojects.circuitjs1.client.element.CapacitorElm;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.ControlledCurrentElm;
import com.lushprojects.circuitjs1.client.element.ControlledVoltageElm;
import com.lushprojects.circuitjs1.client.element.CurrentElm;
import com.lushprojects.circuitjs1.client.element.GroundElm;
import com.lushprojects.circuitjs1.client.element.InductorElm;
import com.lushprojects.circuitjs1.client.element.VCCSElm;
import com.lushprojects.circuitjs1.client.element.VoltageElm;

public class FindPathInfo {
    static final int INDUCT = 1;
    static final int VOLTAGE = 2;
    static final int SHORT = 3;
    static final int CAP_V = 4;

    private static final String SOURCE_LOOP = "Voltage source/wire loop with no resistance!";
    private static final String GROUND_PATH = "Path to ground with no resistance!";
    private static final String OUTPUTS_JOINED = "Outputs or voltage sources joined with no resistance!";

    /** @return true for a message of the validation that names the element to mend */
    static boolean isWiringFault(String messageKey) {
        return SOURCE_LOOP.equals(messageKey) || GROUND_PATH.equals(messageKey) || OUTPUTS_JOINED.equals(messageKey);
    }

    CircuitSimulator simulator;
    // node -> the last search that visited it: every output of a circuit makes a search
    private static int[] visited = new int[0];
    private static int searches;
    private final int search = ++searches;
    int dest;
    CircuitElm firstElm;
    int type;
    // the contact of firstElm under test (SHORT): its other contacts may be part of the loop
    int contactPost1 = -1, contactPost2 = -1;
    // the output of firstElm under test (VOLTAGE): another one may be joined to it
    int outputPost = -1;
    // the path to ground went through the output of another element, not through a ground
    boolean throughOutput;

    // State object to help find loops in circuit subject to various conditions (depending on type_)
    // elm_ = source and destination element.  dest_ = destination node.
    FindPathInfo(CircuitSimulator simulator, int type_, CircuitElm elm_, int dest_) {
        this.simulator = simulator;
        dest = dest_;
        type = type_;
        firstElm = elm_;
        if (visited.length < simulator.nodeList.size()) {
            visited = new int[simulator.nodeList.size() * 2];
        }
    }

    // look through circuit for loop starting at node n1 of firstElm, for a path back to
    // dest node of firstElm
    boolean findPath(int n1) {
        if (n1 == dest) {
            return true;
        }

        // depth first search, don't need to revisit already visited nodes!
        if (visited[n1] == search) {
            return false;
        }

        visited[n1] = search;
        CircuitNode cn = simulator.getCircuitNode(n1);
        if (cn == null) {
            return false;
        }
        for (CircuitNodeLink cnl: cn.links) {
            CircuitElm ce = cnl.elm;
            if (checkElm(n1, ce)) {
                return true;
            }
        }
        if (n1 == 0) {
            for (CircuitElm elm: simulator.nodesWithGroundConnection) {
                if (checkElm(0, elm)) {
                    return true;
                }
            }
        }
        return false;
    }

    // the voltage between the posts is given
    private static boolean isVoltageSource(CircuitElm ce) {
        return (ce instanceof VoltageElm && ((VoltageElm) ce).isIdealSource()) || ce instanceof ControlledVoltageElm;
    }

    boolean checkElm(int n1, CircuitElm ce) {
        if (ce == firstElm) {
            return (contactPost1 >= 0 && checkOtherContacts(n1, ce)) || (outputPost >= 0 && checkIdealOutputs(n1, ce));
        }
        if ((type == VOLTAGE || type == CAP_V) && checkIdealOutputs(n1, ce)) {
            return true;
        }
        if (type == INDUCT) {
            // inductors need a path free of current sources; one with a voltage limit takes the current of an inductor
            if (ce instanceof CurrentElm && !(firstElm instanceof InductorElm && ((CurrentElm) ce).isVoltageLimited())) {
                return false;
            }
        }
        if (type == VOLTAGE) {
            // when checking for voltage loops, we only care about voltage sources/wires/ground
            if (!(ce.hasWires() || isVoltageSource(ce) || ce instanceof GroundElm)) {
                return false;
            }
        }
        // when checking for shorts, just check wires
        if (type == SHORT && !ce.hasWires()) {
            return false;
        }
        if (type == CAP_V) {
            // checking for capacitor/voltage source loops
            if (!(ce.hasWires() || ce.isIdealCapacitor() || isVoltageSource(ce))) {
                return false;
            }
        }
        if (type != INDUCT && ce.hasWires() && !ce.isWireEquivalent()) {
            // only some posts are joined by a wire (pins of a subcircuit on one inner node);
            // its other connections have resistance
            for (int j = 0; j < ce.getConnectionNodeCount(); j++) {
                for (int k = 0; ce.getConnectionNode(j) == n1 && k != ce.getConnectionNodeCount(); k++) {
                    if (j != k && ce.isWireBetween(j, k) && findPath(ce.getConnectionNode(k))) {
                        return true;
                    }
                }
            }
            return false;
        }
        if (n1 == 0) {
            // look for posts which have a ground connection;
            // our path can go through ground
            for (int j = 0; j != ce.getConnectionNodeCount(); j++) {
                if (ce.hasGroundConnection(j) && findPath(ce.getConnectionNode(j))) {
                    return true;
                }
            }
        }
        for (int j = 0; j < ce.getConnectionNodeCount(); j++) {
            if (ce.getConnectionNode(j) == n1) {
                if (ce.hasGroundConnection(j) && findPath(0)) {
                    return true;
                }
                if (type == INDUCT && ce instanceof InductorElm) {
                    // inductors can use paths with other inductors of matching current
                    double c = ce.getCurrent();
                    if (j == 0) {
                        c = -c;
                    }
                    if (Math.abs(c - firstElm.getCurrent()) > 1e-10) {
                        continue;
                    }
                }
                int k;
                for (k = 0; k != ce.getConnectionNodeCount(); k++) {
                    if (j == k) {
                        continue;
                    }
                    if (ce.getConnection(j, k) && findPath(ce.getConnectionNode(k))) {
                        //System.out.println("got findpath " + n1);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // rails, logic inputs and the outputs of gates, chips and op-amps are voltage sources to ground
    private boolean checkIdealOutputs(int n1, CircuitElm ce) {
        for (int j = 0; j < ce.getPostCount(); j++) {
            // several pins of a subcircuit may lead out of the one output under test
            if (!ce.isIdealOutput(j) || (ce == firstElm && (j == outputPost || ce.isWireBetween(j, outputPost)))) {
                continue;
            }
            if (n1 == 0 && findPath(ce.getNode(j))) {
                return true;
            }
            if (ce.getNode(j) == n1 && findPath(0)) {
                throughOutput = true;
                return true;
            }
        }
        return false;
    }

    // the poles of a switch may be wired in parallel
    private boolean checkOtherContacts(int n1, CircuitElm ce) {
        for (int j = 0; j < ce.getPostCount(); j++) {
            for (int k = j + 1; k < ce.getPostCount(); k++) {
                if ((j == contactPost1 && k == contactPost2) || !ce.isContact(j, k)) {
                    continue;
                }
                if ((ce.getNode(j) == n1 && findPath(ce.getNode(k)))
                        || (ce.getNode(k) == n1 && findPath(ce.getNode(j)))) {
                    return true;
                }
            }
        }
        return false;
    }

    // does a contact of ce close a loop made of wires and contacts only?
    private static boolean isInWireLoop(CircuitSimulator simulator, CircuitElm ce) {
        for (int j = 0; j < ce.getPostCount(); j++) {
            for (int k = j + 1; k < ce.getPostCount(); k++) {
                if (!ce.isContact(j, k)) {
                    continue;
                }
                FindPathInfo fpi = new FindPathInfo(simulator, FindPathInfo.SHORT, ce, ce.getNode(k));
                fpi.contactPost1 = j;
                fpi.contactPost2 = k;
                if (fpi.findPath(ce.getNode(j))) {
                    return true;
                }
            }
        }
        return false;
    }

    // is there a way from one post of ce to the other? A search that starts at ground looks at every
    // rail and output of the circuit, so it starts at the other end.
    private static boolean hasLoop(CircuitSimulator simulator, int type, CircuitElm ce) {
        int start = ce.getNode(0) == 0 ? 1 : 0;
        return new FindPathInfo(simulator, type, ce, ce.getNode(1 - start)).findPath(ce.getNode(start));
    }

    // Under recovery the simulation goes on with stabilizers, and the culprit is named.
    private static boolean reportFault(CircuitSimulator simulator, String message, CircuitElm ce) {
        if (simulator.nonConvergenceRecoveryEnabled) {
            simulator.warn(message, ce);
            simulator.singularStabilizersActive = true;
            return true;
        }
        simulator.stop(message, ce);
        return false;
    }

    /**
     * [SP_NET_02_04] Validates and repairs one element.
     *
     * @return false when the circuit has to be analysed again, or the simulation was stopped
     */
    public static boolean validateElement(CircuitSimulator simulator, CircuitElm ce) {
        // look for inductors with no current path
        if (ce instanceof InductorElm) {
            FindPathInfo fpi = new FindPathInfo(simulator, FindPathInfo.INDUCT, ce, ce.getNode(1));
            if (!fpi.findPath(ce.getNode(0))) {
                ce.reset();
            }
        }

        // look for current sources with no current path
        if (ce instanceof CurrentElm) {
            CurrentElm cur = (CurrentElm) ce;
            FindPathInfo fpi = new FindPathInfo(simulator, FindPathInfo.INDUCT, ce, ce.getNode(1));
            cur.setBroken(!fpi.findPath(ce.getNode(0)));
        }

        if (ce instanceof ControlledCurrentElm) {
            FindPathInfo fpi = new FindPathInfo(simulator, FindPathInfo.INDUCT, ce, ce.getNode(1));
            ((ControlledCurrentElm) ce).setBroken(!fpi.findPath(ce.getNode(0)));
        }

        if (ce instanceof VCCSElm) {
            VCCSElm cur = (VCCSElm) ce;
            FindPathInfo fpi = new FindPathInfo(simulator, FindPathInfo.INDUCT, ce, cur.getOutputNode(0));
            cur.broken = cur.hasCurrentOutput() && !fpi.findPath(cur.getOutputNode(1));
        }

        // look for voltage source or wire loops.  we do this for voltage sources
        if (ce.getPostCount() == 2) {
            if (isVoltageSource(ce)) {
                if (hasLoop(simulator, FindPathInfo.VOLTAGE, ce)) {
                    return reportFault(simulator, SOURCE_LOOP, ce);
                }
            }
        }

        // look for a path from a rail, a logic input or an output to ground or to another of them
        for (int j = 0; j < ce.getPostCount(); j++) {
            if (!ce.isIdealOutput(j)) {
                continue;
            }
            FindPathInfo fpi = new FindPathInfo(simulator, FindPathInfo.VOLTAGE, ce, 0);
            fpi.outputPost = j;
            if (fpi.findPath(ce.getNode(j))) {
                return reportFault(simulator, fpi.throughOutput ? OUTPUTS_JOINED : GROUND_PATH, ce);
            }
        }

        // contacts in a loop share the current by a small resistance: without it the matrix is
        // singular, though nothing is wrong with the circuit
        ce.setInWireLoop(ce.hasWires() && !ce.isRemovableWire() && isInWireLoop(simulator, ce));

        // look for shorted caps, or caps w/ voltage but no R
        if (ce instanceof CapacitorElm) {
            CapacitorElm cap = (CapacitorElm) ce;
            if (hasLoop(simulator, FindPathInfo.SHORT, ce)) {
                // the charge is gone within a step; a longer discharge is simulated
                if (cap.getSeriesResistance() * cap.getCapacitance() < simulator.maxTimeStep) {
                    console(ce + " shorted");
                    cap.shorted();
                }
            } else if (cap.isIdealCapacitor() && hasLoop(simulator, FindPathInfo.CAP_V, ce)) {
                // loop of ideal capacitors; set a small series resistance to avoid
                // oscillation in case one of them has voltage on it
                cap.setSeriesResistance(.1);

                // return false to re-stamp the circuit. A capacitor with resistance must not come
                // here: asking for another analysis on its behalf would never end.
                return false;
            }
        }

        return true;
    }
}
