package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * [SP_EDI_02_15] Finds an upright way for a wire between two places: short, with few turns, off what
 * is blocked and never along another line. Works on the lattice of half cells and knows no circuit.
 */
final class WireRouter {

    /** The lattice of the places a wire may turn at, in pixels. */
    static final int CELL = 8;
    /** Free lattice places kept around the two ends. */
    private static final int MARGIN = 30;
    private static final int MAX_PLACES = 1 << 20;

    private static final int HORIZONTAL = 1;
    private static final int VERTICAL = 2;
    private static final int BLOCKED = 4;
    /** On a slanted line: it may be crossed, but a corner here would touch it. */
    private static final int NO_TURN = 8;

    private static final int STEP_COST = 2;
    private static final int TURN_COST = 16;
    private static final int CROSS_COST = 4;

    private static final int[] DX = { 1, 0, -1, 0 };
    private static final int[] DY = { 0, 1, 0, -1 };

    private final int left, top, cols, rows;
    private final int[] marks;
    private final int[] costs;

    /** Open places of the search, the cheapest first. */
    private static final class Heap {
        private int[] keys = new int[256];
        private int[] states = new int[256];
        private int size;

        void add(int key, int state) {
            if (size == keys.length) {
                int[] k = new int[2 * size];
                int[] s = new int[2 * size];
                for (int i = 0; i < size; i++) {
                    k[i] = keys[i];
                    s[i] = states[i];
                }
                keys = k;
                states = s;
            }
            int i = size++;
            while (i > 0 && keys[(i - 1) / 2] > key) {
                keys[i] = keys[(i - 1) / 2];
                states[i] = states[(i - 1) / 2];
                i = (i - 1) / 2;
            }
            keys[i] = key;
            states[i] = state;
        }

        /** @return the state with the lowest key, taken out */
        int poll() {
            int first = states[0];
            int key = keys[--size];
            int state = states[size];
            int i = 0;
            while (2 * i + 1 < size) {
                int child = 2 * i + 1;
                if (child + 1 < size && keys[child + 1] < keys[child]) {
                    child++;
                }
                if (keys[child] >= key) {
                    break;
                }
                keys[i] = keys[child];
                states[i] = states[child];
                i = child;
            }
            keys[i] = key;
            states[i] = state;
            return first;
        }
    }

    private WireRouter(int left, int top, int cols, int rows) {
        this.left = left;
        this.top = top;
        this.cols = cols;
        this.rows = rows;
        marks = new int[cols * rows];
        costs = new int[cols * rows];
    }

    /** @return a router for wires from a to b, or null when an end is off the lattice or they are too far apart */
    static WireRouter between(Point a, Point b) {
        if (!isOnLattice(a.x) || !isOnLattice(a.y) || !isOnLattice(b.x) || !isOnLattice(b.y)) {
            return null;
        }
        int left = Math.min(a.x, b.x) / CELL - MARGIN;
        int top = Math.min(a.y, b.y) / CELL - MARGIN;
        int cols = Math.max(a.x, b.x) / CELL + MARGIN - left + 1;
        int rows = Math.max(a.y, b.y) / CELL + MARGIN - top + 1;
        return (double) cols * rows > MAX_PLACES ? null : new WireRouter(left, top, cols, rows);
    }

    private static boolean isOnLattice(int value) {
        return value % CELL == 0;
    }

    /** @return the index of the place, or -1 when it is off the lattice or outside */
    private int indexOf(int x, int y) {
        if (!isOnLattice(x) || !isOnLattice(y)) {
            return -1;
        }
        int col = x / CELL - left;
        int row = y / CELL - top;
        return col < 0 || row < 0 || col >= cols || row >= rows ? -1 : row * cols + col;
    }

    private void mark(int x, int y, int bits) {
        int index = indexOf(x, y);
        if (index >= 0) {
            marks[index] |= bits;
        }
    }

    /** No wire passes this place. */
    void block(int x, int y) {
        mark(x, y, BLOCKED);
    }

    /** No wire passes the box, its border included. */
    void block(double x1, double y1, double x2, double y2) {
        fill(x1, y1, x2, y2, BLOCKED, 0);
    }

    /** A wire passes the places within the box only when the way around is longer. */
    void avoid(double x1, double y1, double x2, double y2, int cost) {
        fill(x1, y1, x2, y2, 0, cost);
    }

    private void fill(double x1, double y1, double x2, double y2, int bits, int cost) {
        int row2 = Math.min(rows - 1, (int) Math.floor(y2 / CELL) - top);
        int col2 = Math.min(cols - 1, (int) Math.floor(x2 / CELL) - left);
        for (int row = Math.max(0, (int) Math.ceil(y1 / CELL) - top); row <= row2; row++) {
            for (int col = Math.max(0, (int) Math.ceil(x1 / CELL) - left); col <= col2; col++) {
                marks[row * cols + col] |= bits;
                costs[row * cols + col] += cost;
            }
        }
    }

