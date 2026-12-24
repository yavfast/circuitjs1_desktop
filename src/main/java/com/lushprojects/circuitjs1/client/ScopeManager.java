package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.ScopeElm;

public class ScopeManager extends BaseCirSimDelegate {

    // Package-private but with public getters for IO operations
    int scopeCount;
    Scope[] scopes;

    /**
     * Harness diagnostic (PL_AGA Phase 16a, SP_AGA_05_02 "checkLayout changes no state"): per
     * scope and plot, the point count, the sample pointer and a checksum of the min/max samples.
     */
    public String debugGraphState() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < scopeCount; i++) {
            Scope sc = scopes[i];
            sb.append(i).append('[');
            if (sc != null && sc.plots != null) {
                for (ScopePlot p : sc.plots) {
                    double sum = 0;
                    for (int k = 0; p.minValues != null && k < p.minValues.length; k++) {
                        sum += p.minValues[k] + p.maxValues[k];
                    }
                    sb.append(p.scopePointCount).append(':').append(p.ptr).append(':').append(sum).append(';');
                }
            }
            sb.append(']');
        }
        return sb.toString();
    }
    int[] scopeColCount;

    int scopeSelected = -1;
    int scopeMenuSelected = -1;
    int menuScope = -1;

    public ScopeManager(BaseCirSim cirSim, CircuitDocument circuitDocument) {
        super(cirSim, circuitDocument);

        scopes = new Scope[20];
        scopeColCount = new int[20];
        scopeCount = 0;
    }

    /** Get number of scopes for export. */
    public int getScopeCount() {
        return scopeCount;
    }

    /** Set scope count (used during import). */
    public void setScopeCount(int count) {
        this.scopeCount = count;
    }

    /** Get scope at index for export. */
    public Scope getScope(int index) {
        return scopes[index];
    }

    /** Capacity of the docked-scope table; importers must not add scopes beyond it. */
    public int getMaxScopes() {
        return scopes.length;
    }

    /** Set scope at index (used during import). */
    public void setScope(int index, Scope scope) {
        scopes[index] = scope;
    }

    void updateScopes() {
        int i;
        for (i = 0; i < scopeCount; i++)
            scopes[i].setRect(scopes[i].rect);
    }

    int oldScopeCount = -1;

    boolean scopeMenuIsSelected(Scope s) {
        if (scopeMenuSelected < 0)
            return false;
        if (scopeMenuSelected < scopeCount)
            return scopes[scopeMenuSelected] == s;
        return simulator().getNthScopeElm(scopeMenuSelected - scopeCount).elmScope == s;
    }

    // we need to calculate wire currents for every iteration if someone is viewing
    // a wire in the
    // scope. Otherwise we can do it only once per frame.
    boolean canDelayWireProcessing() {
        for (int i = 0; i != scopeCount; i++)
            if (scopes[i].viewingWire())
                return false;
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != simulator.elmList.size(); i++) {
            CircuitElm elm = simulator.elmList.get(i);
            if (elm instanceof ScopeElm && ((ScopeElm) elm).elmScope.viewingWire())
                return false;
        }
        return true;
    }

    void dockScope(CircuitElm ce) {
        if (scopeCount == scopes.length)
            return;
        scopes[scopeCount] = ((ScopeElm) ce).elmScope;
        ((ScopeElm) ce).clearElmScope();
        scopes[scopeCount].position = scopeCount;
        scopeCount++;
    }

    void undockScope(ScopeElm newScope) {
        simulator().elmList.add(newScope);
        newScope.getElementId(); // [SP_AGA_03_02] generated ID on entry
        newScope.setElmScope(scopes[menuScope]);

        int i;
        // remove scope from list. setupScopes() will fix the positions
        for (i = menuScope; i < scopeCount; i++)
            scopes[i] = scopes[i + 1];
        scopeCount--;
    }

    boolean canStackScope(int s) {
        if (scopeCount < 2)
            return false;
        if (s == 0)
            s = 1;
        if (scopes[s].position == scopes[s - 1].position)
            return false;
        return true;
    }

    boolean canCombineScope(int s) {
        return scopeCount >= 2;
    }

    boolean canUnstackScope(int s) {
        if (scopeCount < 2)
            return false;
        if (s == 0)
            s = 1;
        if (scopes[s].position != scopes[s - 1].position) {
            if (s + 1 < scopeCount && scopes[s + 1].position == scopes[s].position) // Allow you to unstack by selecting
                                                                                    // the top scope in the stack
                return true;
            else
                return false;
        }
        return true;
    }

    void stackScope(int s) {
        if (!canStackScope(s))
            return;
        if (s == 0) {
            s = 1;
        }
        scopes[s].position = scopes[s - 1].position;
        for (s++; s < scopeCount; s++)
            scopes[s].position--;

        cirSim.setUnsavedChanges(true);
    }

    void unstackScope(int s) {
        if (!canUnstackScope(s))
            return;
        if (s == 0) {
            s = 1;
        }
        if (scopes[s].position != scopes[s - 1].position) // Allow you to unstack by selecting the top scope in the
                                                          // stack
            s++;
        for (; s < scopeCount; s++)
            scopes[s].position++;

        cirSim.setUnsavedChanges(true);
    }

    void combineScope(int s) {
        if (!canCombineScope(s))
            return;
        if (s == 0) {
            s = 1;
        }
        scopes[s - 1].combine(scopes[s]);
        scopes[s].setElm(null);

        cirSim.setUnsavedChanges(true);
    }

    void stackAll() {
        int i;
        for (i = 0; i != scopeCount; i++) {
            scopes[i].position = 0;
            scopes[i].showMax = scopes[i].showMin = false;
        }

        cirSim.setUnsavedChanges(true);
    }

    void unstackAll() {
        int i;
        for (i = 0; i != scopeCount; i++) {
            scopes[i].position = i;
            scopes[i].showMax = true;
        }

        cirSim.setUnsavedChanges(true);
    }

    void combineAll() {
        int i;
        for (i = scopeCount - 2; i >= 0; i--) {
            scopes[i].combine(scopes[i + 1]);
            scopes[i + 1].setElm(null);
        }

        cirSim.setUnsavedChanges(true);
    }

    void separateAll() {
        int i;
        Scope newscopes[] = new Scope[20];
        int ct = 0;
        for (i = 0; i < scopeCount; i++)
            ct = scopes[i].separate(newscopes, ct);
        scopes = newscopes;
        scopeCount = ct;

        cirSim.setUnsavedChanges(true);
    }

    void addScope(CircuitElm ce) {
        int i;
        for (i = 0; i != scopeCount; i++)
            if (scopes[i].getElm() == null)
                break;
        if (i == scopeCount) {
            if (scopeCount == scopes.length)
                return;
            scopeCount++;
            scopes[i] = new Scope(cirSim, getActiveDocument());
            scopes[i].position = i;
            // handleResize();
        }
        scopes[i].setElm(ce);
        if (i > 0)
            scopes[i].speed = scopes[i - 1].speed;
    }

    /**
     * [SP_AGA_02_04] {@code addScope}: adds an on-screen (docked) scope view of {@code ce}, as
     * "View in Scope" does, in the first free slot.
     *
     * @param value scope value to plot ({@code Scope.VAL_*}), or -1 for the editor's default
     *              plots of the element
     * @return the slot index, or -1 when all slots are used
     */
    public int addScopeView(CircuitElm ce, int value) {
        int i;
        for (i = 0; i != scopeCount; i++) {
            if (scopes[i].getElm() == null) {
                break;
            }
        }
        if (i == scopeCount) {
            if (scopeCount == scopes.length) {
                return -1;
            }
            scopeCount++;
            scopes[i] = new Scope(cirSim, getActiveDocument());
            scopes[i].position = i;
        }
        scopes[i].setElm(ce);
        if (value >= 0) {
            scopes[i].setValue(value, ce);
            scopes[i].applyTraceDefaults(); // the traces are new ones
        }
        if (i > 0) {
            scopes[i].speed = scopes[i - 1].speed;
        }
        return i;
    }

    /** @return the number of free docked-scope slots (unused slots and slots without element) */
    public int getFreeScopeSlots() {
        int free = scopes.length - scopeCount;
        for (int i = 0; i != scopeCount; i++) {
            if (scopes[i].getElm() == null) {
                free++;
            }
        }
        return free;
    }

    /**
     * [SP_AGA_02_04] {@code removeScope} / {@code delete}: removes the plots of {@code ce} from
     * every docked scope; a scope left without plots is removed at once (the remaining scopes
     * close up, as {@link #setupScopes()} would do on the next frame).
     *
     * @return the number of docked scope views that showed {@code ce}
     */
    public int removeScopeViews(CircuitElm ce) {
        int affected = 0;
        for (int i = 0; i < scopeCount; i++) {
            Scope s = scopes[i];
            boolean shows = false;
            for (int p = s.plots.size() - 1; p >= 0; p--) {
                if (s.plots.get(p).elm == ce) {
                    s.plots.remove(p);
                    shows = true;
                }
            }
            if (!shows) {
                continue;
            }
            affected++;
            if (s.plots.isEmpty()) {
                for (int j = i; j < scopeCount - 1; j++) {
                    scopes[j] = scopes[j + 1];
                }
                scopes[scopeCount - 1] = null;
                scopeCount--;
                i--;
            } else {
                s.calcVisiblePlots();
                s.resetGraph();
            }
        }
        return affected;
    }

    void addToScope(int n, CircuitElm ce) {
        CircuitSimulator simulator = simulator();
        if (n < scopeCount + simulator.countScopeElms()) {
            if (n < scopeCount)
                scopes[n].addElm(ce);
            else
                simulator.getNthScopeElm(n - scopeCount).elmScope.addElm(ce);
        }
    }

    void setupScopes() {
        int i;
        boolean layoutChanged = false;
        // check scopes to make sure the elements still exist, and remove
        // unused scopes/columns
        int pos = -1;
        for (i = 0; i < scopeCount; i++) {
            if (scopes[i].needToRemove()) {
                int j;
                for (j = i; j != scopeCount; j++)
                    scopes[j] = scopes[j + 1];
                scopeCount--;
                i--;
                layoutChanged = true;
                continue;
            }
            if (scopes[i].position > pos + 1)
                scopes[i].position = pos + 1;
            pos = scopes[i].position;
        }
        while (scopeCount > 0 && scopes[scopeCount - 1].getElm() == null)
            scopeCount--;
        CircuitRenderer renderer = renderer();
        int h = renderer.canvasHeight - renderer.circuitArea.height;
        pos = 0;
        for (i = 0; i != scopeCount; i++)
            scopeColCount[i] = 0;
        for (i = 0; i != scopeCount; i++) {
            pos = Math.max(scopes[i].position, pos);
            scopeColCount[scopes[i].position]++;
        }
        int colct = pos + 1;
        int iw = CirSim.INFO_WIDTH;
        if (colct <= 2)
            iw = iw * 3 / 2;
        int w = (renderer.canvasWidth - iw) / colct;
        int marg = 10;
        if (w < marg * 2)
            w = marg * 2;
        pos = -1;
        int colh = 0;
        int row = 0;
        int speed = 0;
        for (i = 0; i != scopeCount; i++) {
            Scope s = scopes[i];
            if (s.position > pos) {
                pos = s.position;
                colh = h / scopeColCount[pos];
                row = 0;
                speed = s.speed;
            }
            s.stackCount = scopeColCount[pos];
            if (s.speed != speed) {
                s.speed = speed;
                s.resetGraph();
            }
            Rectangle r = new Rectangle(pos * w, renderer.canvasHeight - h + colh * row, w - marg, colh);
            row++;
            if (!r.equals(s.rect)) {
                s.setRect(r);
                layoutChanged = true;
            }
        }
        if (oldScopeCount != scopeCount) {
            renderer.setCircuitArea();
            oldScopeCount = scopeCount;
            layoutChanged = true;
        }
        // setupScopes() runs inside render(); an unconditional repaint() here queued a second
        // full render on every frame. Re-render only when the scope layout actually changed.
        if (layoutChanged)
            cirSim.repaint();
    }

}
