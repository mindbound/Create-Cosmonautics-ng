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

    private static String number(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return Double.toString(d);
        if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
        return String.format(Locale.ROOT, "%.3f", d);
    }
}
