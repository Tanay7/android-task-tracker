package io.github.tanay7.tasks.data;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** How a task's extra reminders ("10,60") and custom fields ({"1":"0123"}) are kept in its row. */
public final class Fields {

    private Fields() {}

    static List<Integer> numbers(String s) {
        List<Integer> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String p : s.split(",")) if (p.matches("\\d{1,6}")) out.add(Integer.parseInt(p));
        return out;
    }

    static String text(List<Integer> numbers) {
        StringBuilder b = new StringBuilder();
        for (int n : new java.util.TreeSet<>(numbers)) b.append(b.length() > 0 ? "," : "").append(n);
        return b.toString();
    }

    /** What was typed as a number ("-12.50", "2,50", "1,250", "1,25,000.50"), or NaN when it isn't one. */
    public static double number(String s) {
        String t = s.trim();
        // commas between thousands (or lakhs) go; a single other one is a decimal comma
        t = t.matches("-?\\d{1,3}(,\\d{2,3})*,\\d{3}(\\.\\d*)?") ? t.replace(",", "") : t.replace(',', '.');
        if (!t.matches("-?(\\d+\\.?\\d*|\\.\\d+)")) return Double.NaN;
        return Double.parseDouble(t);
    }

    public static Map<Long, String> read(String json) {
        Map<Long, String> out = new TreeMap<>();
        if (json == null || json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            for (Iterator<String> i = o.keys(); i.hasNext(); ) {
                String k = i.next();
                if (k.matches("\\d{1,18}")) out.put(Long.parseLong(k), o.getString(k));
            }
        } catch (JSONException ignored) {
            // without them
        }
        return out;
    }

    public static String write(Map<Long, String> fields) {
        if (fields.isEmpty()) return "";
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<Long, String> e : fields.entrySet()) if (!e.getValue().isEmpty()) o.put(String.valueOf(e.getKey()), e.getValue());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return o.length() == 0 ? "" : o.toString();
    }
}
