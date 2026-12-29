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

package com.lushprojects.circuitjs1.client;

import com.google.gwt.core.client.JavaScriptException;
import com.google.gwt.http.client.URL;

import java.util.HashMap;

public class QueryParameters {
    private HashMap<String, String> map = new HashMap<String, String>();

    /** The parameters of the page's own address. */
    public QueryParameters() {
        this(getQueryString());
    }

    /** @param search a query with its question mark, or empty */
    QueryParameters(String search) {
        if ((search != null) && (search.length() > 0)) {
            String[] nameValues = search.substring(1).split("&");
            for (int i = 0; i < nameValues.length; i++) {
                String[] pair = nameValues[i].split("=");
                if (pair.length > 1) {
                    map.put(pair[0], decode(pair[1]));
                }
            }
        }
    }

    private static String decode(String value) {
        try {
            return URL.decode(value);
        } catch (JavaScriptException e) {
            return value; // a broken % escape
        }
    }

    public String getValue(String key) {
        return (String) map.get(key);
    }


    public boolean getBooleanValue(String key, boolean def) {
        String val = getValue(key);
        if (val == null)
            return def;
        else
            return (val == "1" || val.equalsIgnoreCase("true"));
    }

    private static native String getQueryString()
    /*-{
          return $wnd.location.search;
    }-*/;

    /** @return the address of this page without its query and fragment */
    static native String pageAddress() /*-{
        return $wnd.location.href.split(/[?#]/)[0];
    }-*/;

    /** @return whether the user came to this page by a reload or with Back or Forward */
    static native boolean isPageRevisited() /*-{
        var visit = $wnd.performance && $wnd.performance.getEntriesByType
                && $wnd.performance.getEntriesByType('navigation')[0];
        return !!visit && (visit.type === 'reload' || visit.type === 'back_forward');
    }-*/;
}
