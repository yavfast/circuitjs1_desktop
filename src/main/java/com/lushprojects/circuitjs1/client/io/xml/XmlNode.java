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

import java.util.List;

/** An element of a parsed XML document: all {@link XmlTextTranslator} needs of the browser's DOM. */
public interface XmlNode {

    /** @return the tag name */
    String tag();

    /** @return the attribute as the XML parser gives it, or null when it is absent */
    String attribute(String name);

    /** @return the names of the attributes, in document order */
    List<String> attributeNames();

    /** @return the child elements, in document order */
    List<XmlNode> children();

    /** @return the text directly inside the element, trimmed; empty when there is none */
    String text();
}
