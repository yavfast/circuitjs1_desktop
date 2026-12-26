package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.GraphicElm;
import com.lushprojects.circuitjs1.client.element.WireElm;

import java.util.ArrayList;
import java.util.List;

/**
 * The symbol and lines of one non-wire element, from its geometry only: the layout checks of the
 * Agent API and the wire router ([SP_EDI_02_15]) take them.
 *
 * <p>Every element except wires, graphic elements and post-less elements has a <em>symbol</em>
 * (a region) and <em>lines</em> (its leads, drawn like wires), by the catalogue geometry kind of
 * the instance ({@link #geometryOf}):
 * <ul>
 * <li>{@code two_point}: line post0→post1; symbol = the band of half-width 6 px around the middle
 *     40 px of the segment ({@link #SYMBOL_HALF_LENGTH} each side of the centre), never closer than
 *     8 px to a post (CircuitJS draws the symbol in the middle and leads to the posts).</li>
 * <li>{@code single}: line start→end (the stem); symbol = the disc of radius
 *     {@value #SYMBOL_RADIUS} px around end. Text is not modelled.</li>
 * <li>{@code derived}: symbol = the axis-aligned rectangle spanning the posts (in a dimension where
 *     the posts span less than {@value #MIN_SHRINK_SPAN} px, i.e. lie in one row or column, also
 *     the defining points). A dimension wider than 16 px shrinks by {@value #LEAD_PX} px per side;
 *     a dimension of at most 16 px (a pot's wiper or a switch's control post one cell off the body)
 *     becomes a band of ±{@value #FLAT_GROW} px around the element's axis (the defining points'
 *     midpoint, clamped to the posts' span) and is sampled only on that centre line. When the
 *     start post stands alone on its side more
 *     than {@value #LEAD_REACH} px before the other posts (a transistor's base or a FET's gate
 *     drawn long), the stretch is a lead line and the rectangle starts {@value #LEAD_REACH} px
 *     before the nearest other post.</li>
 * </ul>
 */
public final class SymbolBody {

    public static final int LEAD_PX = 8;
    public static final double SYMBOL_HALF_LENGTH = 20;
    public static final double TWO_POINT_HALF_WIDTH = 6;
    public static final double SYMBOL_RADIUS = 8;
    public static final int MIN_SHRINK_SPAN = 16;
    public static final int FLAT_GROW = 6;
    public static final int LEAD_REACH = 40;
    public static final double ON_LINE_PX = 2;
    /** Wire and line sample spacing; also the part of each line end without samples. */
    public static final int SAMPLE_STEP = 4;
    /** Lattice of derived symbol samples. */
    public static final int LATTICE = 8;
    /** A sample this close to a post of the symbol's own element is a connection, not an overlap. */
    public static final double OWN_POST_TOLERANCE = 2;

    public static final int TWO_POINT = 0;
    public static final int SINGLE = 1;
    public static final int DERIVED = 2;

    public final CircuitElm elm;
    public final int kind;
    public final Point[] posts;
    /** Lines {x1, y1, x2, y2}: leads, drawn like wires. */
    public final List<double[]> lines = new ArrayList<>();
    // two_point: symbol band along a->b
    public double ax, ay, ux, uy, tMin, tMax;
    // single: symbol disc
    public double cx, cy;
    // centre of the symbol: the stable point ("at") of the issues it takes part in
    public double centreX, centreY;
    // derived: symbol rectangle, and whether each dimension shrank (else a band around the axis)
    public double minX, minY, maxX, maxY;
    public boolean shrankX, shrankY;
    // bounding box of symbol and lines (spatial hash)
    public double bx0 = Double.MAX_VALUE, by0 = Double.MAX_VALUE, bx1 = -Double.MAX_VALUE, by1 = -Double.MAX_VALUE;

    private SymbolBody(CircuitElm elm, int kind, Point[] posts) {
        this.elm = elm;
        this.kind = kind;
        this.posts = posts;
    }

    private void addLine(double x1, double y1, double x2, double y2) {
        if (x1 != x2 || y1 != y2) {
            lines.add(new double[] { x1, y1, x2, y2 });
            extend(Math.min(x1, x2) - ON_LINE_PX, Math.min(y1, y2) - ON_LINE_PX,
                    Math.max(x1, x2) + ON_LINE_PX, Math.max(y1, y2) + ON_LINE_PX);
        }
    }

    private void extend(double x0, double y0, double x1, double y1) {
        bx0 = Math.min(bx0, x0);
        by0 = Math.min(by0, y0);
        bx1 = Math.max(bx1, x1);
        by1 = Math.max(by1, y1);
    }

    /** @return true when (x, y) lies strictly inside the symbol */
    public boolean inSymbol(double x, double y) {
        switch (kind) {
            case TWO_POINT: {
                double px = x - ax, py = y - ay;
                double t = px * ux + py * uy;
                return t > tMin && t < tMax && Math.abs(px * uy - py * ux) < TWO_POINT_HALF_WIDTH;
            }
            case SINGLE: {
                double dx = x - cx, dy = y - cy;
                return dx * dx + dy * dy < SYMBOL_RADIUS * SYMBOL_RADIUS;
            }
            default:
                return x > minX && x < maxX && y > minY && y < maxY;
        }
    }

