package com.lushprojects.circuitjs1.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** [SP_SHM_02_06] The loading rule of the two-tier model catalogue. */
class ModelCatalogueTest {

    private static final class Model implements CatalogueModel {
        String name;
        String value;

        Model(String name, String value) {
            this.name = name;
            this.value = value;
        }

        @Override
        public String dump() {
            return modelLine();
        }

        @Override
        public boolean isDumped() {
            return false;
        }

        @Override
        public String modelLine() {
            return "34 " + name + " " + value;
        }

        @Override
        public void undump(StringTokenizer st) {
            value = st.nextToken();
        }

        @Override
        public String getCatalogueName() {
            return name;
        }

        @Override
        public void setCatalogueName(String name) {
            this.name = name;
        }
    }

    private final ModelCatalogue<Model> catalogue = new ModelCatalogue<>("diode");
    private final CircuitModels a = new CircuitModels();
    private final CircuitModels b = new CircuitModels();

    @AfterEach
    void unbind() {
        CircuitModels.bind(null);
    }

    /** Loads one definition into {@code circuit} as a load of that mode; returns what stands for it. */
    private Model load(CircuitModels circuit, CircuitModels.Mode mode, boolean linkable, String name, String value) {
        CircuitModels.Load load = circuit.beginLoad(mode);
        try {
            if (mode == CircuitModels.Mode.CIRCUIT) {
                CircuitModels.replaceContent(null);
            }
            return catalogue.load(name, new Model(name, value), linkable);
        } finally {
            load.end();
        }
    }

    private Model open(CircuitModels circuit, String name, String value) {
        return load(circuit, CircuitModels.Mode.CIRCUIT, true, name, value);
    }

    private Model paste(CircuitModels circuit, String name, String value) {
        return load(circuit, CircuitModels.Mode.PASTE, true, name, value);
    }

    private String valueIn(CircuitModels circuit, String name) {
        CircuitModels before = CircuitModels.bind(circuit);
        try {
            Model m = catalogue.get(name);
            return m == null ? null : m.value;
        } finally {
            CircuitModels.bind(before);
        }
    }

    @Test
    void twoCircuitsKeepTheirOwnModelOfOneName() {
        open(a, "m", "1");
        open(b, "m", "2");
        assertEquals("1", valueIn(a, "m"));
        assertEquals("2", valueIn(b, "m"));
        assertNull(valueIn(null, "m"));
    }

    @Test
    void anEqualDefinitionSharesTheSessionsModel() {
        Model shared = new Model("m", "1");
        catalogue.putSession("m", shared);
        assertSame(shared, open(a, "m", "1"));
        assertTrue(a.isEmpty());
        shared.value = "5"; // edited in a dialog
        assertEquals("5", valueIn(a, "m"));
    }

    @Test
    void aDifferentDefinitionLeavesTheSessionsModel() {
        Model shared = new Model("m", "1");
        catalogue.putSession("m", shared);
        assertNotSame(shared, open(a, "m", "2"));
        assertEquals("1", shared.value);
        assertEquals("2", valueIn(a, "m"));
        assertEquals("1", valueIn(b, "m"));
    }

    @Test
    void anEqualDefinitionThatIsNotLinkableBecomesTheCircuitsOwn() {
        Model shared = new Model("m", "1");
        catalogue.putSession("m", shared);
        Model own = load(a, CircuitModels.Mode.CIRCUIT, false, "m", "1");
        assertNotSame(shared, own);
        assertSame(own, a.entry("diode", "m"));
    }

    @Test
    void replacedContentTakesItsModelsAlong() {
        open(a, "old", "1");
        open(a, "m", "2");
        assertNull(valueIn(a, "old"));
        assertEquals("2", valueIn(a, "m"));
    }

    @Test
    void aPastedDefinitionThatDiffersGetsAFreeName() {
        Model own = open(a, "m", "1");
        CircuitModels.Load load = a.beginLoad(CircuitModels.Mode.PASTE);
        try {
            Model pasted = catalogue.load("m", new Model("m", "2"), true);
            assertEquals("m-2", pasted.name);
            assertEquals("m-2", CircuitModels.loadedName("diode", "m"));
            assertEquals("m", CircuitModels.loadedName("transistor", "m"));
            assertSame(pasted, catalogue.load("m", new Model("m", "2"), true));
        } finally {
            load.end();
        }
        assertEquals("m", CircuitModels.loadedName("diode", "m"));
        assertEquals("1", own.value);
        assertEquals("m-2", paste(a, "m", "2").name); // a second paste adds nothing
        assertEquals(2, a.entries("diode").size());
        assertEquals("m-3", paste(a, "m", "3").name);
    }

