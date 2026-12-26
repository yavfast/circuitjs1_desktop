package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.MeasuringTextLayout;
import com.lushprojects.circuitjs1.client.element.ScopeElm;
import com.lushprojects.circuitjs1.client.element.WireElm;

/**
 * [SP_EDI_02_15] Finds the way of a wire between the elements of a circuit: around symbols, pins and
 * texts, across other wires but not along them. The parts of the way are plain wires.
 */
public final class RoutePlanner {

    /** Around a symbol: its drawing is wider than the model of it. */
    private static final int NEAR = 4;
    private static final int NEAR_COST = 6;
    private static final int TEXT_COST = 6;
    private static final int TEXT_GAP = 2;

    /** What an element puts in the way. */
    private static final class Obstacle {
        final List<Point> posts = new ArrayList<>();
        /** Upright and slanted lines {x1, y1, x2, y2}. */
        final List<int[]> lines = new ArrayList<>();
        /** Boxes {x1, y1, x2, y2} no wire goes through, their border included. */
        final List<double[]> solids = new ArrayList<>();
        /** Boxes {x1, y1, x2, y2} better left free. */
        final List<double[]> boxes = new ArrayList<>();
        SymbolBody body;
    }

    private final TextMeasurer measurer;
    private final List<Obstacle> fixed = new ArrayList<>();
    private final List<Obstacle> moving = new ArrayList<>();

    public RoutePlanner(TextMeasurer measurer) {
        this.measurer = measurer;
    }

    /** The elements that stay where they are for all routes. */
    public void addFixed(Collection<CircuitElm> elms) {
        addAll(elms, fixed);
    }

    /** The elements that have moved since the last call; forgets the routes added since. */
    public void setMoving(Collection<CircuitElm> elms) {
        moving.clear();
        addAll(elms, moving);
    }

    /** A new wire that the next ones must not run along. */
    public void addRoute(List<Point> route) {
        Obstacle o = new Obstacle();
        for (int i = 1; i < route.size(); i++) {
            Point a = route.get(i - 1);
            Point b = route.get(i);
            o.lines.add(new int[] { a.x, a.y, b.x, b.y });
        }
        o.posts.addAll(route);
        moving.add(o);
    }

    /** A place the next routes must not touch, but for one that ends there. */
    public void addPlace(Point place) {
        Obstacle o = new Obstacle();
        o.posts.add(place);
        moving.add(o);
    }

    private void addAll(Collection<CircuitElm> elms, List<Obstacle> to) {
        MeasuringTextLayout texts = new MeasuringTextLayout(measurer);
        for (CircuitElm elm : elms) {
            Obstacle o = new Obstacle();
            for (int i = 0; i < elm.getPostCount(); i++) {
                o.posts.add(new Point(elm.getPost(i)));
            }
            if (elm instanceof WireElm) {
                Point a = elm.getPost(0);
                Point b = elm.getPost(1);
                o.lines.add(new int[] { a.x, a.y, b.x, b.y });
            } else {
                o.body = SymbolBody.of(elm);
            }
            addSolid(elm, o);
            if (elm instanceof ScopeElm) {
                o.boxes.add(new double[] { Math.min(elm.getX(), elm.getX2()), Math.min(elm.getY(), elm.getY2()),
                        Math.max(elm.getX(), elm.getX2()), Math.max(elm.getY(), elm.getY2()) });
            }
            if (elm.textLayoutCovered()) {
                int before = texts.getMeasured().size();
                texts.setOwner(elm);
                elm.layoutTexts(texts, false);
                for (MeasuringTextLayout.Measured m : texts.getMeasured().subList(before, texts.getMeasured().size())) {
                    if (m.placement.hasInk() && !m.placement.isLive()) {
                        o.boxes.add(new double[] { m.x1 - TEXT_GAP, m.y1 - TEXT_GAP, m.x2 + TEXT_GAP, m.y2 + TEXT_GAP });
                    }
                }
            }
            to.add(o);
        }
    }

    /**
     * The case of a chip. Of another part with several pins the box around them, less than its drawing
     * to the sides; its two ends stay free, there the pins may be left to the sides.
     */
    private static void addSolid(CircuitElm elm, Obstacle o) {
        Rectangle box = elm.getCase();
        if (box != null) {
            double[] solid = { box.x, box.y, box.x + box.width, box.y + box.height };
            o.solids.add(solid);
            o.boxes.add(grown(solid, WireRouter.CELL, WireRouter.CELL));
        } else if (o.body != null && o.body.kind == SymbolBody.DERIVED) {
            boolean flat = Math.abs(elm.getX2() - elm.getX()) >= Math.abs(elm.getY2() - elm.getY());
            int x = o.body.shrankX ? SymbolBody.LEAD_PX : 0;
            int y = o.body.shrankY ? SymbolBody.LEAD_PX : 0;
            double[] solid = grown(new double[] { o.body.minX, o.body.minY, o.body.maxX, o.body.maxY },
                    flat ? x - 1 : x, flat ? y : y - 1);
            o.solids.add(solid);
            o.boxes.add(grown(solid, flat ? 0 : 2 * WireRouter.CELL, flat ? 2 * WireRouter.CELL : 0));
        }
    }

    private static double[] grown(double[] box, int x, int y) {
        return new double[] { box[0] - x, box[1] - y, box[2] + x, box[3] + y };
    }

    /** @return the ends and corners of a way from a to b, or null when there is none */
    public List<Point> route(Point a, Point b) {
        List<WireElm> none = new ArrayList<>();
        return route(a, none, b, none);
    }

    /**
     * @param fromWires the wires joined with a: the way may start on one of them instead
     * @param toWires   the wires joined with b
     * @return the ends and corners of a way that joins the two, or null when there is none
     */
    public List<Point> route(Point a, Collection<WireElm> fromWires, Point b, Collection<WireElm> toWires) {
        WireRouter router = WireRouter.between(a, b);
        if (router == null) {
            return null;
        }
        for (Obstacle o : fixed) {
            put(o, router);
        }
        for (Obstacle o : moving) {
            put(o, router);
        }
        return router.route(a, linesOf(fromWires), b, linesOf(toWires));
    }

    private static List<int[]> linesOf(Collection<WireElm> wires) {
        List<int[]> result = new ArrayList<>();
        for (WireElm wire : wires) {
            Point a = wire.getPost(0);
            Point b = wire.getPost(1);
            result.add(new int[] { a.x, a.y, b.x, b.y });
        }
        return result;
    }

    private static void put(Obstacle o, WireRouter router) {
        for (Point post : o.posts) {
            router.block(post.x, post.y);
        }
        for (int[] line : o.lines) {
            router.addLine(line[0], line[1], line[2], line[3]);
        }
        for (double[] box : o.solids) {
            router.block(box[0], box[1], box[2], box[3]);
        }
        for (double[] box : o.boxes) {
            router.avoid(box[0], box[1], box[2], box[3], TEXT_COST);
        }
        if (o.body == null || o.body.elm.getCase() != null) {
            return;
        }
        for (double[] line : o.body.lines) {
            router.addLine((int) line[0], (int) line[1], (int) line[2], (int) line[3]);
        }
        router.addSymbol(o.body, NEAR, NEAR_COST);
    }
}
