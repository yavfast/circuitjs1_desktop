/*
    Copyright (C) Paul Falstad and Iain Sharp

    This file is part of CircuitJS1.

    CircuitJS1 is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 2 of the License, or
    (at your option) any later version.

    CircuitJS1 is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with CircuitJS1.  If not, see <http://www.gnu.org/licenses/>.
*/

package com.lushprojects.circuitjs1.client.io.xml;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gwt.user.client.Window;
import com.google.gwt.xml.client.Element;
import com.google.gwt.xml.client.NamedNodeMap;
import com.google.gwt.xml.client.Node;
import com.google.gwt.xml.client.NodeList;
import com.google.gwt.xml.client.XMLParser;
import com.lushprojects.circuitjs1.client.Adjustable;
import com.lushprojects.circuitjs1.client.AdjustableManager;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CustomCompositeModel;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.ScopeElm;
import com.lushprojects.circuitjs1.client.io.CircuitFormat;
import com.lushprojects.circuitjs1.client.io.CircuitImporter;
import com.lushprojects.circuitjs1.client.io.ImportReport;
import com.lushprojects.circuitjs1.client.io.text.TextCircuitFormat;
import com.lushprojects.circuitjs1.client.io.text.TextCircuitImporter;
import com.lushprojects.circuitjs1.client.util.Locale;

/**
 * Reads the XML of Falstad 4.0+: translates it into text lines and loads those as any text
 * circuit ([SP_IOF_02_07]).
 */
public class XmlCircuitImporter implements CircuitImporter {

    /** Entries of the message to the user; the console has them all. */
    private static final int MAX_SHOWN = 12;

    private final XmlCircuitFormat format;

    XmlCircuitImporter(XmlCircuitFormat format) {
        this.format = format;
    }

    @Override
    public CircuitFormat getFormat() {
        return format;
    }

    @Override
    public boolean canImport(String data) {
        return isXmlCircuit(data);
    }

    /** @return true when the text is an XML document whose first element is {@code <cir>} */
    public static boolean isXmlCircuit(String data) {
        if (data == null) {
            return false;
        }
        int i = data.startsWith("\uFEFF") ? 1 : 0;
        while (true) {
            while (i < data.length() && data.charAt(i) <= ' ') {
                i++;
            }
            String end = data.startsWith("<?", i) ? "?>" : data.startsWith("<!--", i) ? "-->" : null;
            if (end == null) {
                break;
            }
            int close = data.indexOf(end, i);
            if (close < 0) {
                return false;
            }
            i = close + end.length();
        }
        return data.startsWith("<cir", i) && data.length() > i + 4 && " \t\r\n/>".indexOf(data.charAt(i + 4)) >= 0;
    }

    /**
     * @param flags the import flags: a paste has no scopes and sliders, a subcircuit import only models
     * @return the circuit in the text format, or null when the XML is not well-formed or no circuit
     */
    public static XmlTextTranslator.Result translate(String data, int flags) {
        Element root;
        try {
            root = XMLParser.parse(data.startsWith("\uFEFF") ? data.substring(1) : data).getDocumentElement();
        } catch (RuntimeException e) {
            CirSim.console("XML import: not well-formed: " + e.getMessage());
            return null;
        }
        // Chromium reports bad XML as an element inside what it could read
        if (root == null || !"cir".equals(root.getTagName()) || root.getElementsByTagName("parsererror").getLength() > 0) {
            return null;
        }
        return (flags & RC_SUBCIRCUITS) != 0
                ? XmlTextTranslator.translateModels(new DomNode(root), XmlCircuitImporter::subcircuitElements)
                : XmlTextTranslator.translate(new DomNode(root), XmlCircuitImporter::subcircuitElements, (flags & RC_RETAIN) != 0);
    }

    private static String subcircuitElements(String name) {
        CustomCompositeModel model = CustomCompositeModel.findEntry(name);
        return model == null ? null : model.elmDump;
    }

    @Override
    public void importCircuit(String data, CircuitDocument document, int flags) {
        importCircuit(data, document, flags, null);
    }

