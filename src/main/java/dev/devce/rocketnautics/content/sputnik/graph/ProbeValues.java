package dev.devce.rocketnautics.content.sputnik.graph;

import org.joml.Quaternionfc;
import org.joml.Vector2fc;
import org.joml.Vector3fc;
import org.joml.Vector4fc;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;

/** Text for a graph value: on displays, and next to ports in the editor. */
public final class ProbeValues {

    private ProbeValues() {}

    public static String format(Object value) {
        if (value == null) return "---";
        if (value instanceof Double d) return number(d);
        if (value instanceof Float f) return number(f);
        if (value instanceof Number n) return n.toString();
        if (value instanceof Boolean b) return b ? "true" : "false";
        if (value instanceof Vector2fc v) return "(" + number(v.x()) + ", " + number(v.y()) + ")";
        if (value instanceof Vector3fc v) return "(" + number(v.x()) + ", " + number(v.y()) + ", " + number(v.z()) + ")";
        if (value instanceof Vector4fc v) {
            return "(" + number(v.x()) + ", " + number(v.y()) + ", " + number(v.z()) + ", " + number(v.w()) + ")";
        }
        if (value instanceof Quaternionfc q) {
            return "(" + number(q.x()) + ", " + number(q.y()) + ", " + number(q.z()) + ", " + number(q.w()) + ")";
        }
        if (value instanceof Collection<?> c) return "[" + c.size() + " items]";
        if (value instanceof Map<?, ?> m) return "{" + m.size() + " entries}";
        String text = value.toString();
        return text.length() > 64 ? text.substring(0, 61) + "..." : text;
    }

    /** A redstone strength (0-15) from a wired value: numbers are rounded, true is 15. */
    public static int signal(Object value) {
        if (value instanceof Boolean b) return b ? 15 : 0;
        if (value instanceof Number n) {
            double d = n.doubleValue();
            return Double.isNaN(d) ? 0 : (int) Math.max(0, Math.min(15, Math.round(d)));
        }
        return 0;
    }

    /** A number from a wired value: true is 1, anything else that isn't a number is the fallback. */
    public static double number(Object value, double fallback) {
        if (value instanceof Boolean b) return b ? 1 : 0;
        if (value instanceof Number n && !Double.isNaN(n.doubleValue())) return n.doubleValue();
        return fallback;
    }

    private static String number(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return Double.toString(d);
        if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
        return String.format(Locale.ROOT, "%.3f", d);
    }
}
