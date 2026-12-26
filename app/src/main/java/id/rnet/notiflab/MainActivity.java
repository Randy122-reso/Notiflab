package id.rnet.notiflab;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * UI tester NotifLab, dibangun programatik tanpa layout XML (§7, §14).
 * Status izin diperbarui tiap onResume (§11.5); daftar log dibaca dari NotifStore
 * di HandlerThread dan dirender di main thread, maksimal 500 record terbaru (§9).
 */
public class MainActivity extends Activity {

    private static final String TEST_CHANNEL_ID = "test";
    private static final String TEST_TITLE = "Transaksi QRIS berhasil";
    private static final String TEST_TEXT = "Pembayaran Rp150.015 masuk";
    private static final int PERMISSION_REQUEST_CODE = 100;
    private static final long TEST_DEBOUNCE_MS = 2000;
    private static final int COLOR_OK = 0xFF2E7D32;
    private static final int COLOR_BAD = 0xFFC62828;

    private NotifStore store;
    private final List<JSONObject> records = new ArrayList<>();
    private final List<JSONObject> visible = new ArrayList<>();
    private int brokenLines = 0;
    private long lastTestPress = 0;

    private TextView statusView;
    private TextView modeView;
    private TextView brokenView;
    private TextView emptyView;
    private EditText filterView;
    private ListView listView;
    private RowAdapter adapter;

    private final NotifStore.StoreListener storeListener = new NotifStore.StoreListener() {
        @Override
        public void onStoreChanged() {
            store.readAll(readCallback);
        }
    };