    /** No wire passes the symbol, and one beside it, closer than gap, pays the cost. */
    void addSymbol(SymbolBody body, int gap, int cost) {
        int row2 = Math.min(rows - 1, (int) Math.floor((body.by1 + gap) / CELL) - top);
        int col2 = Math.min(cols - 1, (int) Math.floor((body.bx1 + gap) / CELL) - left);
        for (int row = Math.max(0, (int) Math.ceil((body.by0 - gap) / CELL) - top); row <= row2; row++) {
            for (int col = Math.max(0, (int) Math.ceil((body.bx0 - gap) / CELL) - left); col <= col2; col++) {
                int x = (col + left) * CELL;
                int y = (row + top) * CELL;
                if (body.inSymbol(x, y)) {
                    marks[row * cols + col] |= BLOCKED;
                } else if (body.inSymbol(x - gap, y) || body.inSymbol(x + gap, y) || body.inSymbol(x, y - gap)
                        || body.inSymbol(x, y + gap)) {
                    costs[row * cols + col] += cost;
                }
            }
        }
    }

    /** A line of a wire or a lead: a wire may cross it, but neither runs along it nor turns on it. */
    void addLine(int x1, int y1, int x2, int y2) {
        int bits = y1 == y2 ? HORIZONTAL : x1 == x2 ? VERTICAL : NO_TURN;
        int length = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        // from lattice place to lattice place along the longer side
        boolean flat = Math.abs(x2 - x1) >= Math.abs(y2 - y1);
        int from = flat ? Math.min(x1, x2) : Math.min(y1, y2);
        int first = from + ((-from % CELL) + CELL) % CELL;
        for (int at = first; at <= from + length; at += CELL) {
            double part = length == 0 ? 0 : (double) (at - (flat ? x1 : y1)) / (flat ? x2 - x1 : y2 - y1);
            double other = flat ? y1 + part * (y2 - y1) : x1 + part * (x2 - x1);
            int whole = (int) Math.round(other);
            if (Math.abs(other - whole) < 1e-6) {
                mark(flat ? at : whole, flat ? whole : at, bits);
            }
        }
    }

    /**
     * @return the ends and corners of the way, or null when there is none. Whole cells are tried first;
     *         half cells when the ends need them or nothing else gets through
     */
    List<Point> route(Point a, Point b) {
        List<int[]> none = new ArrayList<>();
        return route(a, none, b, none);
    }

    /**
     * @param fromWires the wires joined with a, {x1, y1, x2, y2}: the way may start anywhere on them
     * @param toWires   the same for b, where it may end
     */
    List<Point> route(Point a, List<int[]> fromWires, Point b, List<int[]> toWires) {
        int start = indexOf(a.x, a.y);
        boolean[] starts = placesOn(fromWires);
        boolean[] goals = placesOn(toWires);
        starts[start] = true;
        goals[indexOf(b.x, b.y)] = true;
        boolean[] wholeStarts = new boolean[marks.length];
        boolean[] wholeGoals = new boolean[marks.length];
        for (int i = 0; i < marks.length; i++) {
            if (starts[i] && goals[i]) {
                return null;
            }
            boolean whole = (i % cols - start % cols) % 2 == 0 && (i / cols - start / cols) % 2 == 0;
            wholeStarts[i] = whole && starts[i];
            wholeGoals[i] = whole && goals[i];
        }
        List<Point> result = search(wholeStarts, wholeGoals, 2);
        return result != null ? result : search(starts, goals, 1);
    }

    /** The ends of the wires, and the places between where nothing else is: there a wire can be joined. */
    private boolean[] placesOn(List<int[]> wires) {
        boolean[] result = new boolean[marks.length];
        for (int[] w : wires) {
            for (int i = 0; i < 4; i += 2) {
                int end = indexOf(w[i], w[i + 1]);
                if (end >= 0) {
                    result[end] = true;
                }
            }
            if (w[0] != w[2] && w[1] != w[3]) {
                continue;
            }
            int along = w[1] == w[3] ? HORIZONTAL : VERTICAL;
            for (int x = Math.min(w[0], w[2]); x <= Math.max(w[0], w[2]); x += CELL) {
                for (int y = Math.min(w[1], w[3]); y <= Math.max(w[1], w[3]); y += CELL) {
                    int place = indexOf(x, y);
                    if (place >= 0 && marks[place] == along) {
                        result[place] = true;
                    }
                }
            }
        }
        return result;
    }

