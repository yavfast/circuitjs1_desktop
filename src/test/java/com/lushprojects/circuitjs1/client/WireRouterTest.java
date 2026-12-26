package com.lushprojects.circuitjs1.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** [SP_EDI_02_15] The way of a wire between two places. */
class WireRouterTest {

    private static final Point A = new Point(-32, 0);
    private static final Point B = new Point(160, 0);

    private static String text(List<Point> route) {
        StringBuilder sb = new StringBuilder();
        for (Point p : route) {
            sb.append(p.x).append(',').append(p.y).append(' ');
        }
        return sb.toString().trim();
    }

    @Test
    void straightAndOneCorner() {
        assertEquals("-32,0 160,0", text(WireRouter.between(A, B).route(A, B)));
        Point c = new Point(160, 96);
        assertEquals(3, WireRouter.between(A, c).route(A, c).size());
    }

    @Test
    void goesAroundABlockedPlace() {
        WireRouter router = WireRouter.between(A, B);
        router.block(64, 0);
        router.block(64, 16);
        List<Point> route = router.route(A, B);
        assertEquals(4, route.size());
        assertEquals(-16, route.get(1).y);
    }

    @Test
    void crossesALineButRunsNotAlongIt() {
        WireRouter router = WireRouter.between(A, B);
        router.addLine(64, -160, 64, 160);
        assertEquals("-32,0 160,0", text(router.route(A, B)));
        router.addLine(80, 0, 32, 0);
        assertEquals(4, router.route(A, B).size());
    }

    @Test
    void startsOnALine() {
        Point c = new Point(-32, 96);
        WireRouter router = WireRouter.between(A, c);
        router.addLine(-96, 0, 96, 0);
        assertEquals("-32,0 -32,96", text(router.route(A, c)));
    }

    @Test
    void halfCellsWhenNeeded() {
        Point c = new Point(160, 8);
        assertEquals(3, WireRouter.between(A, c).route(A, c).size());
        WireRouter router = WireRouter.between(A, B);
        for (int y = -400; y <= 400; y += 8) {
            if (y != 8) {
                router.block(64, y);
            }
        }
        assertEquals(8, router.route(A, B).get(1).y);
    }

    @Test
    void noCornerOnASlantedLine() {
        Point c = new Point(48, 48);
        WireRouter router = WireRouter.between(new Point(0, 0), c);
        router.addLine(80, 32, 32, -16); // through 48,0
        router.addLine(-16, 32, 16, 64); // through 0,48
        assertEquals(4, router.route(new Point(0, 0), c).size());
    }

    @Test
    void closedInOrOffTheLattice() {
        WireRouter router = WireRouter.between(A, B);
        for (int[] d : new int[][] { { 8, 0 }, { -8, 0 }, { 0, 8 }, { 0, -8 } }) {
            router.block(B.x + d[0], B.y + d[1]);
        }
        assertNull(router.route(A, B));
        assertNull(WireRouter.between(new Point(3, 0), B));
        assertNull(WireRouter.between(A, new Point(65536, 65536)));
    }

    @Test
    void joinsTheWiresOfAnEnd() {
        Point c = new Point(320, 96);
        WireRouter router = WireRouter.between(A, c);
        int[] wire = { 0, 96, 320, 96 };
        router.addLine(wire[0], wire[1], wire[2], wire[3]);
        router.addLine(0, 0, 0, 200); // another one crosses it at its end
        List<int[]> wires = Collections.singletonList(wire);
        List<int[]> none = Collections.emptyList();
        assertEquals("-32,0 -32,96 0,96", text(router.route(A, none, c, wires)));
        // a pin on the wire without a contact is no place to join
        router = WireRouter.between(new Point(64, 0), c);
        router.addLine(wire[0], wire[1], wire[2], wire[3]);
        assertEquals("64,0 64,96", text(router.route(new Point(64, 0), none, c, wires)));
        router.block(64, 96);
        assertEquals(3, router.route(new Point(64, 0), none, c, wires).size());
    }
}