    /** @return true when (x, y) is closer than {@link #ON_LINE_PX} to the inside of one of the lines */
    public boolean onLine(double x, double y) {
        for (double[] l : lines) {
            double dx = l[2] - l[0], dy = l[3] - l[1];
            double len = Math.sqrt(dx * dx + dy * dy);
            double px = x - l[0], py = y - l[1];
            double t = (px * dx + py * dy) / len;
            if (t > 0 && t < len && Math.abs(px * dy - py * dx) / len < ON_LINE_PX) {
                return true;
            }
        }
        return false;
    }

    /** @return true when (x, y) is within {@code tol} px of one of the element's own posts */
    public boolean nearOwnPost(double x, double y, double tol) {
        for (Point p : posts) {
            double dx = x - p.x, dy = y - p.y;
            if (dx * dx + dy * dy <= tol * tol) {
                return true;
            }
        }
        return false;
    }

    public boolean isOwnPost(Point q) {
        for (Point p : posts) {
            if (p.x == q.x && p.y == q.y) {
                return true;
            }
        }
        return false;
    }

    /** @return the samples of the element's drawing: its lines (as wires) and its symbol */
    public List<double[]> samples() {
        List<double[]> out = new ArrayList<>();
        for (double[] l : lines) {
            sampleLine(l[0], l[1], l[2], l[3], out);
        }
        if (kind == SINGLE) {
            out.add(new double[] { cx, cy });
        } else if (kind == DERIVED) {
            double[] xs = shrankX ? lattice(minX, maxX) : new double[] { (minX + maxX) / 2 };
            double[] ys = shrankY ? lattice(minY, maxY) : new double[] { (minY + maxY) / 2 };
            for (double x : xs) {
                for (double y : ys) {
                    out.add(new double[] { x, y });
                }
            }
        }
        return out;
    }

    private static double[] lattice(double lo, double hi) {
        int n = (int) Math.floor((hi - lo) / LATTICE) + 1;
        boolean addHi = lo + (n - 1) * LATTICE < hi;
        double[] v = new double[addHi ? n + 1 : n];
        for (int i = 0; i < n; i++) {
            v[i] = lo + i * LATTICE;
        }
        if (addHi) {
            v[n] = hi;
        }
        return v;
    }


    /** Samples a line every {@link #SAMPLE_STEP} px, none within {@link #SAMPLE_STEP} px of an end. */
    public static void sampleLine(double x1, double y1, double x2, double y2, List<double[]> out) {
        double len = Math.hypot(x2 - x1, y2 - y1);
        if (len <= 2 * SAMPLE_STEP) {
            return;
        }
        double ux = (x2 - x1) / len, uy = (y2 - y1) / len;
        for (double t = SAMPLE_STEP; t <= len - SAMPLE_STEP; t += SAMPLE_STEP) {
            out.add(new double[] { x1 + ux * t, y1 + uy * t });
        }
    }

    /** @return the symbol and lines of {@code elm}, or null when it has none (wire, graphic, no posts) */
    public static SymbolBody of(CircuitElm elm) {
        if (elm instanceof WireElm || elm instanceof GraphicElm) {
            return null;
        }
        int pc = elm.getPostCount();
        if (pc <= 0) {
            return null;
        }
        Point[] posts = new Point[pc];
        for (int j = 0; j < pc; j++) {
            posts[j] = elm.getPost(j);
            if (posts[j] == null) {
                return null;
            }
        }
        Point end = elm.getDrawnEnd();
        int x1 = elm.getX(), y1 = elm.getY(), x2 = end.x, y2 = end.y;
        String geometry = geometryOf(posts, x1, y1, x2, y2);
        if ("two_point".equals(geometry)) {
            SymbolBody b = new SymbolBody(elm, TWO_POINT, posts);
            Point a = posts[0], z = posts[1];
            double len = Math.hypot(z.x - a.x, z.y - a.y);
            if (len > 0) {
                b.ax = a.x;
                b.ay = a.y;
                b.ux = (z.x - a.x) / len;
                b.uy = (z.y - a.y) / len;
            }
            b.tMin = Math.max(LEAD_PX, len / 2 - SYMBOL_HALF_LENGTH);
            b.tMax = Math.min(len - LEAD_PX, len / 2 + SYMBOL_HALF_LENGTH);
            b.centreX = (a.x + z.x) / 2.0;
            b.centreY = (a.y + z.y) / 2.0;
            b.addLine(a.x, a.y, z.x, z.y);
            b.extend(Math.min(a.x, z.x) - TWO_POINT_HALF_WIDTH, Math.min(a.y, z.y) - TWO_POINT_HALF_WIDTH,
                    Math.max(a.x, z.x) + TWO_POINT_HALF_WIDTH, Math.max(a.y, z.y) + TWO_POINT_HALF_WIDTH);
            return b;
        }
        if ("single".equals(geometry)) {
            SymbolBody b = new SymbolBody(elm, SINGLE, posts);
            b.cx = x2;
            b.cy = y2;
            b.centreX = x2;
            b.centreY = y2;
            b.addLine(x1, y1, x2, y2);
            b.extend(x2 - SYMBOL_RADIUS, y2 - SYMBOL_RADIUS, x2 + SYMBOL_RADIUS, y2 + SYMBOL_RADIUS);
            return b;
        }
        return derivedBody(elm, posts, x1, y1, x2, y2);
    }

