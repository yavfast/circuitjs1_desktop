package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.ElmGeometry;
import com.lushprojects.circuitjs1.client.element.GraphicElm;
import com.lushprojects.circuitjs1.client.element.GroundElm;
import com.lushprojects.circuitjs1.client.element.ProbeElm;
import com.lushprojects.circuitjs1.client.element.WireElm;

/**
 * [SP_EDI_02_13] Joins what one mouse gesture laid onto each other: a wire is split where a pin came
 * onto it, a lead is shortened and goes on as a wire. What lay so before the gesture stays as it is.
 */
public final class WireJoiner {

    /** A pin of an element. */
    private static final class Pin {
        final CircuitElm elm;
        final int post;
        final Point place;

        Pin(CircuitElm elm, int post, Point place) {
            this.elm = elm;
            this.post = post;
            this.place = place;
        }
    }

    /** Pins by row and by column: the drawings are upright, and a large one has thousands of pins. */
    private static final class PinIndex {
        private final Map<Integer, List<Pin>> rows = new HashMap<>();
        private final Map<Integer, List<Pin>> columns = new HashMap<>();
        private final List<Pin> all = new ArrayList<>();

        void add(Pin pin) {
            all.add(pin);
            add(rows, pin.place.y, pin);
            add(columns, pin.place.x, pin);
        }

        private static void add(Map<Integer, List<Pin>> lines, int line, Pin pin) {
            List<Pin> pins = lines.get(line);
            if (pins == null) {
                pins = new ArrayList<>();
                lines.put(line, pins);
            }
            pins.add(pin);
        }

        /** @return the pins between a and b */
        List<Pin> between(Point a, Point b) {
            List<Pin> line = a.y == b.y ? rows.get(a.y) : a.x == b.x ? columns.get(a.x) : all;
            List<Pin> result = new ArrayList<>();
            if (line != null) {
                for (Pin pin : line) {
                    if (isInside(a, b, pin.place)) {
                        result.add(pin);
                    }
                }
            }
            return result;
        }
    }

    /** The pins before the gesture. */
    private final Map<CircuitElm, List<Point>> before = new HashMap<>();
    /** The elements the gesture moved or added. */
    private final Set<CircuitElm> changed = new LinkedHashSet<>();
    /** From pin to pin of the parts that come into a line of several wires. */
    private final List<Point[]> gaps = new ArrayList<>();
    /** The wires that lie wholly in a gap. */
    private final Set<WireElm> removed = new LinkedHashSet<>();
    /** The elements with two pins at a place; one that has left it may still be listed. */
    private final Map<Point, List<CircuitElm>> twoPins = new HashMap<>();
    private List<CircuitElm> elms;

    WireJoiner(List<CircuitElm> elms) {
        for (CircuitElm elm : elms) {
            before.put(elm, postsOf(elm));
        }
    }

    /** These wires were laid around everything: they join nothing on their way. */
    void ignore(Collection<WireElm> wires) {
        for (WireElm wire : wires) {
            before.remove(wire);
        }
    }

    /**
     * @param elms  the elements of the circuit, changed in place
     * @param added the elements the gesture has placed
     * @return true when something was joined; new wires have no ID yet
     */
    boolean join(List<CircuitElm> elms, Collection<CircuitElm> added) {
        this.elms = elms;
        for (CircuitElm elm : elms) {
            List<Point> old = before.get(elm);
            // an unknown element came from elsewhere meanwhile, an undo for one
            if (added.contains(elm) || old != null && !old.equals(postsOf(elm))) {
                changed.add(elm);
            }
        }
        for (CircuitElm elm : changed.isEmpty() ? changed : elms) {
            listTwoPins(elm);
        }
        boolean joined = !changed.isEmpty() && splitLeads() | splitWires();
        for (WireElm wire : removed) {
            wire.delete();
            elms.remove(wire);
        }
        return joined;
    }

    private void listTwoPins(CircuitElm elm) {
        for (int i = 0; elm.getPostCount() == 2 && i < 2; i++) {
            Point place = new Point(elm.getPost(i));
            List<CircuitElm> there = twoPins.get(place);
            if (there == null) {
                there = new ArrayList<>();
                twoPins.put(place, there);
            }
            there.add(elm);
        }
    }

