package com.lushprojects.circuitjs1.client;

/**
 * [SP_UND_02_07] The history steps of a bar that changes the circuit: a drag is one step, clicks and
 * wheel notches less than a second apart are one step too.
 */
public class BarStep {
    private static final int PAUSE_MS = 1000;

    private UndoManager.EditStep step = new UndoManager.EditStep();
    private int drag;
    private double changedAt;

    public void run(CircuitEditor editor, Scrollbar bar, Runnable action) {
        double now = System.currentTimeMillis();
        boolean goesOn = bar.dragging ? bar.dragCount == drag : now - changedAt < PAUSE_MS;
        changedAt = now;
        drag = bar.dragCount;
        if (goesOn && editor.isNewestStep(step)) {
            action.run(); // no look at the circuit for each move of the mouse
            return;
        }
        step = new UndoManager.EditStep();
        editor.edit(step, action);
    }
}
