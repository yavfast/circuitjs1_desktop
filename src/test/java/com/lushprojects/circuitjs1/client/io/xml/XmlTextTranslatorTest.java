package com.lushprojects.circuitjs1.client.io.xml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

/** [SP_IOF_02_07] The lines a circuit of Falstad 4.0+ becomes. */
class XmlTextTranslatorTest {

    private static final class DomNode implements XmlNode {
        private final Element element;

        DomNode(Element element) {
            this.element = element;
        }

        @Override
        public String tag() {
            return element.getTagName();
        }

        @Override
        public String attribute(String name) {
            return element.hasAttribute(name) ? element.getAttribute(name) : null;
        }

        @Override
        public List<String> attributeNames() {
            List<String> names = new ArrayList<>();
            for (int i = 0; i < element.getAttributes().getLength(); i++) {
                names.add(element.getAttributes().item(i).getNodeName());
            }
            return names;
        }

        @Override
        public List<XmlNode> children() {
            List<XmlNode> children = new ArrayList<>();
            for (Node n = element.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (n instanceof Element) {
                    children.add(new DomNode((Element) n));
                }
            }
            return children;
        }

        @Override
        public String text() {
            StringBuilder sb = new StringBuilder();
            for (Node n = element.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (n.getNodeType() == Node.TEXT_NODE) {
                    sb.append(n.getNodeValue());
                }
            }
            return sb.toString().trim();
        }
    }