    @Override
    public void importCircuit(String data, CircuitDocument document, int flags, ImportReport given) {
        boolean user = (given == null || given.isUserLoad()) && !document.isAgentOrigin();
        // the user is told what the text importer leaves out too, so it needs a report
        final ImportReport report = given == null && user ? new ImportReport().userLoad() : given;
        final XmlTextTranslator.Result circuit = translate(data, flags);
        if (circuit == null) {
            if (report != null) {
                report.addForKey(ImportReport.SCHEMA_INVALID, ImportReport.Severity.ERROR,
                        "The text is not a well-formed XML circuit", null);
            }
            if (user) {
                Window.alert(Locale.LS("This XML circuit is damaged and could not be read."));
            }
            return;
        }
        final List<String> sliderProblems = new ArrayList<>();
        int reported = report == null ? 0 : report.getItems().size();
        new TextCircuitImporter(new TextCircuitFormat()) {
            /** An element line was not taken: the numbers of the elements after it are not theirs. */
            private boolean shifted;

            @Override
            protected void elementFailed() {
                shifted = true;
            }

            @Override
            protected boolean skips(int type) {
                return shifted && (type == 'o' || type == 'h');
            }

            @Override
            protected String where(int line) {
                return circuit.getPlace(line);
            }

            @Override
            protected void afterLines(CircuitDocument doc, int f) {
                if (shifted) {
                    if ((f & RC_RETAIN) == 0) {
                        doc.simulator.elmList.removeIf(e -> e instanceof ScopeElm);
                    }
                    sliderProblems.add("an element could not be read: the scopes, sliders and the hint are left out");
                    return;
                }
                addSliders(circuit.getSliders(), doc, sliderProblems);
                linkPots(circuit.getLinkedPots(), doc.adjustableManager, doc.simulator.elmList);
            }
        }.importCircuit(circuit.getText(), document, flags, report);

        Map<String, Integer> messages = new LinkedHashMap<>();
        if (report != null) {
            for (ImportReport.Item item : report.getItems().subList(reported, report.getItems().size())) {
                if (ImportReport.isLoss(item)) {
                    count(messages, item.message);
                }
            }
        }
        for (XmlTextTranslator.Problem problem : circuit.getProblems()) {
            CirSim.console("XML import: " + problem.place + ": " + problem.message);
            if (report != null) {
                report.addForKey(problem.leftOut ? ImportReport.ELEMENT_SKIPPED : ImportReport.VALUE_ADJUSTED,
                        problem.leftOut ? ImportReport.Severity.ERROR : ImportReport.Severity.WARNING,
                        problem.place + ": " + problem.message, null);
            }
            count(messages, problem.message);
        }
        for (String problem : sliderProblems) {
            CirSim.console("XML import: " + problem);
            if (report != null) {
                report.addForKey(ImportReport.VALUE_ADJUSTED, ImportReport.Severity.WARNING, problem, null);
            }
            count(messages, problem);
        }
        if (user && !messages.isEmpty()) {
            tell(messages);
        }
    }

    private static void count(Map<String, Integer> messages, String message) {
        Integer n = messages.get(message);
        messages.put(message, n == null ? 1 : n + 1);
    }

    private static void tell(Map<String, Integer> messages) {
        StringBuilder sb = new StringBuilder(
                Locale.LS("This circuit was made in another version of the simulator. Some of it is not available here:"));
        int shown = 0;
        for (Map.Entry<String, Integer> e : messages.entrySet()) {
            if (shown++ == MAX_SHOWN) {
                sb.append("\n… +").append(messages.size() - MAX_SHOWN);
                break;
            }
            sb.append("\n• ").append(e.getKey());
            if (e.getValue() > 1) {
                sb.append(" (×").append(e.getValue()).append(")");
            }
        }
        Window.alert(sb.toString());
    }

    // ------------------------------------------------------------------ sliders