    /** @return the elements between the two places */
    private List<CircuitElm> joining(Point p, Point q) {
        List<CircuitElm> result = new ArrayList<>();
        List<CircuitElm> there = twoPins.get(p);
        for (int i = 0; there != null && i < there.size(); i++) {
            CircuitElm elm = there.get(i);
            Point a = elm.getPost(0);
            Point b = elm.getPost(1);
            if (a.equals(p) && b.equals(q) || a.equals(q) && b.equals(p)) {
                result.add(elm);
            }
        }
        return result;
    }

    private static List<Point> postsOf(CircuitElm elm) {
        List<Point> result = new ArrayList<>();
        for (int i = 0; i < elm.getPostCount(); i++) {
            result.add(new Point(elm.getPost(i)));
        }
        return result;
    }

    /** @return true when p lies on the line from a to b, but is no end of it */
    public static boolean isInside(Point a, Point b, Point p) {
        long dx = b.x - a.x;
        long dy = b.y - a.y;
        long px = p.x - a.x;
        long py = p.y - a.y;
        long along = px * dx + py * dy;
        return px * dy == py * dx && along > 0 && along < dx * dx + dy * dy;
    }

    private boolean isMoved(CircuitElm elm, int post, Point now) {
        List<Point> old = before.get(elm);
        return old == null ? changed.contains(elm) : post >= old.size() || !old.get(post).equals(now);
    }

    private boolean splitLeads() {
        PinIndex moved = new PinIndex();
        for (CircuitElm elm : changed) {
            for (int i = 0; i < elm.getPostCount(); i++) {
                if (isMoved(elm, i, elm.getPost(i))) {
                    moved.add(new Pin(elm, i, new Point(elm.getPost(i))));
                }
            }
        }
        boolean result = false;
        for (CircuitElm elm : new ArrayList<>(elms)) {
            if (elm instanceof WireElm || changed.contains(elm)) {
                continue;
            }
            ElmGeometry geom = elm.geom();
            for (Pin pin : moved.between(new Point(geom.getPoint1()), new Point(geom.getPoint2()))) {
                Point end = shortenLead(elm, pin.place);
                if (end != null) {
                    listTwoPins(elm);
                    if (!isBridged(pin.place, end, null, true) && !isDoubled(pin.place, end, null)) {
                        // the rest of the lead lay there before
                        WireElm rest = addWire(elm, pin.place, end);
                        before.put(rest, postsOf(rest));
                    }
                    result = true;
                }
            }
        }
        return result;
    }

    /**
     * Moves an end of the element to a place on its own lead.
     *
     * @return where the pin was, or null when the place is on no lead or another pin would not stay
     */
    private static Point shortenLead(CircuitElm elm, Point pin) {
        if (elm instanceof GraphicElm || elm.getNumHandles() > 2 || elm.getPostCount() == 0) {
            return null;
        }
        ElmGeometry geom = elm.geom();
        Point start = geom.getPoint1();
        Point end = geom.getPoint2();
        if (!isInside(start, end, pin)) {
            return null;
        }
        int moved;
        // a ground is drawn from its pin to its end and keeps no lead of its own
        Point lead = elm instanceof GroundElm ? end : geom.getLead1();
        if (isOnLead(start, lead, end, pin)) {
            moved = 0;
        } else if (isOnLead(end, geom.getLead2(), start, pin)) {
            moved = 1;
        } else {
            return null;
        }
        Point old = new Point(moved == 0 ? start : end);
        List<Point> wanted = postsOf(elm);
        int index = wanted.indexOf(old);
        if (index < 0) {
            return null;
        }
        wanted.set(index, new Point(pin));
        int x = elm.getX();
        int y = elm.getY();
        int x2 = elm.getX2();
        int y2 = elm.getY2();
        elm.movePoint(moved, pin.x - old.x, pin.y - old.y);
        if (postsOf(elm).equals(wanted)) {
            return old;
        }
        elm.setEndpoints(x, y, x2, y2);
        elm.setPoints();
        return null;
    }

    private static boolean isOnLead(Point end, Point lead, Point otherEnd, Point pin) {
        return lead != null && (lead.equals(otherEnd) || isInside(end, otherEnd, lead)) && isInside(end, lead, pin);
    }

