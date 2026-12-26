package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.GroundElm;
import com.lushprojects.circuitjs1.client.element.LabeledNodeElm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * [SP_EDI_02_14] The wires, labels and grounds on the sheet of a subcircuit. The solver knows the
 * parts alone; this class finds from their pins what the elements between them have: the voltage of
 * the net, and the current by Kirchhoff's law.
 */
class SheetWiring {

    /** A pin of a part at a point of the sheet. */
    private static final class Pin {
        final CircuitElm part;
        final int post;
        final int point;

        Pin(CircuitElm part, int post, int point) {
            this.part = part;
            this.post = post;
            this.point = point;
        }
    }

    /** A wire, and the end of it that is farther from where its wires lead. */
    private static final class Branch {
        final CircuitElm wire;
        final int from, to;
        final boolean forward;

        Branch(CircuitElm wire, int from, int to, boolean forward) {
            this.wire = wire;
            this.from = from;
            this.to = to;
            this.forward = forward;
        }
    }

    private final Map<Point, Integer> points = new HashMap<>();
    private final List<Integer> pinsAt = new ArrayList<>();
    private final List<Pin> pins = new ArrayList<>();
    /** The elements between the parts that have pins, each with the pin its net has the voltage from, or null. */
    private final List<CircuitElm> others = new ArrayList<>();
    private final List<Pin> sources = new ArrayList<>();
    /** The ends of the wires first, so that a branch comes after all that lead into it. */
    private final List<Branch> branches = new ArrayList<>();
    /** The label or ground that takes the current of the wires that lead to it, and its point. */
    private final Map<CircuitElm, Integer> exits = new HashMap<>();

    /** @param parts the elements of the sheet that the solver knows */
    SheetWiring(List<CircuitElm> sheet, Set<CircuitElm> parts) {
        List<CircuitElm> ends = new ArrayList<>(); // labels and grounds
        List<CircuitElm> wires = new ArrayList<>();
        for (CircuitElm ce : sheet) {
            boolean end = ce instanceof LabeledNodeElm || ce instanceof GroundElm;
            for (int i = 0; i < ce.getPostCount(); i++) {
                int point = pointOf(ce.getPost(i));
                pinsAt.set(point, pinsAt.get(point) + 1);
                if (parts.contains(ce) && !end) {
                    pins.add(new Pin(ce, i, point));
                }
            }
            if (end) {
                ends.add(ce);
            } else if (!parts.contains(ce) && ce.getPostCount() == 2) {
                wires.add(ce);
            }
            if (!parts.contains(ce) && ce.getPostCount() > 0) {
                others.add(ce);
            }
        }
        findNets(wires, ends);
        findBranches(wires, ends, parts);
    }

    private int pointOf(Point p) {
        Integer known = points.get(p);
        if (known == null) {
            points.put(new Point(p), known = points.size());
            pinsAt.add(0);
        }
        return known;
    }

    private void findNets(List<CircuitElm> wires, List<CircuitElm> ends) {
        int[] net = new int[points.size()];
        for (int i = 0; i < net.length; i++) {
            net[i] = i;
        }
        for (CircuitElm wire : wires) {
            join(net, pointOf(wire.getPost(0)), pointOf(wire.getPost(1)));
        }
        Map<String, Integer> named = new HashMap<>();
        Set<Integer> grounds = new HashSet<>();
        for (CircuitElm end : ends) {
            int point = pointOf(end.getPost(0));
            if (end instanceof LabeledNodeElm) {
                Integer first = named.get(((LabeledNodeElm) end).text);
                if (first == null) {
                    named.put(((LabeledNodeElm) end).text, point);
                } else {
                    join(net, first, point);
                }
            }
        }
        for (CircuitElm end : ends) {
            if (end instanceof GroundElm) {
                grounds.add(root(net, pointOf(end.getPost(0))));
            }
        }
        Map<Integer, Pin> known = new HashMap<>();
        for (Pin pin : pins) {
            known.put(root(net, pin.point), pin);
        }
        for (CircuitElm other : others) {
            int r = root(net, pointOf(other.getPost(0)));
            sources.add(grounds.contains(r) ? null : known.get(r));
        }
    }

