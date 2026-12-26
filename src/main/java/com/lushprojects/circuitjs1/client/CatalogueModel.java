package com.lushprojects.circuitjs1.client;

/**
 * [SP_SHM_01_05] What a {@link ModelCatalogue} needs from a named model: its definition as the
 * model line of the text format, and its name.
 */
public interface CatalogueModel {

    /** @return the model line {@code dump()} writes, without marking the model exported */
    String modelLine();

    /** @return the model line; the running export has written it then */
    String dump();

    /** @return true when the running export has written this model */
    boolean isDumped();

    /**
     * Takes the values of a model line in place.
     *
     * @param st the fields of the line after its name
     */
    void undump(StringTokenizer st);

    /**
     * [SP_SHM_02_06] Equal definitions: the same model line. A subcircuit without a sheet is also
     * equal to the one that has it.
     */
    default boolean isSameAs(CatalogueModel other) {
        return modelLine().equals(other.modelLine());
    }

    /** Takes from an equal definition what this one lacks: the sheet of a subcircuit. */
    default void completeFrom(CatalogueModel equal) {
    }

    String getCatalogueName();

    /** Changes the name only; the catalogue entry is the caller's. */
    void setCatalogueName(String name);
}