    private static void addSliders(List<XmlTextTranslator.Slider> sliders, CircuitDocument document, List<String> problems) {
        List<Integer> added = new ArrayList<>();
        for (XmlTextTranslator.Slider slider : sliders) {
            int item = slider.element < 0 || slider.element >= document.simulator.elmList.size() ? -1
                    : findParameter(document.simulator.elmList.get(slider.element), slider.parameter, slider.parameterIndex);
            if (item < 0) {
                added.add(-1);
                if (slider.element >= 0) {
                    problems.add("slider '" + slider.text + "': the element has no parameter \"" + slider.parameter + "\"");
                }
                continue;
            }
            int before = document.adjustableManager.adjustables.size();
            int shared = slider.shared >= 0 && slider.shared < added.size() ? added.get(slider.shared) : -1;
            // there the values that share a slider go by its steps
            String step = shared < 0 ? slider.step : sliders.get(slider.shared).step;
            document.adjustableManager.addAdjustable(new StringTokenizer(slider.element + " F"
                    + ((shared < 0 ? 0 : Adjustable.FLAG_SHARED) | (slider.logarithmic ? Adjustable.FLAG_LOG : 0))
                    + " " + item + " " + slider.min + " " + slider.max + (shared < 0 ? "" : " " + shared) + " "
                    + CustomLogicModel.escape(slider.text) + " " + step, " "));
            added.add(document.adjustableManager.adjustables.size() > before ? before : -1);
        }
    }

    /** Potentiometers of one group turn together: the first one has the slider, the others share it. */
    private static void linkPots(Collection<List<Integer>> groups, AdjustableManager manager, List<CircuitElm> elements) {
        for (List<Integer> group : groups) {
            Adjustable first = null;
            for (int element : group) {
                Adjustable adjustable = manager.ensureBuiltInSlider(elements.get(element), false);
                if (first == null) {
                    first = adjustable;
                } else {
                    adjustable.sharedSlider = first;
                }
            }
        }
    }

    /** The edit field of that name: the numbers of fields differ between the programs. */
    private static int findParameter(CircuitElm element, String name, int index) {
        if (name.isEmpty()) {
            // written before 4.0.1: the numbers of the text format
            return element.getEditInfo(index) == null ? -1 : index;
        }
        int similar = -1;
        for (int i = 0; i < 100; i = element.getRowAfter(i)) {
            EditInfo info = element.getEditInfo(i);
            if (info == null) {
                break;
            }
            if (info.name == null || info.choice != null || info.checkbox != null) {
                continue;
            }
            if (info.name.equals(name)) {
                return i;
            }
            if (similar < 0 && bare(info.name).equals(bare(name))) {
                similar = i;
            }
        }
        return similar;
    }

    /** A parameter name without its unit. */
    private static String bare(String name) {
        int bracket = name.indexOf('(');
        return (bracket > 0 ? name.substring(0, bracket) : name).trim().toLowerCase();
    }

    // ------------------------------------------------------------------ the browser's DOM

    private static final class DomNode implements XmlNode {
        private final Element element;
        private List<XmlNode> children;

        DomNode(Element element) {
            this.element = element;
        }

        @Override
        public String tag() {
            return element.getTagName();
        }

        @Override
        public String attribute(String name) {
            return element.getAttribute(name);
        }

        @Override
        public List<String> attributeNames() {
            List<String> names = new ArrayList<>();
            NamedNodeMap attributes = element.getAttributes();
            for (int i = 0; i < attributes.getLength(); i++) {
                names.add(attributes.item(i).getNodeName());
            }
            return names;
        }

        @Override
        public List<XmlNode> children() {
            if (children == null) {
                children = new ArrayList<>();
                NodeList nodes = element.getChildNodes();
                for (int i = 0; i < nodes.getLength(); i++) {
                    Node node = nodes.item(i);
                    if (node.getNodeType() == Node.ELEMENT_NODE) {
                        children.add(new DomNode((Element) node));
                    }
                }
            }
            return children;
        }

        @Override
        public String text() {
            StringBuilder sb = new StringBuilder();
            NodeList nodes = element.getChildNodes();
            for (int i = 0; i < nodes.getLength(); i++) {
                Node node = nodes.item(i);
                if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
                    sb.append(node.getNodeValue());
                }
            }
            return sb.toString().trim();
        }
    }
}
