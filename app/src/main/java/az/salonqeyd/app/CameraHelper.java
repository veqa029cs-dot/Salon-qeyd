package az.salonqeyd.app;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.MediaRecorder;
import android.util.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Kamera ID-lərinin aşkarlanması. Maşın ekranlarında (head unit) salon/DMS kamerası
 * çox vaxt standart siyahıda görünmür, ona görə 0-9 ID-ləri də yoxlanılır.
 */
final class CameraHelper {
    private CameraHelper() {
    }

    private static CameraManager mgr(Context c) {
        return (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
    }

    /** Sistemin bildirdiyi və 0-9 arasında açıla bilən bütün kamera ID-ləri. */
    static List<String> detectIds(Context c) {
        CameraManager m = mgr(c);
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        try {
            Collections.addAll(ids, m.getCameraIdList());
        } catch (Exception ignored) {
        }
        for (int i = 0; i < 10; i++) {
            String id = String.valueOf(i);
            if (ids.contains(id)) {
                continue;
            }
            try {
                m.getCameraCharacteristics(id);
                ids.add(id);
            } catch (Exception ignored) {
            }
        }
        return new ArrayList<>(ids);
    }

    private static int facingOf(Context c, String id) {
        try {
            Integer f = mgr(c).getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            return f == null ? -1 : f;
        } catch (Exception e) {
            return -1;
        }
    }

    private static int rank(int facing) {
        if (facing == CameraCharacteristics.LENS_FACING_EXTERNAL) {
            return 0;
        }
        if (facing == CameraCharacteristics.LENS_FACING_FRONT) {
            return 1;
        }
        if (facing == CameraCharacteristics.LENS_FACING_BACK) {
            return 2;
        }
        return 3;
    }

    /** Xarici, sonra ön, sonra arxa kameralar; eyni qrupda ID-yə görə sıralı. */
    static List<String> orderedIds(final Context c) {
        List<String> ids = detectIds(c);
        Collections.sort(ids, (a, b) -> {
            int ra = rank(facingOf(c, a));
            int rb = rank(facingOf(c, b));
            if (ra != rb) {
                return Integer.compare(ra, rb);
            }
            try {
                return Integer.compare(Integer.parseInt(a), Integer.parseInt(b));
            } catch (NumberFormatException e) {
                return a.compareTo(b);
            }
        });
        return ids;
    }

    /**
     * Salon: ilk kamera. Face ID / DMS: ikinci kamera (yoxdursa birinci).
     * Əl ilə ID verilibsə, o istifadə olunur. Bu seçim təxminidir; düzgün
     * kamera çıxmazsa, ayarlarda ID-ni əl ilə yazın.
     */
    static String pickId(Context c, int source, String manual) {
        if (manual != null && manual.trim().length() > 0) {
            return manual.trim();
        }
        List<String> ids = orderedIds(c);
        if (ids.isEmpty()) {
            return null;
        }
        int idx = source == Prefs.SRC_DMS ? 1 : 0;
        return ids.get(Math.min(idx, ids.size() - 1));
    }

    /** 1280x720-ə ən yaxın (üstünə çıxmayan) ölçü; yoxdursa ən kiçik ölçü. */
    static Size pickSize(Context c, String id) {
        try {
            CameraCharacteristics ch = mgr(c).getCameraCharacteristics(id);
            StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size[] sizes = map == null ? null : map.getOutputSizes(MediaRecorder.class);
            if (sizes == null || sizes.length == 0) {
                return new Size(1280, 720);
            }
            Size best = null;
            for (Size s : sizes) {
                if (s.getWidth() > 1280 || s.getHeight() > 720) {
                    continue;
                }
                if (best == null || s.getWidth() * s.getHeight() > best.getWidth() * best.getHeight()) {
                    best = s;
                }
            }
            if (best == null) {
                best = sizes[0];
                for (Size s : sizes) {
                    if (s.getWidth() * s.getHeight() < best.getWidth() * best.getHeight()) {
                        best = s;
                    }
                }
            }
            return best;
        } catch (Exception e) {
            return new Size(1280, 720);
        }
    }

    static int sensorOrientation(Context c, String id) {
        try {
            Integer o = mgr(c).getCameraCharacteristics(id).get(CameraCharacteristics.SENSOR_ORIENTATION);
            return o == null ? 0 : o;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Ayarlar ekranında göstərilən qısa təsvir. */
    static String describe(Context c) {
        List<String> ids = orderedIds(c);
        if (ids.isEmpty()) {
            return "Kamera tapılmadı";
        }
        StringBuilder sb = new StringBuilder("Aşkarlanan kamera ID-ləri: ");
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            sb.append(id);
            int f = facingOf(c, id);
            if (f == CameraCharacteristics.LENS_FACING_FRONT) {
                sb.append(" (ön)");
            } else if (f == CameraCharacteristics.LENS_FACING_BACK) {
                sb.append(" (arxa)");
            } else if (f == CameraCharacteristics.LENS_FACING_EXTERNAL) {
                sb.append(" (xarici)");
            }
            if (i < ids.size() - 1) {
                sb.append(", ");
            }
        }
        return sb.toString();
    }
}
