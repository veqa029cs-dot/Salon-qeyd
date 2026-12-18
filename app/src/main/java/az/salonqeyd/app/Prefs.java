package az.salonqeyd.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Tətbiq ayarlarının saxlanması. */
final class Prefs {
    static final int SRC_SALON = 0;
    static final int SRC_DMS = 1;

    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("salon_qeyd", Context.MODE_PRIVATE);
    }

    /** Kamera mənbəyi: SRC_SALON və ya SRC_DMS (Face ID / DMS). */
    int source() {
        return sp.getInt("source", SRC_SALON);
    }

    void setSource(int v) {
        sp.edit().putInt("source", v).apply();
    }

    /** Hər video hissəsinin müddəti (dəqiqə). */
    int segmentMinutes() {
        return sp.getInt("segMin", 1);
    }

    void setSegmentMinutes(int v) {
        sp.edit().putInt("segMin", v).apply();
    }

    /** Qeydlər qovluğunun maksimum ölçüsü (MB). Dolduqda ən köhnə fayllar silinir. */
    int limitMb() {
        return sp.getInt("limitMb", 1024);
    }

    void setLimitMb(int v) {
        sp.edit().putInt("limitMb", v).apply();
    }

    boolean audio() {
        return sp.getBoolean("audio", false);
    }

    void setAudio(boolean v) {
        sp.edit().putBoolean("audio", v).apply();
    }

    boolean autoStart() {
        return sp.getBoolean("autoStart", false);
    }

    void setAutoStart(boolean v) {
        sp.edit().putBoolean("autoStart", v).apply();
    }

    /** Boş olmasa, avtomatik seçim əvəzinə bu kamera ID-si istifadə olunur. */
    String manualCameraId() {
        return sp.getString("camId", "");
    }

    void setManualCameraId(String v) {
        sp.edit().putString("camId", v == null ? "" : v.trim()).apply();
    }

    /** İstifadəçi qeydi dayandırmayıbsa true (sistem xidməti öldürsə, yenidən başlamaq üçün). */
    boolean wanted() {
        return sp.getBoolean("wanted", false);
    }

    void setWanted(boolean v) {
        sp.edit().putBoolean("wanted", v).apply();
    }
}