    private static XmlTextTranslator.Result translate(String body, boolean paste) {
        try {
            Element root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new InputSource(new StringReader("<cir f=\"1\" ts=\"1e-6\">" + body + "</cir>"))).getDocumentElement();
            return XmlTextTranslator.translate(new DomNode(root), name -> name.equals("~known") ? "0\\s5" : null, paste);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void analogElements() {
        becomes("<AnalogMux x=\"576 320 640 320\" f=\"2\" sb=\"3\" ron=\"50\" rof=\"1e9\" thr=\"1.5\"/>",
                "440 576 320 640 320 2 3 50 1e9 1.5");
        becomes("<Gyrator x=\"0 0 96 0\" f=\"0\"/><Gyrator x=\"0 0 96 0\" f=\"16\"/><Gyrator x=\"0 0 0 96\" f=\"8\"/>",
                "441 0 0 96 0 0 32 1000\n441 0 0 96 0 0 -32 1000\n441 0 0 0 96 0 -32 1000");
        becomes("<nor x=\"0 0 96 0\" f=\"1\"/><nor x=\"0 0 96 0\" f=\"2\"/>",
                "442 0 0 96 0 8 12 0 1000000 0 0 100000\n442 0 0 96 0 11 12 0 1000000 0 0 100000");
    }

    @Test
    void digitalChips() {
        becomes("<ctr193 x=\"0 0 64 0\" f=\"2\" bi=\"4\" v0=\"5\" v3=\"5\"/><gmux x=\"0 0 64 0\" f=\"6\" ct=\"2\"/>",
                "445 0 0 64 0 2 4 5 0 0 5\n446 0 0 64 0 6 2");
        // the places of its outputs depend on the second clock pin
        becomes("<ctr177 x=\"0 0 64 0\" f=\"0\" bi=\"3\" v8=\"5\"/><ctr177 x=\"0 0 64 0\" f=\"2\" bi=\"3\" v7=\"5\"/><ctr177 x=\"0 0 64 0\" f=\"0\" bi=\"1\" v4=\"5\"/>",
                "444 0 0 64 0 0 3 0 5 0\n444 0 0 64 0 2 3 0 5 0\n444 0 0 64 0 0 1 5");
        becomes("<ROM x=\"0 0 64 0\" f=\"2\" ab=\"3\" db=\"4\">1: 9 6\n7: 15</ROM>", "443 0 0 64 0 0 3 4 1 9 6 -1 7 15 -1 -2");
    }

    @Test
    void wattmeters() {
        becomes("<WattmeterTrue x=\"96 96 192 96\" f=\"0\" w=\"48\" meter=\"1\"/><Wattmeter x=\"0 0 96 0\" f=\"0\" w=\"32\"/>",
                "437 96 96 192 96 0 48 1\n420 0 0 96 0 0 32 0");
    }

    @Test
    void logicOptions() {
        becomes("<Xnor x=\"0 0 96 0\" f=\"1\"/><And x=\"0 0 96 0\" f=\"8\" pd=\"1e-8\" in=\"3\"/><Or x=\"0 0 96 0\" f=\"0\" pd=\"0\"/>",
                "439 0 0 96 0 1 2 0 5\n150 0 0 96 0 8 3 0 5 1e-8\n152 0 0 96 0 0 2 0 5");
        becomes("<Latch x=\"0 0 64 0\" f=\"250\" bi=\"2\"/><Monostable x=\"0 0 64 0\" f=\"2\"/>",
                "168 0 0 64 0 250 2 0 0\n194 0 0 64 0 2 false 0.01");
        becomes("<dmux x=\"0 0 64 0\" f=\"16\"/><SevenSegDecoder x=\"0 0 64 0\" f=\"2\" sgt=\"1\"/><SevenSegDecoder x=\"0 0 64 0\" f=\"0\" sgt=\"2\"/>",
                "185 0 0 64 0 16 2\n197 0 0 64 0 34\n197 0 0 64 0 64");
    }

    @Test
    void textAndShapes() {
        becomes("<x x=\"0 0 16 0\" f=\"0\" si=\"20\" te=\"a\\nb\" co=\"#ff0000\"/><x x=\"0 0 16 0\" f=\"0\" te=\"c\"/>",
                "x 0 0 16 0 4 20 a\\\\nb \\hff0000\nx 0 0 16 0 4 24 c -");
        becomes("<b x=\"0 0 64 64\" f=\"0\"/><b x=\"0 0 64 64\" f=\"0\" co=\"#00ff00\" th=\"3\" ls=\"0\" op=\"40\" cr=\"8\"/>"
                + "<Line x=\"0 0 64 64\" f=\"0\" th=\"2\" ls=\"4\" ar=\"3\"/>",
                "b 0 0 64 64 0 - 1 1 0 0\nb 0 0 64 64 0 \\h00ff00 3 0 40 8\n423 0 0 64 64 0 - 2 4 3");
    }

    /** The lines after the options and the messages of what is left out or ignored. */
    private static void becomes(String body, String lines, String... problems) {
        XmlTextTranslator.Result r = translate(body, false);
        assertEquals(lines, r.getText().substring(r.getText().indexOf('\n') + 1).trim());
        List<String> messages = new ArrayList<>();
        for (XmlTextTranslator.Problem p : r.getProblems()) {
            messages.add((p.leftOut ? "- " : "~ ") + p.message);
        }
        assertEquals(List.of(problems), messages);
    }

    @Test
    void optionsAndElements() {
        assertTrue(translate("", false).getText().startsWith("$ 1 1e-6 10.20027730826997 50 5 50 5e-11\n"));
        becomes("<r x=\"0 0 64 0\" f=\"0\" r=\"470\"/>", "r 0 0 64 0 0 470");
        becomes("<c x=\"0 0 0 64\" f=\"0\" c=\"1e-6\" vd=\"2\" iv=\"0\" sr=\"0.1\"/>", "c 0 0 0 64 4 1e-6 2 0 0.1");
        becomes("<l x=\"0 0 0 64\" f=\"0\" l=\"0.1\" ic=\"0.2\" i=\"0.3\" isat=\"0.4\" sr=\"5\"/>", "l 0 0 0 64 0 0.1 0.3 0.2 0 0.4 5");
        becomes("<l x=\"0 0 0 64\" f=\"0\" l=\"0.1\" ic=\"0\" i=\"0\" isat=\"0\" sr=\"0\"/>", "l 0 0 0 64 0 0.1 0 0");
        becomes("<L x=\"0 0 16 0\" f=\"0\" p=\"1\" mm=\"true\" lo=\"-5\"/>", "L 0 0 16 0 0 1 true 5 -5");
        // the text of the attribute is escaped twice by the writer
        becomes("<ln x=\"0 0 16 0\" f=\"0\" te=\"a &amp;lt; b+c\"/>", "207 0 0 16 0 4 a\\s<\\sb\\pc");
        becomes("<v x=\"0 0 0 64\" f=\"2\" wf=\"1\" fr=\"50\" maxv=\"9\" phaseShift=\"0.5\"/>", "v 0 0 0 64 4 1 50 9 0 0.5 .5");
    }

    @Test
    void chipFields() {
        becomes("<ctr2 x=\"0 0 64 0\" f=\"0\" bi=\"3\" mo=\"6\" v1=\"5\"/>", "421 0 0 64 0 0 3 0 5 0 6");
        becomes("<ctr x=\"0 0 64 0\" f=\"1\" bi=\"2\" hv=\"3.3\" in=\"true\" mo=\"0\" v3=\"3.3\"/>", "164 0 0 64 0 8193 2 3.3 0 3.3 true 0");
        becomes("<SRAM x=\"0 0 64 0\" f=\"0\" ab=\"4\" db=\"4\">0: 1 2\n8: 7</SRAM>", "413 0 0 64 0 0 4 4 0 1 2 -1 8 7 -1 -2");
        becomes("<SRAM x=\"0 0 64 0\" f=\"4\" ab=\"4\" db=\"8\">a: ff</SRAM>", "413 0 0 64 0 4 4 8 10 255 -1 -2");
        becomes("<PisoShift x=\"0 0 64 0\" f=\"8\" bi=\"8\"/>", "", "- PisoShift with parallel outputs is not available");
        becomes("<ctr2 x=\"0 0 64 0\" f=\"0\" bi=\"4\" bo=\"2\"/>", "", "- Counter2 with a bus is not available");
        becomes("<Monostable x=\"0 0 64 0\" f=\"2\" rt=\"true\" dl=\"0.1\"/>", "194 0 0 64 0 2 true 0.1");
    }

    @Test
    void modelsBecomeValues() {
        String mm = "<mm nm=\"m1\" f=\"0\" vt=\"2\" be=\"0.5\" sb=\"1\" dsy=\"0\" bd=\"1\" bt=\"1\" la=\"0.01\"/>";
        becomes(mm + "<f x=\"0 0 64 0\" f=\"33\" mo=\"m1\"/>", "f 0 0 64 0 353 2 0.5 0.01 0 0");
        becomes("<mm nm=\"m2\" f=\"1\" vt=\"-3\" be=\"0.001\" cgs=\"3e-12\"/><j x=\"0 0 64 0\" f=\"8\" mo=\"m2\" vG=\"-1\"/>",
                "j 0 0 64 0 384 -3 0.001 0 3e-12 0 -1 0 0");
        becomes("<f x=\"0 0 64 0\" f=\"0\" mo=\"default-digital\"/>", "f 0 0 64 0 4 1.5 0.02");
        becomes("<f x=\"0 0 64 0\" f=\"16\" vt=\"3\" be=\"1\"/>", "f 0 0 64 0 16 3 1");
        becomes("<j x=\"0 0 64 0\" f=\"9\" mo=\"default-jfet\"/>", "j 0 0 64 0 129 -4 0.00125");
        becomes("<rlm nm=\"k\" f=\"0\" in=\"1\" ron=\"0.1\" rof=\"1e9\" on=\"0.03\" of=\"0.01\" coR=\"50\" sw=\"0\" cs=\"2\" po=\"2\" sb=\"0\" pd=\"1\"/>"
                + "<rl x=\"0 0 64 0\" f=\"14\" mo=\"k\" i=\"0.01\" ip=\"1\"/>", "178 0 0 64 0 25 2 1 0.01 0.1 1e9 0.03 50 0.01 0 1");
        becomes("<t x=\"0 0 64 0\" f=\"0\" pn=\"-1\" be=\"50\" mo=\"default\" vBE=\"-0.6\" vBC=\"4\"/>", "t 0 0 64 0 0 -1 4 -0.6 50 default");
        // the first releases swapped the names
        becomes("<t x=\"0 0 64 0\" f=\"0\" pn=\"1\" be=\"50\" mo=\"default\" vbe=\"-4\" vbc=\"0.6\"/>", "t 0 0 64 0 0 1 -4 0.6 50 default");
        becomes("<f x=\"0 0 64 0\" f=\"0\" mo=\"other\"/>", "", "- transistor model 'other' is not in the file");
    }

    @Test
    void numbersOfElements() {
        String body = "<rw x=\"0 0 64 64\" f=\"1\">0,0;64,0;64,64</rw><IGBT x=\"0 0 64 0\" f=\"0\"/><r x=\"0 0 64 0\" f=\"0\" r=\"1\"/>";
        String lines = "w 0 0 64 0 1\nw 64 0 64 64 0\nr 0 0 64 0 0 1";
        String igbt = "- IGBT is not available";
        becomes(body + "<h t=\"1\" i1=\"0\" i2=\"2\"/>", lines + "\nh 1 0 2", igbt);
        becomes(body + "<h t=\"1\" i1=\"1\" i2=\"2\"/>", lines, igbt, "~ hint about an element that is left out");
        XmlTextTranslator.Result r = translate(body + "<adj e=\"2\" ei=\"0\" en=\"Resistance (ohms)\" mn=\"1\" mx=\"9\" st=\"R\"/>"
                + "<adj e=\"1\" ei=\"0\" en=\"x\" mn=\"1\" mx=\"9\" st=\"gone\"/>", false);
        assertEquals(2, r.getSliders().get(0).element);
        assertEquals(-1, r.getSliders().get(1).element);
        assertEquals(2, r.getProblems().size());
        // as a pasted text: no references
        assertEquals(4, translate(body + "<h t=\"1\" i1=\"0\" i2=\"2\"/>", true).getText().trim().split("\n").length);
    }

    @Test
    void scopes() {
        String r = "<r x=\"0 0 64 0\" f=\"0\" r=\"1\"/>";
        String line = "r 0 0 64 0 0 1\n";
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"x3\" p=\"1\" x=\"a b\"><p v=\"0\" sc=\"2\"/><p v=\"3\" sc=\"0.5\" f=\"1\"/></o>",
                line + "o 0 32 0 x41003 2 0.5 1 2 0 1 0 3 a\\sb");
        // power has a scale of its own; some bits of the flags mean other things here, peak-to-peak and the phase have others
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"0x401000\" p=\"0\"><p v=\"7\" sc=\"2\"/></o>", line + "o 0 32 7 x1041000 5 0.1 0 1 0 2");
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"x1c00002\" p=\"0\"><p v=\"0\" sc=\"2\"/></o>", line + "o 0 32 0 x3041002 2 0.1 0 1 0");
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"18\" p=\"0\" md=\"6\" triggerMode=\"2\" triggerEdge=\"1\" triggerLevel=\"0.5\"><p v=\"0\" sc=\"5\" ms=\"1\" mp=\"3\"/></o>",
                line + "o 0 32 0 x6c1012 5 0.1 0 1 6 0 1 3 1 0 1 0.5 0 0.5 0");
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"0\" p=\"0\"><p v=\"8\" sc=\"2\"/><p v=\"0\" sc=\"2\"/></o>", line + "o 0 32 0 x41000 2 0.1 0 1 0",
                "~ scope: a trace of a value that is not available");
        // the traces of the axes of a 2-D plot come first; other scopes keep their order
        String plots = "<p v=\"0\" sc=\"2\"/><p v=\"3\" sc=\"0.5\"/><p v=\"7\" sc=\"4\"/></o>";
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"xc0\" p=\"0\" xy2x=\"2\" xy2y=\"0\" xy2br=\"1\">" + plots, line + "o 0 32 7 x410c0 4 2 0 3 0 4 0 0 0 0 0 3",
                "~ scope: the brightness and colour of the 2-D plot are ignored");
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"xc0\" p=\"0\" xy2x=\"1\" xy2y=\"9\">" + plots, line + "o 0 32 0 x410c0 2 0.5 0 3 0 0 0 3 0 0 7 4");
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"xc0\" p=\"0\" xy2x=\"1\" xy2y=\"0\">" + plots, line + "o 0 32 3 x410c0 0.5 2 0 3 0 0 0 0 0 0 7 4");
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"xc0\" p=\"0\" xy2x=\"1\" xy2y=\"1\">" + plots, line + "o 0 32 3 x410c0 0.5 0.5 0 4 0 0 0 3 0 0 0 0 0 7 4");
        // without the trace of an axis the rest goes over time
        becomes(r + "<o en=\"0\" sp=\"32\" f=\"xc0\" p=\"0\" xy2x=\"0\" xy2y=\"1\"><p v=\"0\" sc=\"2\"/><p v=\"8\" sc=\"0.5\"/></o>",
                line + "o 0 32 0 x41003 2 0.1 0 1 0", "~ scope: a trace of a value that is not available");
        // an element with a scope whose trace is gone does not shift the others
        becomes("<Scope x=\"0 0 64 64\" f=\"0\"><o en=\"1\" sp=\"8\" f=\"0\" p=\"0\"><p v=\"0\" sc=\"1\"/></o></Scope><IGBT x=\"0 0 1 1\"/>" + r
                + "<h t=\"1\" i1=\"2\" i2=\"2\"/>", line + "h 1 0 0", "- scope of an element that is left out", "- IGBT is not available");
    }

    @Test
    void subcircuits() {
        String half = "<ccm nm=\"half\" f=\"0\" sx=\"2\" sy=\"1\"><ext nm=\"in\" nd=\"1\" ps=\"0\" sd=\"2\"/><ext nm=\"out\" nd=\"2\" ps=\"0\" sd=\"3\"/>"
                + "<r nn=\"1 2\" x=\"0 0 64 0\" f=\"0\" r=\"10\"/><w nn=\"2 2\" x=\"0 0 1 1\" f=\"0\"/><r nn=\"2 0\" x=\"0 0 0 64\" f=\"0\" r=\"20\"/><ln nn=\"1\" x=\"0 0 1 1\" te=\"in\"/></ccm>";
        String model = ". half 0 2 1 2 in 1 0 2 out 2 0 3 ResistorElm\\s1\\s2\\rResistorElm\\s2\\s0 0\\\\s10\\s0\\\\s20"
                // the sheet: the places of the parts, then the wires, grounds and labels
                + " 0\\s0\\s64\\s0\\rw\\s0\\s0\\s1\\s1\\s0\\r0\\s0\\s0\\s64\\r207\\s0\\s0\\s1\\s1\\s4\\sin";
        becomes(half + "<cc x=\"0 0 64 0\" f=\"0\" mo=\"half\"/>", model + "\n410 0 0 64 0 1 half 0\\s10 0\\s20");
        String outer = "<ccm nm=\"outer\" f=\"0\" sx=\"1\" sy=\"1\"><ext nm=\"p\" nd=\"1\" ps=\"0\" sd=\"2\"/><cc nn=\"1 1\" x=\"0 0 64 0\" f=\"0\" mo=\"half\"/></ccm>";
        // the inner one first, whatever the order of the file
        becomes(outer + half, model + "\n. outer 0 1 1 1 p 1 0 2 CustomCompositeElm\\s1\\s1 1\\\\shalf\\\\s0\\\\\\\\s10\\\\s0\\\\\\\\s20 0\\s0\\s64\\s0");
        becomes("<cc x=\"0 0 64 0\" f=\"0\" mo=\"~known\"/>", "410 0 0 64 0 1 ~known 0\\s5");
        becomes("<cc x=\"0 0 64 0\" f=\"0\" mo=\"gone\"/>", "", "- subcircuit 'gone' is not in the file");
        String self = "<ccm nm=\"s\" sx=\"1\" sy=\"1\"><ext nm=\"p\" nd=\"1\" ps=\"0\" sd=\"2\"/><cc nn=\"1\" x=\"0 0 1 1\" mo=\"s\"/></ccm>";
        becomes(self, "", "- subcircuit 's': subcircuit 's' contains itself");
        becomes(half.replace("<r nn=\"1 2\"", "<IGBT nn=\"1 2\"") + "<cc x=\"0 0 64 0\" f=\"0\" mo=\"half\"/>", "",
                "- subcircuit 'half': IGBT is not available", "- subcircuit 'half' could not be loaded");
    }

    @Test
    void whatIsNotRead() {
        becomes("<Gizmo x=\"0 0 1 1\"/><r x=\"0 0 1\" r=\"5\"/><r x=\"0 0 1 1\" r=\"5k\"/>", "", "- element <Gizmo> is not available",
                "- element <r> has no position", "- <r>: \"r\" is not a number");
        becomes("<r x=\"0 0 64 0\" r=\"5\" tol=\"1\"/><v x=\"0 0 0 64\" maxv=\"5\" noiseSlope=\"1\"/><l x=\"0 0 0 64\" l=\"1\" isat=\"0\"/>",
                "r 0 0 64 0 0 5\nv 0 0 0 64 4 0 40 5 0 0 .5\nl 0 0 0 64 0 1 0 0", "~ <r>: the attribute \"tol\" is ignored",
                "~ Voltage: the noise spectrum is ignored");
        becomes("<VCVS x=\"0 0 64 0\" ic=\"2\" ex=\"8>>b\"/>", "212 0 0 64 0 0 2 8>>b",
                "~ VCVS: the expression \"8>>b\" cannot be read here");
    }

    @Test
    void battery() {
        becomes("<Battery x=\"0 0 0 64\" f=\"3\" r0=\"0.15\" r1=\"0.25\" c1=\"1500\" cap=\"2.5\" isoc=\"0.9\" bt=\"0\" soc=\"0.5\"/>"
                + "<Battery x=\"0 0 0 64\" f=\"0\" bt=\"-1\">0=3\n100 = 4.2\n</Battery><Battery x=\"0 0 0 64\" f=\"0\" bt=\"-1\"></Battery>",
                "438 0 0 0 64 0 0 2.5 0.9 1 0.15 0.25 1500 0.5 0\n438 0 0 0 64 0 -1 2 1 1 .01 .02 2000 1 0 0=3 100=4.2\n438 0 0 0 64 0 -1 2 1 1 .01 .02 2000 1 0");
    }

    @Test
    void sourceParameters() {
        becomes("<v x=\"0 0 0 64\" wf=\"2\" maxv=\"5\" riseTime=\"1e-4\"/><R x=\"0 0 0 64\" maxv=\"5\" ir=\"0.5\"/>"
                + "<i x=\"0 0 0 64\" cu=\"0.02\" mv=\"8\"/><i x=\"0 0 0 64\" cu=\"0.02\" mv=\"0\"/>",
                "v 0 0 0 64 4 2 40 5 0 0 .5 1e-4 0\nR 0 0 0 64 4 0 40 5 0 0 .5 0 0.5\ni 0 0 0 64 0 0.02 8\ni 0 0 0 64 0 0.02");
    }

    @Test
    void namesInExpressions() {
        becomes("<cv x=\"0 0 64 0\" ex=\"dvdt(my node)\"/><ci x=\"0 0 64 0\" ex=\"i(a)\"/><Ammeter x=\"0 0 64 0\" f=\"3\" lb=\"a\"/>",
                "431 0 0 64 0 0 dvdt(my\\snode)\n432 0 0 64 0 0 i(a)\n370 0 0 64 0 3 0 0 a");
        // a model has no labels: the node of v(vm) comes by number, the voltmeter m has its label
        becomes("<ccm nm=\"c\" sx=\"1\" sy=\"1\"><ext nm=\"p\" nd=\"1\" ps=\"0\" sd=\"2\"/><ci nn=\"1 0\" rn=\"3 0 1 2\" x=\"0 0 1 1\" ex=\"v(vm)*v(m)\"/>"
                + "<p nn=\"1 2\" x=\"0 0 1 1\" lb=\"m\"/></ccm>",
                ". c 0 1 1 1 p 1 0 2 ControlledCurrentElm\\s1\\s0\\rProbeElm\\s1\\s2\\rLabeledNodeElm\\s3 "
                        + "0\\\\sv(vm)*v(m)\\s0\\\\s0\\\\s0\\\\s0\\\\sm\\s4\\\\svm");
    }

    @Test
    void savedState() {
        becomes("<f x=\"0 0 64 0\" f=\"0\" mo=\"default\" vG=\"5\" vD=\"0.1\"/>", "f 0 0 64 0 32 1.5 0.02 5 0 0.1");
        becomes("<a x=\"0 0 64 0\" f=\"8\" vd=\"0.3\"/>", "a 0 0 64 0 8 15 -15 1000000 0 0.3 100000");
    }

    @Test
    void oneFieldStaysOneField() {
        becomes("<r x=\"0 0 64 0\" f=\"0\" r=\"1e+21\"/>", "r 0 0 64 0 0 1e21");
        becomes("<as x=\"0 0 64 0\" f=\"0\" ron=\"20 30\"/>", "", "- <as>: \"ron\" is not a number");
        becomes("<pt x=\"0 0 64 0\" f=\"0\" sl=\"a+b&#10;r 1 1 2 2 0 7\"/>", "174 0 0 64 0 0 1000 0.5 a%2Bb r 1 1 2 2 0 7");
        becomes("<ln x=\"0 0 16 0\" f=\"0\" te=\"a&#9;b\"/>", "207 0 0 16 0 4 a\\sb");
    }

    @Test
    void sizesAndOptionsOfChips() {
        // one number for every 32 bits
        becomes("<PisoShift x=\"0 0 64 0\" f=\"2\" bi=\"40\" dt=\"5 6\"/>", "186 0 0 64 0 2 40 5 6");
        becomes("<SeqGen x=\"0 0 64 0\" f=\"2\" bc=\"64\" dt=\"123 456\"/>", "188 0 0 64 0 2 64 123 456");
        becomes("<CC2Neg x=\"0 0 64 0\" f=\"0\"/>", "179 0 0 64 0 0 -1");
        becomes("<ADC x=\"0 0 64 0\" f=\"0\" bi=\"1000000\"/>", "", "- a chip of 1000000 bits is not available");
        becomes("<CustomTransformer x=\"0 0 64 0\" f=\"0\" nc=\"1000000000\"/>", "",
                "- a transformer of 1000000000 coils is not available");
        becomes("<dd x=\"0 0 64 0\" f=\"1026\" bc=\"8\"/>", "419 0 0 64 0 1026 8");
        becomes("<dd x=\"0 0 64 0\" f=\"1026\" bc=\"16\"/>", "", "- DecimalDisplay that is wide and mirrored is not available");
        becomes("<SevenSegDecoder x=\"0 0 64 0\" f=\"8\"/>", "197 0 0 64 0 8", "~ SevenSegDecoder: the '148 font is ignored");
    }
}