    /** The clipboard of a circuit that already holds a renamed model has both names. */
    @Test
    void pastedDefinitionsNeverOverwriteEachOther() {
        for (String[] order : new String[][] { { "m", "m-2" }, { "m-2", "m" } }) {
            CircuitModels circuit = new CircuitModels();
            open(circuit, "m", "1");
            CircuitModels.Load load = circuit.beginLoad(CircuitModels.Mode.PASTE);
            try {
                for (String name : order) {
                    catalogue.load(name, new Model(name, "pasted-" + name), true);
                }
                for (String name : order) {
                    assertEquals("pasted-" + name, catalogue.get(CircuitModels.loadedName("diode", name)).value);
                }
            } finally {
                load.end();
            }
            assertEquals("1", valueIn(circuit, "m"));
            assertEquals(3, circuit.entries("diode").size());
        }
    }

    @Test
    void aDefinitionAfterAnElementThatUsedTheSessionsModelIsLate() {
        catalogue.putSession("m", new Model("m", "1"));
        CircuitModels.Load load = a.beginLoad(CircuitModels.Mode.CIRCUIT);
        try {
            catalogue.load("n", new Model("n", "2"), true);
            CircuitModels.loadedName("diode", "n");
            CircuitModels.loadedName("diode", "m");
            catalogue.load("m", new Model("m", "1"), true);
            assertFalse(load.isLate()); // equal: the element has the right model
            catalogue.load("m", new Model("m", "2"), true);
            assertTrue(load.isLate());
        } finally {
            load.end();
        }
    }

    @Test
    void aPastedDefinitionThatIsEqualOrNewKeepsItsName() {
        Model own = open(a, "m", "1");
        assertSame(own, paste(a, "m", "1"));
        assertEquals("n", paste(a, "n", "2").name);
        assertEquals("2", valueIn(a, "n"));
        assertNull(valueIn(null, "n"));
    }

    @Test
    void aDefinitionAfterItsElementUpdatesTheElementsModel() {
        CircuitModels.Load load = a.beginLoad(CircuitModels.Mode.PASTE);
        try {
            Model fallback = new Model("m", "0");
            catalogue.create("m", fallback);
            assertSame(fallback, catalogue.load("m", new Model("m", "2"), true));
            assertEquals("2", fallback.value);
        } finally {
            load.end();
        }
        assertNull(valueIn(null, "m"));
    }

    @Test
    void anAgentsImportDefinesSessionModels() {
        load(a, CircuitModels.Mode.SESSION, true, "m", "1");
        assertTrue(a.isEmpty());
        assertEquals("1", valueIn(b, "m"));
    }

    @Test
    void aRejectedLoadPutsBothTiersBack() {
        Model shared = new Model("s", "1");
        catalogue.putSession("s", shared);
        Model own = open(a, "m", "1");
        List<Runnable> restorers = new ArrayList<>();
        CircuitModels.Load load = a.beginLoad(CircuitModels.Mode.CIRCUIT);
        try {
            CircuitModels.replaceContent(restorers::add);
            for (String name : new String[] { "m", "s", "new" }) {
                restorers.add(catalogue.restorer(name));
                catalogue.load(name, new Model(name, "9"), true);
            }
        } finally {
            load.end();
        }
        for (int i = restorers.size() - 1; i >= 0; i--) {
            restorers.get(i).run();
        }
        assertSame(own, a.entry("diode", "m"));
        assertEquals("1", own.value);
        assertEquals("1", valueIn(a, "s"));
        assertNull(a.entry("diode", "s"));
        assertNull(valueIn(a, "new"));
    }

    @Test
    void aSnapshotPutsNamesAndValuesBack() {
        Model own = open(a, "m", "1");
        CircuitModels.Snapshot before = a.snapshot();
        assertTrue(before.sameModels(a.snapshot()));
        CircuitModels.bind(a);
        catalogue.register("renamed", own);
        own.name = "renamed";
        own.value = "2";
        CircuitModels.Snapshot after = a.snapshot();
        assertFalse(before.sameModels(after));
        before.restore();
        assertEquals("34 m 1", catalogue.get("m").modelLine());
        assertNull(catalogue.get("renamed"));
        after.restore();
        assertEquals("34 renamed 2", catalogue.get("renamed").modelLine());
    }

    @Test
    void loadsNestAndPutTheBoundCircuitBack() {
        CircuitModels.bind(b);
        CircuitModels.Load outer = a.beginLoad(CircuitModels.Mode.PASTE);
        CircuitModels.Load inner = b.beginLoad(CircuitModels.Mode.CIRCUIT);
        assertSame(b, CircuitModels.bound());
        inner.end();
        assertSame(a, CircuitModels.bound());
        assertSame(outer, CircuitModels.load());
        outer.end();
        assertSame(b, CircuitModels.bound());
        assertNull(CircuitModels.load());
    }

    @Test
    void aReplacedNameIsVisibleInTheCircuitThatReplacedIt() {
        open(a, "m", "1");
        CircuitModels.bind(a);
        Model made = new Model("m", "2");
        catalogue.register("m", made);
        assertSame(made, catalogue.get("m"));
        assertFalse(catalogue.isCircuitEntry(made));
        assertNotNull(catalogue.sessionEntry("m"));
        assertEquals("m-2", catalogue.freeName("m"));
        assertEquals("x", catalogue.freeName("x"));
    }
}
