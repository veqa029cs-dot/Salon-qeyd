package az.salonqeyd.app;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/** Video fayllarının qovluğu, siyahısı və köhnələrin təmizlənməsi. */
final class Storage {
    /** Boş yer bundan az olarsa, limitdən asılı olmayaraq ən köhnə videolar silinir. */
    private static final long MIN_FREE_BYTES = 200L * 1024 * 1024;

    private Storage() {
    }

    static File dir(Context c) {
        File base = c.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (base == null) {
            base = new File(c.getFilesDir(), "movies");
        }
        File d = new File(base, "SalonQeyd");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    /** Videolar, ən yenisi birinci. */
    static File[] list(Context c) {
        File[] files = dir(c).listFiles((d, name) -> name.endsWith(".mp4"));
        if (files == null) {
            return new File[0];
        }
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return files;
    }

    static long totalSize(Context c) {
        long total = 0;
        for (File f : list(c)) {
            total += f.length();
        }
        return total;
    }

    static String newName(String prefix) {
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        return prefix + ts + ".mp4";
    }

    /** Ümumi ölçü targetBytes-dən azalana qədər ən köhnə videoları silir. */
    static void trim(File dir, long targetBytes) {
        File[] files = dir.listFiles((d, name) -> name.endsWith(".mp4"));
        if (files == null) {
            return;
        }
        Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        long total = 0;
        for (File f : files) {
            total += f.length();
        }
        int i = 0;
        while ((total > targetBytes || dir.getUsableSpace() < MIN_FREE_BYTES) && i < files.length) {
            long len = files[i].length();
            if (files[i].delete()) {
                total -= len;
            }
            i++;
        }
    }

    static String human(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format(Locale.US, "%.0f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024) {
            return String.format(Locale.US, "%.1f MB", mb);
        }
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }
}
