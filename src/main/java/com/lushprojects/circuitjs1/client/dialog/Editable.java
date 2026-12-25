package com.lushprojects.circuitjs1.client.dialog;

public interface Editable {
    EditInfo getEditInfo(int n);

    void setEditValue(int n, EditInfo ei);

    /**
     * The number of the row that follows row {@code n}; the first is 0, and one without {@link #getEditInfo} is the
     * end. Sliders are saved with the number of a row, so a row that not every state of the element has may keep a
     * number of its own.
     */
    default int getRowAfter(int n) {
        return n + 1;
    }
}
