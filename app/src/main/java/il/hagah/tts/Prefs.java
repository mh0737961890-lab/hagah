package il.hagah.tts;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private Prefs() {}
    public static final float MIN = 0.5f, MAX = 2.5f;

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("hagah", Context.MODE_PRIVATE); }

    public static float speed(Context c, boolean hebrew) { return p(c).getFloat(hebrew ? "speedHe" : "speedEn", 1f); }

    public static void setSpeed(Context c, boolean hebrew, float v) {
        p(c).edit().putFloat(hebrew ? "speedHe" : "speedEn", Math.max(MIN, Math.min(MAX, v))).apply();
    }

    /** 0 = automatic, 1 = Hebrew, 2 = English (decides how digits-only text is read). */
    public static int language(Context c) { return p(c).getInt("lang", 0); }

    public static void setLanguage(Context c, int v) { p(c).edit().putInt("lang", v).apply(); }
}