    private static int root(int[] net, int i) {
        while (net[i] != i) {
            i = net[i] = net[net[i]];
        }
        return i;
    }

    private static void join(int[] net, int a, int b) {
        net[root(net, a)] = root(net, b);
    }

    /** A tree of the wires that hang together, from a label or a ground when they have one. A wire that closes a ring carries nothing. */
    private void findBranches(List<CircuitElm> wires, List<CircuitElm> ends, Set<CircuitElm> parts) {
        List<List<CircuitElm>> wiresAt = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            wiresAt.add(new ArrayList<>());
        }
        for (CircuitElm wire : wires) {
            wiresAt.get(pointOf(wire.getPost(0))).add(wire);
            wiresAt.get(pointOf(wire.getPost(1))).add(wire);
        }
        boolean[] reached = new boolean[points.size()];
        List<Branch> outward = new ArrayList<>();
        for (CircuitElm end : ends) {
            int start = pointOf(end.getPost(0));
            if (!reached[start]) {
                if (!parts.contains(end)) { // a label that is a part has its current from the solver
                    exits.put(end, start);
                }
                follow(start, wiresAt, reached, outward);
            }
        }
        for (int i = 0; i < reached.length; i++) {
            if (!reached[i]) {
                follow(i, wiresAt, reached, outward);
            }
        }
        for (int i = outward.size() - 1; i >= 0; i--) {
            branches.add(outward.get(i));
        }
    }

    private void follow(int start, List<List<CircuitElm>> wiresAt, boolean[] reached, List<Branch> outward) {
        List<Integer> open = new ArrayList<>();
        open.add(start);
        reached[start] = true;
        for (int i = 0; i < open.size(); i++) {
            int near = open.get(i);
            for (CircuitElm wire : wiresAt.get(near)) {
                int a = pointOf(wire.getPost(0)), b = pointOf(wire.getPost(1));
                int far = a == near ? b : a;
                if (!reached[far]) {
                    reached[far] = true;
                    open.add(far);
                    outward.add(new Branch(wire, far, near, a == far));
                }
            }
        }
    }

    /** Takes the voltages and currents of the parts as they are now. */
    void update() {
        for (int i = 0; i < others.size(); i++) {
            Pin pin = sources.get(i);
            double v = pin == null ? 0 : pin.part.getPostVoltage(pin.post);
            CircuitElm other = others.get(i);
            for (int j = 0; j < other.getPostCount(); j++) {
                other.setNodeVoltage(j, v);
            }
            other.setCurrent(-1, 0);
        }
        double[] into = new double[points.size()];
        for (Pin pin : pins) {
            into[pin.point] += pin.part.getCurrentIntoNode(pin.post);
        }
        for (Branch b : branches) {
            b.wire.setCurrent(-1, b.forward ? into[b.from] : -into[b.from]);
            into[b.to] += into[b.from];
        }
        for (Map.Entry<CircuitElm, Integer> exit : exits.entrySet()) {
            exit.getKey().setCurrent(-1, into[exit.getValue()]);
        }
    }

    /** @return what a scope plots of a wire or a label: the pin its voltage comes from; null without one */
    SubcircuitView.Source getSource(CircuitElm other) {
        int i = others.indexOf(other);
        Pin pin = i < 0 ? null : sources.get(i);
        return pin == null ? null : new SubcircuitView.Source(pin.part, Scope.VAL_PIN + pin.post);
    }

    /** @return the points that are drawn as joints: where not just two pins meet */
    List<Point> getJoints() {
        List<Point> joints = new ArrayList<>();
        for (Map.Entry<Point, Integer> p : points.entrySet()) {
            if (pinsAt.get(p.getValue()) != 2) {
                joints.add(p.getKey());
            }
        }
        return joints;
    }
}