    private static SymbolBody derivedBody(CircuitElm elm, Point[] posts, int x1, int y1, int x2, int y2) {
        SymbolBody b = new SymbolBody(elm, DERIVED, posts);
        // a lead post: the start post alone on its side of the start->end axis, far from the others
        boolean alongX = Math.abs(x2 - x1) >= Math.abs(y2 - y1);
        int sign = alongX ? Integer.signum(x2 - x1) : Integer.signum(y2 - y1);
        int leadIndex = -1;
        double nearest = Double.MAX_VALUE;
        for (int j = 0; j < posts.length; j++) {
            if (posts[j].x == x1 && posts[j].y == y1 && leadIndex < 0) {
                leadIndex = j;
            }
        }
        if (leadIndex >= 0 && sign != 0 && posts.length > 1) {
            int start = alongX ? x1 : y1;
            for (int j = 0; j < posts.length; j++) {
                if (j != leadIndex) {
                    double d = sign * ((alongX ? posts[j].x : posts[j].y) - start);
                    nearest = Math.min(nearest, d);
                }
            }
            if (!(nearest > LEAD_REACH)) {
                leadIndex = -1;
            }
        } else {
            leadIndex = -1;
        }
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int j = 0; j < posts.length; j++) {
            if (j == leadIndex) {
                continue;
            }
            minX = Math.min(minX, posts[j].x);
            maxX = Math.max(maxX, posts[j].x);
            minY = Math.min(minY, posts[j].y);
            maxY = Math.max(maxY, posts[j].y);
        }
        if (leadIndex >= 0) {
            // the symbol starts LEAD_REACH px before the nearest other post; the rest is a lead line
            double edge = (alongX ? x1 : y1) + sign * (nearest - LEAD_REACH);
            int e = (int) Math.round(edge);
            if (alongX) {
                minX = Math.min(minX, e);
                maxX = Math.max(maxX, e);
                minY = Math.min(minY, y1);
                maxY = Math.max(maxY, y1);
                b.addLine(x1, y1, e, y1);
            } else {
                minY = Math.min(minY, e);
                maxY = Math.max(maxY, e);
                minX = Math.min(minX, x1);
                maxX = Math.max(maxX, x1);
                b.addLine(x1, y1, x1, e);
            }
        }
        // posts in one column or row (a chip with pins on one side): the defining points give the depth
        if (maxX - minX < MIN_SHRINK_SPAN) {
            minX = Math.min(minX, Math.min(x1, x2));
            maxX = Math.max(maxX, Math.max(x1, x2));
        }
        if (maxY - minY < MIN_SHRINK_SPAN) {
            minY = Math.min(minY, Math.min(y1, y2));
            maxY = Math.max(maxY, Math.max(y1, y2));
        }
        // wider than 2 * LEAD_PX: shrink by LEAD_PX per side; thinner (posts in one row, a pot's
        // wiper or a switch's control post one cell off the body): a band around the axis
        b.shrankX = maxX - minX > 2 * LEAD_PX;
        b.shrankY = maxY - minY > 2 * LEAD_PX;
        if (b.shrankX) {
            b.minX = minX + LEAD_PX;
            b.maxX = maxX - LEAD_PX;
        } else {
            double c = Math.max(minX, Math.min(maxX, (x1 + x2) / 2.0));
            b.minX = c - FLAT_GROW;
            b.maxX = c + FLAT_GROW;
        }
        if (b.shrankY) {
            b.minY = minY + LEAD_PX;
            b.maxY = maxY - LEAD_PX;
        } else {
            double c = Math.max(minY, Math.min(maxY, (y1 + y2) / 2.0));
            b.minY = c - FLAT_GROW;
            b.maxY = c + FLAT_GROW;
        }
        b.centreX = (b.minX + b.maxX) / 2;
        b.centreY = (b.minY + b.maxY) / 2;
        b.extend(b.minX, b.minY, b.maxX, b.maxY);
        return b;
    }

    /**
     * {@code single}: one post at start; {@code two_point}: two posts at start and end;
     * {@code derived}: anything else (posts computed from the two points, or no posts).
     */
    public static String geometryOf(Point[] posts, int x1, int y1, int x2, int y2) {
        if (posts.length == 1 && at(posts[0], x1, y1)) {
            return "single";
        }
        if (posts.length == 2 && at(posts[0], x1, y1) && at(posts[1], x2, y2)) {
            return "two_point";
        }
        return "derived";
    }

    private static boolean at(Point p, int x, int y) {
        return p != null && p.x == x && p.y == y;
    }
}
