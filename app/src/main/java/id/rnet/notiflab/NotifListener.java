package id.rnet.notiflab;

import android.app.Notification;
import android.content.ComponentName;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Capture notifikasi untuk NotifLab (pipeline §11.4): saring package menurut mode,
 * ekstrak field, masking OTP berbasis jendela bila aktif, parse nominal, susun
 * record JSON, append ke NotifStore. Exception pada 1 notifikasi tidak boleh
 * mematikan listener untuk notifikasi berikutnya (§11.4 kondisi error).
 */
public class NotifListener extends NotificationListenerService {

    private static final String TAG = "NotifLab";
    /** §9: rebind_max_attempts=3 per sesi disconnect. */
    static final int REBIND_MAX_ATTEMPTS = 3;

    private NotifStore store;
    private final Object rebindLock = new Object();
    private int rebindAttempts = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        store = NotifStore.get(this);
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        synchronized (rebindLock) {
            rebindAttempts = 0;   // sesi disconnect baru dihitung ulang
        }
        appendSystemEvent("listener_connected");
    }

    @Override
    public void onListenerDisconnected() {
        appendSystemEvent("listener_disconnected");
        synchronized (rebindLock) {
            if (rebindAttempts < REBIND_MAX_ATTEMPTS) {
                rebindAttempts++;
                try {
                    // requestRebind() tanpa argumen baru ada di API 34; agar aman untuk
                    // minSdk 26 dipakai varian (ComponentName) yang tersedia sejak API 24.
                    NotificationListenerService.requestRebind(
                            new ComponentName(this, NotifListener.class));
                } catch (Exception e) {
                    Log.w(TAG, "requestRebind gagal", e);
                }
            } else {
                Log.w(TAG, "Batas rebind " + REBIND_MAX_ATTEMPTS + " tercapai");
            }
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            capture(sbn, "posted");
        } catch (Throwable t) {
            Log.w(TAG, "capture posted dilewati: " + t);
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (!store.logRemoved()) {
            return;   // event removed hanya dicatat bila log_removed aktif (§12)
        }
        try {
            capture(sbn, "removed");
        } catch (Throwable t) {
            Log.w(TAG, "capture removed dilewati: " + t);
        }
    }

    // ── Pipeline capture (§11.4) ──

    private void capture(StatusBarNotification sbn, String event) throws Exception {
        if (sbn == null || sbn.getNotification() == null) {
            return;
        }
        String pkg = sbn.getPackageName();
        if (pkg == null || pkg.isEmpty()) {
            return;
        }
        // §13.1/§13.4: mode HANYA DIPILIH tetap menerima package pilihan + NotifLab sendiri.
        boolean accepted = store.modeAll()
                || pkg.equals(getPackageName())
                || store.isSelected(pkg);
        if (!accepted) {
            return;   // dibuang tanpa disimpan (§13.4 langkah 4)
        }

        Notification notification = sbn.getNotification();
        Bundle extras = notification.extras;
        if (extras == null) {
            extras = new Bundle();   // extras null diperlakukan kosong (§11.4)
        }

        String title = charSeq(extras, Notification.EXTRA_TITLE);
        String text = charSeq(extras, Notification.EXTRA_TEXT);
        String bigText = charSeq(extras, Notification.EXTRA_BIG_TEXT);
        String subText = charSeq(extras, Notification.EXTRA_SUB_TEXT);
        String summaryText = charSeq(extras, Notification.EXTRA_SUMMARY_TEXT);
        String infoText = charSeq(extras, Notification.EXTRA_INFO_TEXT);
        String ticker = notification.tickerText == null
                ? "" : notification.tickerText.toString();
        String messages = extractMessages(extras);
        String textLines = extractTextLines(extras);
        String category = notification.category == null ? "" : notification.category;
        String channelId = notification.getChannelId() == null
                ? "" : notification.getChannelId();
        boolean ongoing = (notification.flags & Notification.FLAG_ONGOING_EVENT) != 0;

        // §13.3 langkah 1: gabungan teks dari title + text + big_text + messages + text_lines.
        String combined = AmountParser.combine(title, text, bigText, messages, textLines);

        boolean masked = false;
        int maskedCount = 0;
        if (store.maskOtp()) {
            OtpMasker.MaskResult mr = OtpMasker.mask(combined);
            if (mr.masked) {
                masked = true;
                maskedCount = mr.maskedCount;
                combined = mr.text;   // parse memakai teks pasca-masking (§13.3 langkah 2)
            }
        }

        AmountParser.AmountResult ar = AmountParser.extract(combined);
        JSONArray amounts = new JSONArray();
        for (Long v : ar.amounts) {
            amounts.put(v.longValue());
        }
        JSONArray amountFlags = new JSONArray();
        for (String f : ar.flags) {
            amountFlags.put(f);
        }

        JSONArray actionTitles = new JSONArray();
        if (notification.actions != null) {
            for (Notification.Action action : notification.actions) {
                if (action != null && action.title != null) {
                    actionTitles.put(action.title.toString());
                }
            }
        }

        JSONObject record = new JSONObject();
        record.put("event", event);
        record.put("package", pkg);
        record.put("app_label", appLabel(pkg));
        record.put("notification_id", sbn.getId());
        record.put("tag", sbn.getTag() == null ? "" : sbn.getTag());
        record.put("key_hash", keyHash(sbn.getKey()));
        record.put("post_time_millis", sbn.getPostTime());
        record.put("title", title);
        record.put("text", text);
        record.put("big_text", bigText);
        record.put("sub_text", subText);
        record.put("summary_text", summaryText);
        record.put("info_text", infoText);
        record.put("ticker", ticker);
        record.put("messages", messages);
        record.put("text_lines", textLines);
        record.put("category", category);
        record.put("channel_id", channelId);
        record.put("ongoing", ongoing);
        record.put("clearable", !ongoing);
        record.put("masked", masked);
        record.put("masked_count", maskedCount);
        record.put("amounts", amounts);
        record.put("amount_flags", amountFlags);
        record.put("actions", actionTitles);
        record.put("extras", dumpExtras(extras));

        store.append(record);   // synchronized + flush per record (§10)
    }

    /** Record sistem listener connected/disconnected (§12, audit ketersediaan §15). */
    private void appendSystemEvent(String event) {
        try {
            JSONObject record = new JSONObject();
            record.put("event", event);
            record.put("package", getPackageName());
            record.put("app_label", "NotifLab");
            record.put("title", "");
            record.put("text", "");
            record.put("masked", false);
            record.put("masked_count", 0);
            record.put("amounts", new JSONArray());
            record.put("amount_flags", new JSONArray());
            record.put("actions", new JSONArray());
            record.put("extras", new JSONObject());
            store.append(record);
        } catch (Throwable t) {
            Log.w(TAG, "record " + event + " gagal ditulis: " + t);
        }
    }

    // ── Ekstraksi field ──

    private String charSeq(Bundle extras, String key) {
        CharSequence cs = extras.getCharSequence(key);
        return cs == null ? "" : cs.toString();
    }

    /**
     * Gabungan MessagingStyle, format "pengirim: isi" per baris (§10).
     *
     * Sejak API 24 elemen {@link Notification#EXTRA_MESSAGES} disimpan sebagai array
     * {@link Bundle} (bukan objek Message) dengan kunci "text", "sender", dan
     * "sender_person" (API 28+), jadi dibaca langsung dari Bundle tersebut.
     */
    private String extractMessages(Bundle extras) {
        Parcelable[] arr = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (arr == null || arr.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Parcelable p : arr) {
            if (!(p instanceof Bundle)) {
                continue;
            }
            Bundle mb = (Bundle) p;
            CharSequence textCs = mb.getCharSequence("text");
            String text = textCs == null ? "" : textCs.toString();
            Object senderObj = mb.get("sender");
            String sender = senderObj == null ? "" : senderObj.toString();
            if (sender.isEmpty()) {
                sender = personName(mb.get("sender_person"));   // API 28+, via reflection
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(sender).append(": ").append(text);
        }
        return sb.toString();
    }

    /** Nama Person via reflection (Person baru ada di API 28; aman untuk minSdk 26). */
    private String personName(Object person) {
        if (person == null) {
            return "";
        }
        try {
            Object name = person.getClass().getMethod("getName").invoke(person);
            return name == null ? "" : name.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** Gabungan InboxStyle text lines (§10). */
    private String extractTextLines(Bundle extras) {
        CharSequence[] lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines == null || lines.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (CharSequence line : lines) {
            if (line == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line.toString());
        }
        return sb.toString();
    }

    /** Label aplikasi; fallback package bila gagal dibaca (§11.4 kondisi error). */
    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence label = pm.getApplicationLabel(info);
            if (label != null) {
                return label.toString();
            }
        } catch (Exception ignored) {
            // fallback package
        }
        return pkg;
    }

    /** Hash pendek 8 hex dari key sistem; key penuh tidak disimpan (§10). */
    private String keyHash(String key) {
        if (key == null) {
            return "";
        }
        return String.format(Locale.US, "%08x", key.hashCode());
    }

    /**
     * Dump extras: nilai primitif apa adanya, array CharSequence/String digabung,
     * tipe kompleks (Bitmap, Icon, PendingIntent, Bundle, pesan) hanya nama kelas,
     * setiap nilai dipotong 500 karakter (§4, §9, §10).
     */
    private JSONObject dumpExtras(Bundle extras) throws Exception {
        JSONObject out = new JSONObject();
        List<String> keys = new ArrayList<>(extras.keySet());
        Collections.sort(keys);
        for (String key : keys) {
            out.put(key, summarize(extras.get(key)));
        }
        return out;
    }

    private String summarize(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String) {
            return truncate((String) value);
        }
        if (value instanceof CharSequence) {
            return truncate(value.toString());
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        if (value instanceof CharSequence[]) {
            StringBuilder sb = new StringBuilder();
            for (CharSequence cs : (CharSequence[]) value) {
                if (cs == null) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(cs.toString());
            }
            return truncate(sb.toString());
        }
        if (value instanceof String[]) {
            StringBuilder sb = new StringBuilder();
            for (String s : (String[]) value) {
                if (s == null) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(s);
            }
            return truncate(sb.toString());
        }
        if (value instanceof Parcelable[]) {
            return value.getClass().getComponentType().getSimpleName()
                    + " x " + ((Parcelable[]) value).length;
        }
        if (value instanceof byte[]) {
            return "byte[] x " + ((byte[]) value).length;
        }
        return value.getClass().getSimpleName();
    }

    /** §9: max_extras_value_chars=500 per nilai. */
    private String truncate(String s) {
        if (s.length() <= NotifStore.MAX_EXTRAS_VALUE_CHARS) {
            return s;
        }
        return s.substring(0, NotifStore.MAX_EXTRAS_VALUE_CHARS);
    }
}