    private final NotifStore.ReadCallback readCallback = new NotifStore.ReadCallback() {
        @Override
        public void onRead(List<JSONObject> data, int broken) {
            records.clear();
            records.addAll(data);
            brokenLines = broken;
            refreshUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = NotifStore.get(this);
        buildUi();
        createTestChannel();
        store.addListener(storeListener);
        store.readAll(readCallback);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();   // §11.5: cek status izin tiap onResume
        store.readAll(readCallback);
    }

    @Override
    protected void onDestroy() {
        store.removeListener(storeListener);   // §12
        super.onDestroy();
    }

    // ── UI programatik (§14) ──

    private void buildUi() {
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("NotifLab");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Tester notifikasi lokal. Tanpa izin internet, "
                + "data hanya tersimpan di HP ini.");
        subtitle.setTextSize(12);
        root.addView(subtitle);

        statusView = new TextView(this);
        statusView.setTextSize(14);
        statusView.setTypeface(Typeface.DEFAULT_BOLD);
        statusView.setPadding(0, dp(12), 0, dp(4));
        root.addView(statusView);

        root.addView(button("Izinkan Akses Notifikasi", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }
        }));

        root.addView(button("Notif Tes Rp150.015", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onTestPressed();
            }
        }));

        modeView = new TextView(this);
        modeView.setTextSize(13);
        modeView.setPadding(0, dp(8), 0, dp(4));
        root.addView(modeView);

        root.addView(button("Ganti Mode", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                store.setModeAll(!store.modeAll());
                toast("Mode berubah. Berlaku untuk notifikasi berikutnya.");
                refreshMode();
            }
        }));

        LinearLayout shareRow = new LinearLayout(this);
        shareRow.setOrientation(LinearLayout.HORIZONTAL);
        shareRow.addView(button("Bagikan Log", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareLog();
            }
        }));
        shareRow.addView(button("Hapus Log", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmClear();
            }
        }));
        root.addView(shareRow);

        root.addView(check("Sembunyikan angka OTP (default aktif)", store.maskOtp(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        store.setMaskOtp(checked);
                        toast("Berlaku untuk notifikasi berikutnya.");
                    }
                }));

        root.addView(check("Catat notifikasi yang dihapus", store.logRemoved(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        store.setLogRemoved(checked);
                        toast("Berlaku untuk notifikasi berikutnya.");
                    }
                }));

        brokenView = new TextView(this);
        brokenView.setTextSize(11);
        brokenView.setTextColor(COLOR_BAD);
        brokenView.setPadding(0, dp(4), 0, 0);
        root.addView(brokenView);

        TextView hint = new TextView(this);
        hint.setText("Tekan lama item log untuk memilih atau membuang package-nya "
                + "dari mode HANYA DIPILIH.");
        hint.setTextSize(11);
        hint.setPadding(0, dp(4), 0, dp(4));
        root.addView(hint);

        filterView = new EditText(this);
        filterView.setHint("Filter package / teks...");
        filterView.setSingleLine(true);
        filterView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                // tidak dipakai
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                // tidak dipakai
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshUi();
            }
        });
        root.addView(filterView);

        emptyView = new TextView(this);
        emptyView.setText("Belum ada log. Notifikasi yang masuk akan tampil di sini.");
        emptyView.setTextSize(12);
        emptyView.setPadding(0, dp(12), 0, 0);
        root.addView(emptyView);

        adapter = new RowAdapter();
        listView = new ListView(this);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                showDetail(visible.get(position));
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view,
                                           int position, long id) {
                togglePackage(position);
                return true;
            }
        });
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        listView.setLayoutParams(listParams);
        root.addView(listView);

        setContentView(root);
        refreshStatus();
        refreshMode();
        refreshUi();
    }

    private Button button(String label, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(listener);
        return b;
    }

    private CheckBox check(String label, boolean checked,
                           CompoundButton.OnCheckedChangeListener listener) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setChecked(checked);
        c.setOnCheckedChangeListener(listener);
        return c;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    // ── Status, mode, daftar (§12, §13.1) ──

    private boolean isListenerEnabled() {
        // Nilai literal dipakai karena konstanta Settings.Secure.ENABLED_NOTIFICATION_LISTENERS
        // hilang dari android.jar platform-34 rev 3 / platform-35 (paket SDK terbaru),
        // padahal nilai key runtime-nya tetap "enabled_notification_listeners" sejak API 13.
        String raw = Settings.Secure.getString(getContentResolver(),
                "enabled_notification_listeners");
        String component = getPackageName() + "/" + NotifListener.class.getName();
        return raw != null && raw.contains(component);
    }

    private void refreshStatus() {
        boolean active = isListenerEnabled();
        statusView.setText("Status akses notifikasi: " + (active ? "AKTIF" : "BELUM aktif"));
        statusView.setTextColor(active ? COLOR_OK : COLOR_BAD);
    }

    private void refreshMode() {
        if (store.modeAll()) {
            modeView.setText("Mode: SEMUA — semua aplikasi tercatat (masa penemuan)");
        } else {
            Set<String> selected = store.selectedPackages();
            // §13.4 langkah 7: daftar pilihan kosong wajib tampil eksplisit.
            String detail = selected.isEmpty()
                    ? "daftar kosong — hanya NotifLab sendiri yang tercatat"
                    : TextUtils.join(", ", selected);
            modeView.setText("Mode: HANYA DIPILIH — " + detail);
        }
    }

    private void refreshUi() {
        visible.clear();
        String query = filterView == null || filterView.getText() == null
                ? "" : filterView.getText().toString().trim().toLowerCase();
        for (int i = records.size() - 1;
             i >= 0 && visible.size() < NotifStore.MAX_VISIBLE_RECORDS; i--) {
            JSONObject r = records.get(i);
            if (query.isEmpty() || matches(r, query)) {
                visible.add(r);
            }
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        if (emptyView != null) {
            emptyView.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (brokenView != null) {
            brokenView.setVisibility(brokenLines > 0 ? View.VISIBLE : View.GONE);
            if (brokenLines > 0) {
                brokenView.setText("Baris rusak dilewati: " + brokenLines);
            }
        }
    }

    /** Filter package, label, title, text, dan big text secara lokal (§12). */
    private boolean matches(JSONObject r, String query) {
        String[] fields = {"package", "app_label", "title", "text", "big_text"};
        for (String field : fields) {
            String value = r.optString(field, "");
            if (value.toLowerCase().contains(query)) {
                return true;
            }
        }
        return false;
    }

    // ── Notifikasi tes (§13.1 langkah 7-8) ──

    private void onTestPressed() {
        long now = System.currentTimeMillis();
        if (now - lastTestPress < TEST_DEBOUNCE_MS) {
            toast("Tunggu 2 detik antar tekanan (debounce).");
            return;
        }
        lastTestPress = now;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    PERMISSION_REQUEST_CODE);   // §2: request code izin 100
            return;
        }
        postTestNotification();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                postTestNotification();
            } else {
                toast("Izin notifikasi ditolak.");
            }
        }
    }

    private void createTestChannel() {
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(TEST_CHANNEL_ID) == null) {
            NotificationChannel channel = new NotificationChannel(TEST_CHANNEL_ID,
                    "NotifLab Tes", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(channel);
        }
    }

    private void postTestNotification() {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            Notification.Builder builder = new Notification.Builder(this, TEST_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher)
                    .setContentTitle(TEST_TITLE)
                    .setContentText(TEST_TEXT)
                    .setAutoCancel(true);
            int id = (int) (System.currentTimeMillis() % 100000);   // §11.5
            nm.notify(id, builder.build());
            toast("Notifikasi tes dikirim (id " + id + ").");
        } catch (Exception e) {
            toast("Gagal mengirim notifikasi tes: " + e.getMessage());
        }
    }

    // ── Bagikan dan hapus log (§12) ──

    private void shareLog() {
        if (records.isEmpty()) {
            toast("Log kosong, tidak ada yang dibagikan.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (JSONObject r : records) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(r.toString());
        }
        String text = sb.toString();
        if (text.length() > NotifStore.MAX_SHARE_CHARS) {
            // 100.000 karakter terakhir (§12 rate limit lokal)
            text = text.substring(text.length() - NotifStore.MAX_SHARE_CHARS);
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, "Bagikan log NotifLab"));
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("Hapus Log")
                .setMessage("Hapus file log utama dan backup rotasi? "
                        + "Tindakan ini tidak bisa dibatalkan.")
                .setPositiveButton("Hapus", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        store.clear();
                        toast("Log dihapus.");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ── Detail record dan pilihan package (§12, §13.4) ──

    private void showDetail(JSONObject r) {
        if (isFinishing()) {
            return;
        }
        String json;
        try {
            json = r.toString(2);   // indentasi 2 spasi (§14)
        } catch (Exception e) {
            json = r.toString();
        }
        final String jsonCopy = json;
        TextView tv = new TextView(this);
        tv.setText(json);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.MONOSPACE);   // monospace 12 sp (§14)
        tv.setPadding(dp(12), dp(12), dp(12), dp(12));
        tv.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle("Detail Record")
                .setView(scroll)
                .setPositiveButton("Salin JSON", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        copyJson(jsonCopy);
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void copyJson(String json) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("notiflab", json));
        toast("JSON disalin.");
    }

    private void togglePackage(int position) {
        if (position < 0 || position >= visible.size()) {
            return;
        }
        JSONObject r = visible.get(position);
        String pkg = r.optString("package", "");
        if (pkg.isEmpty()) {
            return;
        }
        boolean added = store.toggleSelected(pkg);
        toast(added ? "Ditambahkan ke pilihan: " + pkg : "Dibuang dari pilihan: " + pkg);
        refreshMode();
    }

    // ── Adapter daftar log (§14) ──

    private class RowAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return visible.size();
        }

        @Override
        public Object getItem(int position) {
            return visible.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            TextView tv = (convertView instanceof TextView)
                    ? (TextView) convertView : new TextView(MainActivity.this);
            tv.setText(rowText(visible.get(position)));
            tv.setTextSize(13);
            tv.setPadding(dp(4), dp(6), dp(4), dp(6));
            return tv;
        }
    }

    private String rowText(JSONObject r) {
        StringBuilder sb = new StringBuilder();
        String event = r.optString("event", "posted");
        if (!"posted".equals(event)) {
            sb.append("[").append(event).append("] ");
        }
        sb.append(r.optString("time_text", "")).append("  ")
                .append(r.optString("app_label", ""));
        if (r.optBoolean("masked", false)) {
            sb.append("  [OTP]");
        }
        sb.append('\n').append(r.optString("package", ""));
        String title = r.optString("title", "");
        String text = r.optString("text", "");
        if (!title.isEmpty()) {
            sb.append(" · ").append(title);
        }
        if (!text.isEmpty() && !text.equals(title)) {
            sb.append(" · ").append(text);
        }
        sb.append('\n').append("Rp terbaca: ");
        JSONArray amounts = r.optJSONArray("amounts");
        if (amounts == null || amounts.length() == 0) {
            sb.append('-');
        } else {
            for (int i = 0; i < amounts.length(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(amounts.optLong(i));
            }
        }
        JSONArray flags = r.optJSONArray("amount_flags");
        if (flags != null && flags.length() > 0) {
            sb.append("  (");
            for (int i = 0; i < flags.length(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(flags.optString(i));
            }
            sb.append(')');
        }
        return sb.toString();
    }
}
