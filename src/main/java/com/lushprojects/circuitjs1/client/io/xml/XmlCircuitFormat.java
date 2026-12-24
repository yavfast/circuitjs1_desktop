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

import com.lushprojects.circuitjs1.client.io.CircuitExporter;
import com.lushprojects.circuitjs1.client.io.CircuitFormat;
import com.lushprojects.circuitjs1.client.io.CircuitImporter;

/** The XML that falstad.com and CircuitJS1 save since version 4.0; read only ([SP_IOF_01_08]). */
public class XmlCircuitFormat implements CircuitFormat {

    public static final String ID = "xml";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public String getName() {
        return "Falstad XML";
    }

    @Override
    public String[] getFileExtensions() {
        return new String[] { ".xml" };
    }

    @Override
    public String getMimeType() {
        return "application/xml";
    }

    @Override
    public String getVersion() {
        return "4.0";
    }

    @Override
    public boolean isReadOnly() {
        return true;
    }

    @Override
    public CircuitExporter createExporter() {
        return null;
    }

    @Override
    public CircuitImporter createImporter() {
        return new XmlCircuitImporter(this);
    }
}
