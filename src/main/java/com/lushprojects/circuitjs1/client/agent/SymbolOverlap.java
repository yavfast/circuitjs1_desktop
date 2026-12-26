package com.lushprojects.circuitjs1.client.agent;

import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.SymbolBody;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.GraphicElm;
import com.lushprojects.circuitjs1.client.element.WireElm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * [SP_AGA_03_05] {@code symbol_overlap}: wires or leads running through a symbol, and posts lying
 * on a foreign symbol or lead, from element geometry only (defining points and posts, never the
 * draw-time bounding box), so a never-drawn background document and the visible tab give the same
 * issues. Pixels throughout (16 px = 1 cell).
 *
 * <p>The symbols and leads are those of {@link SymbolBody}.
 * Rules (one issue per unordered element pair, the first rule below that finds it):
 * <ol>
 * <li>a post of A inside the symbol of B, or on a line of B (closer than
 *     {@value SymbolBody#ON_LINE_PX} px), when it is not one of B's posts;</li>
 * <li>a wire sample (every {@value SymbolBody#SAMPLE_STEP} px, none within {@value SymbolBody#SAMPLE_STEP} px of a
 *     wire end) inside the symbol of B;</li>
 * <li>a sample of A's lines (as wires) or of A's symbol (the end of a single, a
 *     {@value SymbolBody#LATTICE} px lattice of a derived rectangle) inside the symbol of B.</li>
 * </ol>
 * Samples within {@value SymbolBody#OWN_POST_TOLERANCE} px of one of B's posts are connections, not
 * overlaps. Crossing leads raise nothing, like crossing wires. Containment tests are strict.
 * The issue's {@code at} is the centre of B's symbol (two_point: the middle, single: end, derived:
 * the rectangle's centre), so its key stays stable while the other element moves.
 */
final class SymbolOverlap {

    /** Spatial hash bucket size, and the largest bucket array. */
    static final int BUCKET = 64;
    static final int MAX_BUCKETS = 1 << 18;

    private SymbolOverlap() {
    }

    /**
     * Spatial hash of the bodies: a dense array of buckets over the bodies' extent,
     * {@link #BUCKET} px wide (doubled while the array would exceed {@link #MAX_BUCKETS}).
     */
    private static final class Grid {
        final double x0, y0;
        final int size, nx, ny;
        final List<SymbolBody>[] buckets;

        @SuppressWarnings("unchecked")
        Grid(List<SymbolBody> bodies) {
            double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
            for (SymbolBody b : bodies) {
                minX = Math.min(minX, b.bx0);
                minY = Math.min(minY, b.by0);
                maxX = Math.max(maxX, b.bx1);
                maxY = Math.max(maxY, b.by1);
            }
            int s = BUCKET;
            while (((long) ((maxX - minX) / s) + 1) * ((long) ((maxY - minY) / s) + 1) > MAX_BUCKETS) {
                s *= 2;
            }
            x0 = minX;
            y0 = minY;
            size = s;
            nx = (int) ((maxX - minX) / s) + 1;
            ny = (int) ((maxY - minY) / s) + 1;
            buckets = new List[nx * ny];
            for (SymbolBody b : bodies) {
                int ix1 = ix(b.bx1), iy1 = iy(b.by1);
                for (int ix = ix(b.bx0); ix <= ix1; ix++) {
                    for (int iy = iy(b.by0); iy <= iy1; iy++) {
                        List<SymbolBody> l = buckets[iy * nx + ix];
                        if (l == null) {
                            l = new ArrayList<>();
                            buckets[iy * nx + ix] = l;
                        }
                        l.add(b);
                    }
                }
            }
        }

        private int ix(double x) {
            return (int) ((x - x0) / size);
        }

        private int iy(double y) {
            return (int) ((y - y0) / size);
        }

        /** @return the bodies whose bucket holds (x, y), or null */
        List<SymbolBody> at(double x, double y) {
            if (x < x0 || y < y0) {
                return null;
            }
            int ix = ix(x), iy = iy(y);
            return ix < nx && iy < ny ? buckets[iy * nx + ix] : null;
        }
    }

    /**
     * Adds the {@code symbol_overlap} issues of {@code elms}: one per unordered element pair,
     * IDs sorted, ordered by pair.
     */
    static void check(List<CircuitElm> elms, List<Issue> issues) {
        issues.addAll(findHits(elms, new ArrayList<SymbolBody>(), new ArrayList<CircuitElm>()).values());
    }

    /**
     * [SP_AGA_03_13] The body model of a document (the obstacles of the text layout check) and
     * the element pairs {@code symbol_overlap} reports (exempt from {@code text_overlap}).
     */
    static final class Model {
        final List<SymbolBody> bodies = new ArrayList<>();
        final List<CircuitElm> wires = new ArrayList<>();
        /** {@link #pairKey} → whether {@link #check} reports the pair (computed on demand). */
        private final Map<String, Boolean> reported = new HashMap<>();

        /**
         * @return true when {@link #check} reports {@code symbol_overlap} for the pair: the rules of
         *     {@link #findHits} applied to these two elements only (the spatial hash there only
         *     narrows the candidates, so the answer is the same)
         */
        boolean reports(CircuitElm a, CircuitElm b) {
            String key = pairKey(a, b);
            Boolean r = reported.get(key);
            if (r == null) {
                SymbolBody ba = a instanceof WireElm ? null : SymbolBody.of(a), bb = b instanceof WireElm ? null : SymbolBody.of(b);
                r = pairOverlaps(a, ba, b, bb) || pairOverlaps(b, bb, a, ba);
                reported.put(key, r);
            }
            return r;
        }
    }

    /** @return the body model of {@code elms}; the pairs {@link #check} reports come from {@link Model#reports} */
    static Model model(List<CircuitElm> elms) {
        Model m = new Model();
        for (CircuitElm elm : elms) {
            if (elm instanceof WireElm) {
                m.wires.add(elm);
                continue;
            }
            SymbolBody b = SymbolBody.of(elm);
            if (b != null) {
                m.bodies.add(b);
            }
        }
        return m;
    }

    /**
     * The rules of {@link #findHits} that let element {@code a} (its posts, its wire or its drawing)
     * meet the symbol or lines of {@code b}: rule 1 (a post of a), rule 2 (a as a wire), rule 3 (a's
     * body samples). {@code ba}/{@code bb}: their bodies, or null (wire, graphic, no posts).
     */
    private static boolean pairOverlaps(CircuitElm a, SymbolBody ba, CircuitElm b, SymbolBody bb) {
        if (bb == null || a == b) {
            return false;
        }
        for (int j = 0; j < a.getPostCount(); j++) {
            Point p = a.getPost(j);
            if (p != null && !bb.isOwnPost(p) && (bb.inSymbol(p.x, p.y) || bb.onLine(p.x, p.y))) {
                return true;
            }
        }
        List<double[]> samples = new ArrayList<>();
        if (a instanceof WireElm) {
            Point p = a.getPost(0), z = a.getPost(1);
            if (p != null && z != null) {
                SymbolBody.sampleLine(p.x, p.y, z.x, z.y, samples);
            }
        } else if (ba != null) {
            samples = ba.samples();
        }
        for (double[] s : samples) {
            if (bb.inSymbol(s[0], s[1]) && !bb.nearOwnPost(s[0], s[1], SymbolBody.OWN_POST_TOLERANCE)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The rules of {@link #check}: fills {@code bodies} and {@code wires} and returns the issue of
     * each overlapping pair by {@link #pairKey}, ordered by pair.
     */
    private static Map<String, Issue> findHits(List<CircuitElm> elms, List<SymbolBody> bodies, List<CircuitElm> wires) {
        for (CircuitElm elm : elms) {
            if (elm instanceof WireElm) {
                wires.add(elm);
                continue;
            }
            SymbolBody b = SymbolBody.of(elm);
            if (b != null) {
                bodies.add(b);
            }
        }
        if (bodies.isEmpty()) {
            return new TreeMap<>();
        }
        Grid grid = new Grid(bodies);
        // one issue per pair: the first rule that finds the pair names it
        Map<String, Issue> hits = new TreeMap<>();

        // 1. a post of A inside the symbol or on a line of B, not one of B's posts. B is never a
        // wire, so the post_on_wire_body issue of the same post never coincides with this one.
        for (CircuitElm a : elms) {
            int pc = a.getPostCount();
            String[] pins = null;
            for (int j = 0; j < pc; j++) {
                Point p = a.getPost(j);
                List<SymbolBody> near = p == null ? null : grid.at(p.x, p.y);
                if (near == null) {
                    continue;
                }
                for (SymbolBody b : near) {
                    if (b.elm == a || b.isOwnPost(p) || !(b.inSymbol(p.x, p.y) || b.onLine(p.x, p.y))) {
                        continue;
                    }
                    String pair = pairKey(a, b.elm);
                    if (hits.containsKey(pair)) {
                        continue;
                    }
                    if (pins == null) {
                        pins = PinNames.of(a);
                    }
                    String ref = Connectivity.postRef(a, pins, j);
                    hits.put(pair, issue(a, b, "Post " + ref + " at " + cells(p.x, p.y) + " lies on "
                            + (b.inSymbol(p.x, p.y) ? "the symbol" : "a lead") + " of " + describe(b)
                            + " without being one of its posts."));
                }
            }
        }

        // 2. a wire through a symbol
        List<double[]> samples = new ArrayList<>();
        for (CircuitElm w : wires) {
            Point a = w.getPost(0), z = w.getPost(1);
            if (a == null || z == null) {
                continue;
            }
            samples.clear();
            SymbolBody.sampleLine(a.x, a.y, z.x, z.y, samples);
            for (double[] s : samples) {
                List<SymbolBody> near = grid.at(s[0], s[1]);
                if (near == null) {
                    continue;
                }
                for (SymbolBody b : near) {
                    if (!b.inSymbol(s[0], s[1]) || b.nearOwnPost(s[0], s[1], SymbolBody.OWN_POST_TOLERANCE)) {
                        continue;
                    }
                    String pair = pairKey(w, b.elm);
                    if (!hits.containsKey(pair)) {
                        hits.put(pair, issue(w, b, "Wire " + w.getElementId() + " runs through the symbol of "
                                + describe(b) + "."));
                    }
                }
            }
        }

        // 3. the drawing (lines, symbol) of A through the symbol of B
        for (SymbolBody a : bodies) {
            for (double[] s : a.samples()) {
                List<SymbolBody> near = grid.at(s[0], s[1]);
                if (near == null) {
                    continue;
                }
                for (SymbolBody b : near) {
                    if (b == a || !b.inSymbol(s[0], s[1]) || b.nearOwnPost(s[0], s[1], SymbolBody.OWN_POST_TOLERANCE)) {
                        continue;
                    }
                    String pair = pairKey(a.elm, b.elm);
                    if (!hits.containsKey(pair)) {
                        hits.put(pair, issue(a.elm, b, a.elm.getElementId() + " (" + a.elm.getJsonTypeName()
                                + ") runs through the symbol of " + describe(b) + "."));
                    }
                }
            }
        }
        return hits;
    }

    /**
     * @return the issue of the pair (a, b.elm); {@code at} is the centre of b's symbol, so the
     *     issue key stays the same while a moves and the pair still overlaps
     */
    private static Issue issue(CircuitElm a, SymbolBody b, String message) {
        String ia = a.getElementId(), ib = b.elm.getElementId();
        String[] ids = ia.compareTo(ib) <= 0 ? new String[] { ia, ib } : new String[] { ib, ia };
        return Issue.of(IssueCode.SYMBOL_OVERLAP, message,
                "Move one of them, or route the wire around the symbol; wires and symbols may only meet at posts.")
                .elements(ids).at(CellGeometry.toCells((int) Math.round(b.centreX)), CellGeometry.toCells((int) Math.round(b.centreY)));
    }

    static String pairKey(CircuitElm a, CircuitElm b) {
        String ia = a.getElementId(), ib = b.getElementId();
        return ia.compareTo(ib) <= 0 ? ia + "|" + ib : ib + "|" + ia;
    }

    /** @return "R1 (Resistor, symbol at (2, 0))": the point is the issue's {@code at} */
    private static String describe(SymbolBody b) {
        return b.elm.getElementId() + " (" + b.elm.getJsonTypeName() + ", symbol at " + cells(b.centreX, b.centreY) + ")";
    }

    private static String cells(double x, double y) {
        return "(" + fmt(CellGeometry.toCells((int) Math.round(x))) + ", " + fmt(CellGeometry.toCells((int) Math.round(y))) + ")";
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v);
    }
}
