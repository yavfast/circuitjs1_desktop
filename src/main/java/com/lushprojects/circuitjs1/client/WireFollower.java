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
import com.lushprojects.circuitjs1.client.element.WireElm;

/**
 * [SP_EDI_02_15] Keeps moved elements connected: the wires that lead from their pins to the next
 * joint are laid anew after each move, around what stands in the way.
 */
public final class WireFollower {

    /** A pin of a moved element. */
    private static final class Pin {
        final CircuitElm elm;
        final int post;
        final Point old;

        Pin(CircuitElm elm, int post) {
            this.elm = elm;
            this.post = post;
            old = new Point(elm.getPost(post));
        }

        Point now() {
            return post < elm.getPostCount() ? elm.getPost(post) : old;
        }
    }

    /** A line of wires from a moved pin to a place that stays, or to another moved pin. */
    private static final class Link {
        final Pin pin;
        Pin otherPin;
        Point anchor;
        /** The wires that lay there, from the pin on, and those added since. */
        final List<WireElm> wires = new ArrayList<>();
        /** The places of the wires before the move: {start, end}. */
        final List<Point[]> old = new ArrayList<>();

        Link(Pin pin) {
            this.pin = pin;
        }

        /** @return true when both ends have moved alike */
        boolean isRigid() {
            Point end = otherPin == null ? anchor : otherPin.now();
            Point oldEnd = otherPin == null ? anchor : otherPin.old;
            Point start = pin.now();
            return end.x - oldEnd.x == start.x - pin.old.x && end.y - oldEnd.y == start.y - pin.old.y;
        }
    }

    private final Set<CircuitElm> moved;
    private final List<Link> links = new ArrayList<>();
    /** The wires of the links that are in the circuit now, and those that were there before. */
    private final Set<WireElm> laid = new LinkedHashSet<>();
    private final Set<WireElm> original = new LinkedHashSet<>();
    /** The wires laid around what stands in the way; the others have moved along. */
    private final Set<WireElm> routed = new LinkedHashSet<>();
    private final List<CircuitElm> oldOrder;
    private final RoutePlanner planner;

    /**
     * @param elms  the elements of the circuit before the move
     * @param moved those that will move
     */
    public WireFollower(List<CircuitElm> elms, Set<CircuitElm> moved, TextMeasurer measurer) {
        this.moved = moved;
        oldOrder = new ArrayList<>(elms);
        planner = new RoutePlanner(measurer);
        Map<Point, List<Pin>> movedPins = new LinkedHashMap<>();
        for (CircuitElm elm : elms) {
            if (moved.contains(elm)) {
                collect(elm, movedPins);
            }
        }
        if (movedPins.isEmpty() || moved.size() == elms.size()) {
            return;
        }
        Map<Point, List<Pin>> otherPins = new HashMap<>();
        for (CircuitElm elm : elms) {
            if (!moved.contains(elm)) {
                collect(elm, otherPins);
            }
        }
        for (Map.Entry<Point, List<Pin>> entry : movedPins.entrySet()) {
            List<Pin> there = otherPins.get(entry.getKey());
            if (there == null) {
                continue;
            }
            Link link = new Link(entry.getValue().get(0));
            if (there.size() == 1 && there.get(0).elm instanceof WireElm) {
                if (original.contains(there.get(0).elm)) {
                    continue; // the wires came here from another moved pin
                }
                follow(link, there.get(0), movedPins, otherPins);
            } else {
                link.anchor = entry.getKey(); // a joint or another part: it stays, a wire goes there
            }
            links.add(link);
        }
        laid.addAll(original);
        if (!links.isEmpty()) {
            List<CircuitElm> fixed = new ArrayList<>();
            for (CircuitElm elm : elms) {
                if (!moved.contains(elm) && !original.contains(elm)) {
                    fixed.add(elm);
                }
            }
            planner.addFixed(fixed);
        }
    }

    private static void collect(CircuitElm elm, Map<Point, List<Pin>> pins) {
        for (int i = 0; i < elm.getPostCount(); i++) {
            Pin pin = new Pin(elm, i);
            List<Pin> there = pins.get(pin.old);
            if (there == null) {
                there = new ArrayList<>();
                pins.put(pin.old, there);
            }
            there.add(pin);
        }
    }

    /** Takes the wires from this one on, over joints of just two wires. */
    private void follow(Link link, Pin first, Map<Point, List<Pin>> movedPins, Map<Point, List<Pin>> otherPins) {
        Pin near = first;
        while (true) {
            WireElm wire = (WireElm) near.elm;
            original.add(wire);
            link.wires.add(wire);
            link.old.add(new Point[] { new Point(wire.getPost(0)), new Point(wire.getPost(1)) });
            Point far = new Point(wire.getPost(1 - near.post));
            List<Pin> there = otherPins.get(far);
            List<Pin> movedThere = movedPins.get(far);
            if (there.size() == 1 && movedThere != null) {
                link.otherPin = movedThere.get(0);
                return;
            }
            Pin next = there.size() != 2 || movedThere != null ? null : there.get(there.get(0).elm == wire ? 1 : 0);
            if (next == null || !(next.elm instanceof WireElm) || original.contains(next.elm)) {
                link.anchor = far;
                return;
            }
            near = next;
        }
    }

