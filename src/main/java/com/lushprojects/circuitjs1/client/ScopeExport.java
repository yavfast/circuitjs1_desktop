package com.lushprojects.circuitjs1.client;

import com.google.gwt.i18n.client.DateTimeFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * The traces a scope shows as a table of comma-separated values: one row for each pixel column.
 * Contract: SP_SCP_02_10.
 */
class ScopeExport {
    private final List<String> names = new ArrayList<>();
    private final List<ScopePlot.Columns> traces = new ArrayList<>();

    /** @param name what the trace shows, with its unit; a repeated one gets a number */
    void add(String name, ScopePlot.Columns columns) {
        String unique = name;
        for (int n = 2; names.contains(unique); n++) {
            unique = name + " #" + n;
        }
        names.add(unique);
        traces.add(columns);
    }

    String toCsv() {
        StringBuilder sb = new StringBuilder("\uFEFF"); // tells spreadsheets that the names are UTF-8
        sb.append("time (s)");
        for (String name : names) {
            sb.append(',').append(quoted(name + " average"));
            sb.append(',').append(quoted(name + " min"));
            sb.append(',').append(quoted(name + " max"));
        }
        sb.append("\r\n");
        ScopePlot.Columns time = traces.get(0);
        for (int i = 0; i < time.max.length; i++) {
            StringBuilder row = new StringBuilder();
            boolean hasData = false;
            for (ScopePlot.Columns c : traces) {
                if (i < c.first) {
                    row.append(",,,");
                } else {
                    hasData = true;
                    row.append(',').append(c.mean[i]).append(',').append(c.min[i]).append(',').append(c.max[i]);
                }
            }
            if (hasData) {
                sb.append(rounded(time.startTime + i * time.step, time.step)).append(row).append("\r\n");
            }
        }
        return sb.toString();
    }

    private static String quoted(String s) {
        return '"' + s.replace("\"", "\"\"") + '"';
    }

    /** The time without the rounding errors of its sums, which are far below a step. */
    private static double rounded(double t, double step) {
        double m = Math.pow(10, 4 - Math.floor(Math.log10(step)));
        return m <= 1e22 && Math.abs(t * m) < 1e15 ? Math.rint(t * m) / m : t;
    }

    static String fileName(String extension) {
        return "scope-" + DateTimeFormat.getFormat("yyyyMMdd-HHmmss").format(new Date()) + extension;
    }
}
