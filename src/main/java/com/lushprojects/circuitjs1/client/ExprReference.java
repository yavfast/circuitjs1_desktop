package com.lushprojects.circuitjs1.client;

/**
 * [SP_EXP_02_08] A quantity an expression reads by name: {@code v(name)}, the voltage of a labeled
 * node or a voltmeter, or {@code i(name)}, the current of an ammeter. The owner of the expression
 * finds what the name means.
 */
public class ExprReference {
    public final String name;
    public final boolean current;

    ExprReference(String name, boolean current) {
        this.name = name;
        this.current = current;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ExprReference && ((ExprReference) o).current == current && ((ExprReference) o).name.equals(name);
    }

    @Override
    public int hashCode() {
        return name.hashCode() * 2 + (current ? 1 : 0);
    }

    /** @return the reference as an expression writes it */
    @Override
    public String toString() {
        return (current ? "i(" : "v(") + name + ")";
    }
}
