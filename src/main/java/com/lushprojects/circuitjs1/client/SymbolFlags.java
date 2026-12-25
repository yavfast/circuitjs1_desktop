package com.lushprojects.circuitjs1.client;

/**
 * [SP_ETR_02_05] The look that all transistors and all MOSFETs of one circuit share, as flag bits
 * of their classes: {@code TransistorElm.FLAG_CIRCLE}; {@code MosfetElm.FLAG_DIGITAL} and
 * {@code FLAG_HIDE_BULK}. An element takes them in {@code setPoints()}.
 */
public final class SymbolFlags {
    public int transistor;
    public int mosfet;

    public SymbolFlags copy() {
        SymbolFlags c = new SymbolFlags();
        c.set(this);
        return c;
    }

    public void set(SymbolFlags other) {
        transistor = other.transistor;
        mosfet = other.mosfet;
    }
}
