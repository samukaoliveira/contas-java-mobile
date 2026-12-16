package br.com.contas.mobile.util;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.math.BigDecimal;

public final class Json {
    private Json() {}
    public static JSONObject object(Object... pairs) {
        JSONObject o = new JSONObject();
        try {
            for (int i = 0; i < pairs.length; i += 2)
                o.put((String) pairs[i], pairs[i + 1] == null ? JSONObject.NULL : pairs[i + 1]);
        } catch (JSONException e) { throw new IllegalArgumentException(e); }
        return o;
    }
    public static BigDecimal money(JSONObject o, String key) {
        try { return new BigDecimal(o.optString(key, "0")); }
        catch (NumberFormatException e) { return BigDecimal.ZERO; }
    }
    public static Long id(JSONObject o, String key) {
        return o == null || o.isNull(key) || !o.has(key) ? null : o.optLong(key);
    }
    public static JSONArray array(JSONObject o, String key) {
        JSONArray a = o == null ? null : o.optJSONArray(key);
        return a == null ? new JSONArray() : a;
    }
    public static JSONObject find(JSONArray a, Long id) {
        if (id == null) return null;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optLong("id") == id) return o;
        }
        return null;
    }
    public static String label(JSONArray a, Long id, String key, String fallback) {
        JSONObject o = find(a, id);
        return o == null ? fallback : o.optString(key, fallback);
    }
}