    /** A* over places with the direction of arrival; the distance never overestimates the cost. */
    private List<Point> search(boolean[] starts, boolean[] goals, int stride) {
        int[] box = { cols, rows, -1, -1 };
        for (int i = 0; i < goals.length; i++) {
            if (goals[i]) {
                box[0] = Math.min(box[0], i % cols);
                box[1] = Math.min(box[1], i / cols);
                box[2] = Math.max(box[2], i % cols);
                box[3] = Math.max(box[3], i / cols);
            }
        }
        if (box[2] < 0 || !isReachable(starts, goals, stride)) {
            return null;
        }
        int[] best = new int[marks.length * 4];
        int[] cameFrom = new int[marks.length * 4];
        Heap open = new Heap();
        for (int start = 0; start < starts.length; start++) {
            for (int dir = 0; starts[start] && dir < 4; dir++) {
                cameFrom[start * 4 + dir] = -1;
                best[start * 4 + dir] = 1;
                open.add(distance(start, box), start * 4 + dir);
            }
        }
        boolean[] done = new boolean[marks.length * 4];
        while (open.size > 0) {
            int state = open.poll();
            if (done[state]) {
                continue;
            }
            done[state] = true;
            int place = state / 4;
            int dir = state % 4;
            if (goals[place]) {
                return corners(cameFrom, state);
            }
            for (int next = 0; next < 4; next++) {
                boolean turns = next != dir;
                if (turns && (starts[place] || (next + 2) % 4 == dir || (marks[place] & NO_TURN) != 0)) {
                    continue; // every direction starts on its own
                }
                int to = place;
                int cost = best[state] + (turns ? TURN_COST : 0);
                for (int i = 0; i < stride && to >= 0; i++) {
                    int from = to;
                    to = pass(from, next, starts, goals);
                    if (to >= 0 && !goals[to]) {
                        cost += costs[to] + ((marks[to] & (HORIZONTAL | VERTICAL)) != 0 ? CROSS_COST : 0);
                    }
                    cost += STEP_COST;
                }
                if (to < 0) {
                    continue;
                }
                int reached = to * 4 + next;
                if (!done[reached] && (best[reached] == 0 || cost < best[reached])) {
                    best[reached] = cost;
                    cameFrom[reached] = state;
                    open.add(cost + distance(to, box), reached);
                }
            }
        }
        return null;
    }

    /**
     * Goes back from the goals over all places, turns not looked at: fast, where the search would go
     * through the whole region for an end that is closed in.
     *
     * @return false when there is no way
     */
    private boolean isReachable(boolean[] starts, boolean[] goals, int stride) {
        boolean[] seen = new boolean[marks.length];
        int[] queue = new int[marks.length];
        int size = 0;
        for (int i = 0; i < goals.length; i++) {
            if (goals[i]) {
                seen[i] = true;
                queue[size++] = i;
            }
        }
        for (int at = 0; at < size; at++) {
            for (int dir = 0; dir < 4; dir++) {
                int from = queue[at];
                for (int i = 0; i < stride && from >= 0; i++) {
                    int to = from;
                    int col = to % cols - DX[dir];
                    int row = to / cols - DY[dir];
                    from = col < 0 || row < 0 || col >= cols || row >= rows ? -1 : row * cols + col;
                    if (from >= 0 && pass(from, dir, starts, goals) != to) {
                        from = -1;
                    }
                }
                if (from >= 0 && !seen[from]) {
                    if (starts[from]) {
                        return true;
                    }
                    seen[from] = true;
                    queue[size++] = from;
                }
            }
        }
        return false;
    }

    /** @return the neighbour place in this direction, or -1 when a wire cannot get there */
    private int pass(int from, int dir, boolean[] starts, boolean[] goals) {
        int col = from % cols + DX[dir];
        int row = from / cols + DY[dir];
        if (col < 0 || row < 0 || col >= cols || row >= rows) {
            return -1;
        }
        int to = row * cols + col;
        int along = dir % 2 == 0 ? HORIZONTAL : VERTICAL;
        // the ends are pins or lie on a wire: what is there does not count
        if (!starts[from] && (marks[from] & along) != 0 || !goals[to] && (marks[to] & (along | BLOCKED)) != 0) {
            return -1;
        }
        return to;
    }

    /** @return the least cost from the place to the box {left, top, right, bottom} */
    private int distance(int place, int[] box) {
        int col = place % cols;
        int row = place / cols;
        return STEP_COST * (Math.max(0, Math.max(box[0] - col, col - box[2])) + Math.max(0, Math.max(box[1] - row, row - box[3])));
    }

    private List<Point> corners(int[] cameFrom, int last) {
        List<Point> result = new ArrayList<>();
        int dir = -1;
        for (int state = last; state >= 0; state = cameFrom[state]) {
            // the direction of arrival changes at the place where the way turned
            if (state % 4 != dir || cameFrom[state] < 0) {
                result.add(placeOf(state / 4));
            }
            dir = state % 4;
        }
        Collections.reverse(result);
        return result;
    }

    private Point placeOf(int index) {
        return new Point((index % cols + left) * CELL, (index / cols + top) * CELL);
    }
}
