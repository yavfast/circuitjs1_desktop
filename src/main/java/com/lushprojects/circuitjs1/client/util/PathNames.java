package com.lushprojects.circuitjs1.client.util;

/**
 * [SP_DSH_02_02] What a file path says without the file system: pure functions of the page, by
 * the rules of the one desktop platform (a path is absolute when it starts with {@code /}, and
 * {@code /} separates its components).
 */
public final class PathNames {

    private PathNames() {
    }

    /** @return true when {@code path} is absolute */
    public static boolean isAbsolute(String path) {
        return path != null && path.startsWith("/");
    }

    /** @return the last component of {@code path}, without trailing separators; "" for the root */
    public static String baseName(String path) {
        int end = path.length();
        while (end > 0 && path.charAt(end - 1) == '/') {
            end--;
        }
        return path.substring(path.lastIndexOf('/', end - 1) + 1, end);
    }
}
