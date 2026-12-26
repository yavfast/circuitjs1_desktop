package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.CompositeElm;
import com.lushprojects.circuitjs1.client.element.CustomCompositeElm;

import java.util.ArrayList;
import java.util.List;

/**
 * [SP_SCP_02_12] The place of a part inside a subcircuit: an element of the circuit and the numbers
 * of the parts from there inward, each in the order of its definition, from 0.
 */
public final class PartPath {
    private final CircuitElm element;
    private final List<Integer> numbers;

    private PartPath(CircuitElm element, List<Integer> numbers) {
        this.element = element;
        this.numbers = numbers;
    }

    /** @return the place of a part among the elements of a circuit; null for an element of the circuit itself, or of none */
    static PartPath of(CircuitElm part, List<CircuitElm> elements) {
        if (elements.contains(part)) {
            return null;
        }
        List<Integer> numbers = new ArrayList<>();
        for (CircuitElm element : elements) {
            if (isInside(element, part, numbers)) {
                return new PartPath(element, numbers);
            }
        }
        return null;
    }

    private static boolean isInside(CircuitElm composite, CircuitElm part, List<Integer> numbers) {
        List<CircuitElm> parts = partsOf(composite);
        for (int i = 0; i < parts.size(); i++) {
            numbers.add(i);
            if (parts.get(i) == part || isInside(parts.get(i), part, numbers)) {
                return true;
            }
            numbers.remove(numbers.size() - 1);
        }
        return false;
    }

    private static List<CircuitElm> partsOf(CircuitElm elm) {
        return elm instanceof CompositeElm ? ((CompositeElm) elm).getParts() : new ArrayList<>();
    }

    /** @return the part with these numbers (integers, or the numbers of a JSON list) in an element, or null */
    public static CircuitElm find(CircuitElm element, List<?> numbers) {
        CircuitElm part = element;
        for (Object number : numbers) {
            List<CircuitElm> parts = partsOf(part);
            int n = number instanceof Number ? ((Number) number).intValue() : -1;
            if (n < 0 || n >= parts.size()) {
                return null;
            }
            part = parts.get(n);
        }
        return part;
    }

    /** @return the part that is at this place now, or null */
    CircuitElm find() {
        return find(element, numbers);
    }

    /** The element of the circuit the part is in. */
    public CircuitElm getElement() {
        return element;
    }

    public List<Integer> getNumbers() {
        return numbers;
    }

    /** @return the names of the subcircuits around the part, from the circuit inward */
    String getTitle() {
        StringBuilder title = new StringBuilder();
        for (int i = 0; i < numbers.size(); i++) {
            CircuitElm around = find(element, numbers.subList(0, i));
            if (around instanceof CustomCompositeElm) {
                title.append(title.length() == 0 ? "" : " \u203a ").append(((CustomCompositeElm) around).getTitle());
            }
        }
        return title.toString();
    }

    /** @return the form of a text line: {@code 5.3.1} for the part 1 of the part 3 of the element 5 */
    String toText(int elementNumber) {
        StringBuilder text = new StringBuilder().append(elementNumber);
        for (int number : numbers) {
            text.append('.').append(number);
        }
        return text.toString();
    }

    /** @return the numbers of a text form, the one of the element first */
    static List<Integer> parse(String text) {
        List<Integer> numbers = new ArrayList<>();
        for (String number : text.split("\\.", -1)) {
            numbers.add(Integer.parseInt(number));
        }
        return numbers;
    }
}