    /** @return false when the elements are not those this object was made for: an undo came in between */
    public boolean isFor(List<CircuitElm> elms, Set<CircuitElm> selected) {
        if (!moved.equals(selected)) {
            return false;
        }
        Set<CircuitElm> all = new HashSet<>(elms);
        return all.containsAll(moved) && all.containsAll(laid);
    }

    /**
     * Lays the wires for where the moved elements are now.
     *
     * @param elms the elements of the circuit, changed in place; new wires have no ID yet
     * @return true when every wire found a way; else a straight wire makes the connection
     */
    public boolean update(List<CircuitElm> elms) {
        if (links.isEmpty()) {
            return true;
        }
        planner.setMoving(moved);
        routed.clear();
        List<Link> open = new ArrayList<>();
        for (Link link : links) {
            if (link.isRigid()) {
                int dx = link.pin.now().x - link.pin.old.x;
                int dy = link.pin.now().y - link.pin.old.y;
                for (int i = 0; i < link.old.size(); i++) {
                    Point[] ends = link.old.get(i);
                    Point a = new Point(ends[0].x + dx, ends[0].y + dy);
                    Point b = new Point(ends[1].x + dx, ends[1].y + dy);
                    put(link.wires.get(i), a, b, elms);
                    List<Point> line = new ArrayList<>();
                    line.add(a);
                    line.add(b);
                    planner.addRoute(line);
                }
                takeOut(link, link.old.size(), elms);
            } else {
                open.add(link);
            }
        }
        for (Link link : open) {
            if (link.anchor != null) {
                planner.addPlace(link.anchor); // perhaps only wires of links end there, and those are no obstacles
            }
        }
        boolean allFound = true;
        for (Link link : open) {
            Point from = new Point(link.pin.now());
            Point to = new Point(link.otherPin == null ? link.anchor : link.otherPin.now());
            List<Point> route = new ArrayList<>();
            if (!from.equals(to)) {
                List<Point> found = planner.route(from, to);
                if (found != null) {
                    route = found;
                } else {
                    route.add(from);
                    route.add(to);
                    allFound = false;
                }
                planner.addRoute(route);
            }
            for (int i = 1; i < route.size(); i++) {
                if (link.wires.size() < i) {
                    link.wires.add(new WireElm(link.pin.elm.getCircuitDocument(), from.x, from.y));
                }
                put(link.wires.get(i - 1), route.get(i - 1), route.get(i), elms);
                routed.add(link.wires.get(i - 1));
            }
            takeOut(link, Math.max(0, route.size() - 1), elms);
        }
        return allFound;
    }

    private void put(WireElm wire, Point a, Point b, List<CircuitElm> elms) {
        wire.setEndpoints(a.x, a.y, b.x, b.y);
        wire.setPoints();
        if (laid.add(wire)) {
            elms.add(oldIndexOf(wire, elms), wire);
        }
    }

    /** @return where the wire goes in the list: a wire of the circuit back to its old place, a new one to the end */
    private int oldIndexOf(WireElm wire, List<CircuitElm> elms) {
        if (!original.contains(wire)) {
            return elms.size();
        }
        for (int i = oldOrder.indexOf(wire) - 1; i >= 0; i--) {
            int before = elms.indexOf(oldOrder.get(i));
            if (before >= 0) {
                return before + 1;
            }
        }
        return 0;
    }

    /** Takes the wires from this index on out of the circuit; a later move may need them again. */
    private void takeOut(Link link, int first, List<CircuitElm> elms) {
        for (int i = first; i < link.wires.size(); i++) {
            if (laid.remove(link.wires.get(i))) {
                elms.remove(link.wires.get(i));
            }
        }
    }

    /** @return the wires laid now */
    public Collection<WireElm> getWires() {
        return laid;
    }

    /** @return the wires that have a new way, laid around everything */
    public Collection<WireElm> getRouted() {
        return routed;
    }

    /** @return true for a wire of the circuit that is out of it now, but may come back during the move */
    boolean isTakenOut(CircuitElm elm) {
        return original.contains(elm) && !laid.contains(elm);
    }

    /** @return the wires that were not in the circuit before */
    public List<WireElm> getAdded() {
        List<WireElm> result = new ArrayList<>(laid);
        result.removeAll(original);
        return result;
    }

    /** @return the wires of the circuit that are not needed any more */
    public List<WireElm> getRemoved() {
        List<WireElm> result = new ArrayList<>(original);
        result.removeAll(laid);
        return result;
    }
}
