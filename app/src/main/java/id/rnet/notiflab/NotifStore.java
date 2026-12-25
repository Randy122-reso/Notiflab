package id.rnet.notiflab;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Penyimpanan record NotifLab (§10, §11.3): file JSONL internal append-only
 * + SharedPreferences. Append synchronized dengan flush per record, rotasi
 * 5 MiB dengan maksimal 1 backup, pembacaan di HandlerThread, dan notifikasi
 * perubahan event-driven ke UI (0 polling, §11.5).
 */
public final class NotifStore {

    public static final String LOG_FILE = "notiflab.jsonl";
    public static final String BACKUP_FILE = "notiflab.jsonl.1";
    public static final long ROTATION_BYTES = 5242880L;   // 5 MiB (§9: log_rotation_bytes)
    public static final int MAX_READ_LINES = 20000;       // §9: max_log_read_lines
    public static final int MAX_VISIBLE_RECORDS = 500;    // §9: max_visible_records
    public static final int MAX_SHARE_CHARS = 100000;     // §9: max_share_chars
    public static final int MAX_EXTRAS_VALUE_CHARS = 500; // §9: max_extras_value_chars
    public static final String PREFS_NAME = "notiflab";

    /** Dipanggil di main thread setiap append atau clear (§11.5 event-driven). */
    public interface StoreListener {
        void onStoreChanged();
    }

    /** Dipanggil di main thread setelah pembacaan selesai. */
    public interface ReadCallback {
        void onRead(List<JSONObject> records, int brokenLines);
    }

    private static volatile NotifStore instance;

    public static synchronized NotifStore get(Context context) {
        if (instance == null) {
            instance = new NotifStore(context.getApplicationContext());
        }
        return instance;
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final Handler readerHandler;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
    private final List<StoreListener> listeners = new ArrayList<>();
    private long seq = 0;

    private NotifStore(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        HandlerThread thread = new HandlerThread("notiflab-reader");
        thread.start();
        this.readerHandler = new Handler(thread.getLooper());
    }

    public File logFile() {
        return new File(context.getFilesDir(), LOG_FILE);
    }

    public File backupFile() {
        return new File(context.getFilesDir(), BACKUP_FILE);
    }

    /**
     * Append 1 record: stamp seq + waktu (konsisten epoch, §10), tulis 1 baris JSON,
     * flush per record, rotasi bila ambang 5.242.880 byte tercapai (§11.5).
     */
    public synchronized void append(JSONObject record) throws Exception {
        seq++;
        long now = System.currentTimeMillis();
        record.put("seq", seq);
        record.put("time_millis", now);
        record.put("time_text", timeFormat.format(new Date(now)));
        File file = logFile();
        FileOutputStream fos = new FileOutputStream(file, true);
        try {
            fos.write((record.toString() + "\n").getBytes(StandardCharsets.UTF_8));
            fos.flush();   // tahan crash dan mati listrik (§4)
        } finally {
            fos.close();
        }
        if (file.length() >= ROTATION_BYTES) {
            rotate();
        }
        notifyChanged();
    }

    /** Rotasi: notiflab.jsonl menjadi notiflab.jsonl.1, maksimal 1 backup (§10). */
    private void rotate() {
        File main = logFile();
        File backup = backupFile();
        if (backup.exists()) {
            backup.delete();
        }
        if (main.exists()) {
            main.renameTo(backup);
        }
    }

    /** Hapus file utama dan backup rotasi; dipanggil dari UI setelah konfirmasi (§10). */
    public synchronized void clear() {
        File main = logFile();
        File backup = backupFile();
        if (main.exists()) {
            main.delete();
        }
        if (backup.exists()) {
            backup.delete();
        }
        seq = 0;
        notifyChanged();
    }

    /**
     * Baca maksimal {@link #MAX_READ_LINES} baris terakhir (backup dulu, lalu utama)
     * di HandlerThread; baris rusak dilewati dan dihitung, tidak menggagalkan daftar
     * (§10); hasil di-post ke main thread.
     */
    public void readAll(final ReadCallback callback) {
        readerHandler.post(new Runnable() {
            @Override
            public void run() {
                List<String> lines = new ArrayList<>();
                readInto(backupFile(), lines);
                readInto(logFile(), lines);
                if (lines.size() > MAX_READ_LINES) {
                    lines = lines.subList(lines.size() - MAX_READ_LINES, lines.size());
                }
                List<JSONObject> records = new ArrayList<>();
                int broken = 0;
                for (String line : lines) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty()) {
                        continue;
                    }
                    try {
                        records.add(new JSONObject(trimmed));
                    } catch (Exception e) {
                        broken++;   // baris rusak dilewati dan dihitung (§10)
                    }
                }
                final List<JSONObject> out = records;
                final int brokenCount = broken;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.onRead(out, brokenCount);
                    }
                });
            }
        });
    }

    private void readInto(File file, List<String> out) {
        if (!file.exists()) {
            return;
        }
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(file);
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(fis, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                out.add(line);
            }
            reader.close();
        } catch (Exception e) {
            // File tidak terbaca penuh: bagian yang berhasil dibaca tetap dipakai.
        } finally {
            if (fis != null) {
                try {
                    fis.close();
                } catch (Exception ignored) {
                    // abaikan
                }
            }
        }
    }

    // ── Preferensi (§9, skema SharedPreferences "notiflab" di §10) ──

    public boolean modeAll() {
        return prefs.getBoolean("mode_all", true);
    }

    public void setModeAll(boolean value) {
        prefs.edit().putBoolean("mode_all", value).apply();
    }

    public boolean maskOtp() {
        return prefs.getBoolean("mask_otp", true);
    }

    public void setMaskOtp(boolean value) {
        prefs.edit().putBoolean("mask_otp", value).apply();
    }

    public boolean logRemoved() {
        return prefs.getBoolean("log_removed", false);
    }

    public void setLogRemoved(boolean value) {
        prefs.edit().putBoolean("log_removed", value).apply();
    }

    /** Daftar package pilihan: teks dipisah newline, 1 package per baris, tanpa duplikat (§9). */
    public Set<String> selectedPackages() {
        Set<String> out = new LinkedHashSet<>();
        String raw = prefs.getString("selected_packages", "");
        if (raw != null && !raw.isEmpty()) {
            for (String p : raw.split("\n")) {
                String t = p.trim();
                if (!t.isEmpty()) {
                    out.add(t);
                }
            }
        }
        return out;
    }

    public boolean isSelected(String packageName) {
        return selectedPackages().contains(packageName);
    }

    /** Tambah atau buang tepat 1 entri (§10: toggle menambah/menghapus tepat 1 entri). */
    public boolean toggleSelected(String packageName) {
        Set<String> current = selectedPackages();
        boolean added;
        if (current.contains(packageName)) {
            current.remove(packageName);
            added = false;
        } else {
            current.add(packageName);
            added = true;
        }
        StringBuilder sb = new StringBuilder();
        for (String p : current) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(p);
        }
        prefs.edit().putString("selected_packages", sb.toString()).apply();
        return added;
    }

    // ── Notifikasi perubahan ke UI (§11.5 event-driven, 0 polling) ──

    public synchronized void addListener(StoreListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public synchronized void removeListener(StoreListener listener) {
        listeners.remove(listener);
    }

    private void notifyChanged() {
        final List<StoreListener> snapshot;
        synchronized (this) {
            if (listeners.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<>(listeners);
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                for (StoreListener l : snapshot) {
                    l.onStoreChanged();
                }
            }
        });
    }
}