    private boolean splitWires() {
        PinIndex allPins = new PinIndex();
        PinIndex changedPins = new PinIndex();
        Map<Point, Integer> counts = new HashMap<>();
        for (CircuitElm elm : elms) {
            for (int i = 0; i < elm.getPostCount(); i++) {
                Pin pin = new Pin(elm, i, new Point(elm.getPost(i)));
                allPins.add(pin);
                if (changed.contains(elm)) {
                    changedPins.add(pin);
                }
                Integer count = counts.get(pin.place);
                counts.put(pin.place, count == null ? 1 : count + 1);
            }
        }
        Map<WireElm, Set<Point>> found = new LinkedHashMap<>();
        for (CircuitElm elm : elms) {
            if (elm instanceof WireElm) {
                Set<Point> points = findPinsOn((WireElm) elm, changed.contains(elm) ? allPins : changedPins, counts);
                if (!points.isEmpty()) {
                    found.put((WireElm) elm, points);
                }
            }
        }
        if (found.isEmpty()) {
            return false;
        }
        findGaps(found, counts);
        boolean result = false;
        for (Map.Entry<WireElm, Set<Point>> entry : found.entrySet()) {
            result |= split(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private Set<Point> findPinsOn(WireElm wire, PinIndex pins, Map<Point, Integer> counts) {
        Set<Point> result = new HashSet<>();
        for (Pin pin : pins.between(wire.getPost(0), wire.getPost(1))) {
            // a wire laid over the joint of just two pins passes it, as no dot is drawn there
            if ((isMoved(pin.elm, pin.post, pin.place) || counts.get(pin.place) != 2) && !wasThere(pin.elm, pin.post, wire)) {
                result.add(pin.place);
            }
        }
        return result;
    }

    /**
     * Finds where a part put onto a line of several wires interrupts it: from one wire to be split to another one,
     * over joints that hold nothing but these wires. The wires between them are removed.
     */
    private void findGaps(Map<WireElm, Set<Point>> found, Map<Point, Integer> counts) {
        Map<Point, List<WireElm>> ends = new HashMap<>();
        for (CircuitElm elm : elms) {
            for (int i = 0; elm instanceof WireElm && i < 2; i++) {
                Point end = new Point(elm.getPost(i));
                List<WireElm> wires = ends.get(end);
                if (wires == null) {
                    wires = new ArrayList<>();
                    ends.put(end, wires);
                }
                wires.add((WireElm) elm);
            }
        }
        for (CircuitElm part : changed) {
            if (part.getPostCount() != 2 || part instanceof WireElm || part instanceof ProbeElm) {
                continue;
            }
            Point a = new Point(part.getPost(0));
            Point b = new Point(part.getPost(1));
            List<WireElm> first = new ArrayList<>();
            for (WireElm wire : found.keySet()) {
                if (found.get(wire).contains(a)) {
                    first.add(wire);
                }
            }
            if (ends.containsKey(a)) {
                first.addAll(ends.get(a));
            }
            for (WireElm wire : first) {
                List<WireElm> inner = new ArrayList<>();
                if (leadsTo(wire, a, b, found, ends, counts, inner)) {
                    gaps.add(new Point[] { a, b });
                    removed.addAll(inner);
                    break;
                }
            }
        }
    }

    /**
     * @param inner takes the wires between a and b
     * @return true when the line goes on from the wire at a, straight and without anything joined on the way, to b,
     *         and is split at one of the two at least
     */
    private static boolean leadsTo(WireElm wire, Point a, Point b, Map<WireElm, Set<Point>> found, Map<Point, List<WireElm>> ends,
            Map<Point, Integer> counts, List<WireElm> inner) {
        Point joint = isInside(a, b, wire.getPost(0)) ? wire.getPost(0) : wire.getPost(1);
        boolean isSplit = !wire.getPost(0).equals(a) && !wire.getPost(1).equals(a);
        if (!isSplit) {
            inner.add(wire);
        }
        if (isJoinedBetween(wire, a, b, found)) {
            return false;
        }
        while (isInside(a, b, joint) && counts.get(joint) == 2 && ends.get(joint).size() == 2) {
            List<WireElm> two = ends.get(joint);
            wire = two.get(two.get(0) == wire ? 1 : 0);
            Point next = wire.getPost(wire.getPost(0).equals(joint) ? 1 : 0);
            if (isJoinedBetween(wire, a, b, found)) {
                return false;
            }
            if (found.containsKey(wire) && found.get(wire).contains(b)) {
                return true;
            }
            inner.add(wire);
            if (next.equals(b)) {
                return isSplit;
            }
            if (!isInside(joint, b, next)) {
                return false;
            }
            joint = next;
        }
        return false;
    }

    private static boolean isJoinedBetween(WireElm wire, Point a, Point b, Map<WireElm, Set<Point>> found) {
        if (found.containsKey(wire)) {
            for (Point p : found.get(wire)) {
                if (isInside(a, b, p)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** @return true when the pin lay on the wire before, and the gesture did not move one along the other */
    private boolean wasThere(CircuitElm elm, int post, WireElm wire) {
        List<Point> old = before.get(elm);
        List<Point> oldEnds = before.get(wire);
        if (old == null || oldEnds == null || post >= old.size()
                || !isInside(oldEnds.get(0), oldEnds.get(1), old.get(post))) {
            return false;
        }
        Point from = old.get(post);
        Point to = elm.getPost(post);
        int dx = to.x - from.x;
        int dy = to.y - from.y;
        boolean together = true;
        for (int i = 0; i < 2; i++) {
            Point end = wire.getPost(i);
            together &= end.x - oldEnds.get(i).x == dx && end.y - oldEnds.get(i).y == dy;
        }
        return together || dx == 0 && dy == 0;
    }

    private boolean split(WireElm wire, Set<Point> points) {
        final Point a = new Point(wire.getPost(0));
        List<Point> line = new ArrayList<>(points);
        line.sort((p, q) -> Integer.compare(distance(a, p), distance(a, q)));
        line.add(0, a);
        line.add(new Point(wire.getPost(1)));
        boolean wireChanged = changed.contains(wire);
        List<Point[]> pieces = new ArrayList<>();
        List<Point[]> doubled = new ArrayList<>();
        for (int i = 1; i < line.size(); i++) {
            Point p = line.get(i - 1);
            Point q = line.get(i);
            if (isBridged(p, q, wire, wireChanged) || isInGap(p, q)) {
                continue;
            }
            (isDoubled(p, q, wire) ? doubled : pieces).add(new Point[] { p, q });
        }
        if (pieces.isEmpty()) {
            pieces = doubled; // a wire that lay beside another one goes on beside it
        }
        if (pieces.isEmpty()) {
            return false; // laid over a whole row of parts: it stays beside them
        }
        Point[] first = pieces.remove(0);
        wire.setEndpoints(first[0].x, first[0].y, first[1].x, first[1].y);
        wire.setPoints();
        listTwoPins(wire);
        for (Point[] piece : pieces) {
            addWire(wire, piece[0], piece[1]);
        }
        return true;
    }

    private static int distance(Point a, Point p) {
        return Math.abs(p.x - a.x) + Math.abs(p.y - a.y);
    }

    /**
     * A piece of wire beside a part with the same two pins is left out: the part comes into the line.
     * Beside a part that stood still like the wire itself it has to stay, and a voltmeter breaks no line.
     */
    private boolean isBridged(Point p, Point q, CircuitElm wire, boolean wireChanged) {
        for (CircuitElm elm : joining(p, q)) {
            if (elm != wire && !(elm instanceof WireElm || elm instanceof ProbeElm)
                    && (wireChanged || changed.contains(elm))) {
                return true;
            }
        }
        return false;
    }

    /** @return true when another wire has the same ends */
    private boolean isDoubled(Point p, Point q, CircuitElm wire) {
        for (CircuitElm elm : joining(p, q)) {
            if (elm != wire && elm instanceof WireElm) {
                return true;
            }
        }
        return false;
    }

    private boolean isInGap(Point p, Point q) {
        for (Point[] gap : gaps) {
            if (isWithin(gap, p) && isWithin(gap, q)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWithin(Point[] gap, Point p) {
        return p.equals(gap[0]) || p.equals(gap[1]) || isInside(gap[0], gap[1], p);
    }

    private WireElm addWire(CircuitElm origin, Point from, Point to) {
        WireElm wire = new WireElm(origin.getCircuitDocument(), from.x, from.y);
        wire.setEndpoints(from.x, from.y, to.x, to.y);
        wire.setPoints();
        wire.setSelected(origin.isSelected());
        elms.add(wire);
        listTwoPins(wire);
        return wire;
    }
}
