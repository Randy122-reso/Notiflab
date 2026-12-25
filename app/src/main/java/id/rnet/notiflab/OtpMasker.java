package id.rnet.notiflab;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masking OTP berbasis jendela untuk NotifLab — murni Java, tanpa dependensi Android.
 *
 * Aturan normatif (Perencanaan-NotifLab.md §4, §9, §11.4, §15):
 * - Penanda OTP case-insensitive: kode otp, kode verifikasi, otp,
 *   verification code, one-time (§9: otp_markers).
 * - Jendela masking: 24 karakter setelah akhir penanda (otp_marker_window_chars).
 * - Di dalam jendela, deret angka utuh 4-8 digit diganti "****" dan dihitung
 *   (otp_min_digits=4, otp_max_digits=8).
 * - Deret di luar jendela, deret 3 digit atau 9+ digit, dan nominal berpemisah
 *   ribuan (angkanya tidak berderet 4-8 utuh, contoh Rp1.000) tidak tersentuh,
 *   supaya nominal sah tidak mati diam-diam oleh masking (§15 false negative).
 */
public final class OtpMasker {

    public static final int WINDOW_CHARS = 24;
    public static final int MIN_DIGITS = 4;
    public static final int MAX_DIGITS = 8;
    public static final String MASK = "****";

    /** Penanda OTP default (§9: otp_markers). */
    public static final String[] MARKERS = {
            "kode otp", "kode verifikasi", "otp", "verification code", "one-time"
    };

    // Deret angka utuh 4-8 digit: tidak boleh bersambung ke digit lain di depan/belakang,
    // sehingga nominal berformat ribuan (1.000) dan referensi 9+ digit tidak termasking.
    private static final Pattern DIGIT_RUN = Pattern.compile("(?<!\\d)\\d{4,8}(?!\\d)");

    /** Hasil masking: teks baru, status, dan jumlah deret angka yang termasking (§11.4). */
    public static final class MaskResult {
        public final String text;
        public final boolean masked;
        public final int maskedCount;

        MaskResult(String text, boolean masked, int maskedCount) {
            this.text = text;
            this.masked = masked;
            this.maskedCount = maskedCount;
        }
    }

    private OtpMasker() {
    }

    /**
     * Masking deret angka 4-8 digit yang dimulai di dalam jendela 24 karakter
     * setelah penanda OTP. Deret yang melewati tepi jendela tetap dimasking utuh
     * supaya tidak menghasilkan masking parsial.
     */
    public static MaskResult mask(String combinedText) {
        if (combinedText == null || combinedText.isEmpty()) {
            return new MaskResult(combinedText == null ? "" : combinedText, false, 0);
        }
        String lower = combinedText.toLowerCase();
        List<int[]> windows = new ArrayList<>();
        for (String marker : MARKERS) {
            int idx = 0;
            while ((idx = lower.indexOf(marker, idx)) >= 0) {
                int start = idx + marker.length();
                int end = Math.min(combinedText.length(), start + WINDOW_CHARS);
                if (end > start) {
                    windows.add(new int[]{start, end});
                }
                idx += marker.length();
            }
        }
        if (windows.isEmpty()) {
            return new MaskResult(combinedText, false, 0);
        }
        StringBuilder sb = new StringBuilder(combinedText.length());
        Matcher m = DIGIT_RUN.matcher(combinedText);
        int copied = 0;
        int count = 0;
        while (m.find()) {
            int start = m.start();
            boolean inWindow = false;
            for (int[] w : windows) {
                if (start >= w[0] && start < w[1]) {
                    inWindow = true;
                    break;
                }
            }
            if (!inWindow) {
                continue;
            }
            sb.append(combinedText, copied, start).append(MASK);
            copied = m.end();
            count++;
        }
        if (count == 0) {
            return new MaskResult(combinedText, false, 0);
        }
        sb.append(combinedText, copied, combinedText.length());
        return new MaskResult(sb.toString(), true, count);
    }

    /** Self-test pelengkap (CI §16.1 menjalankan AmountParser --selftest; ini uji lokal). */
    public static void main(String[] args) {
        if (args.length == 0 || !"--selftest".equals(args[0])) {
            MaskResult r = mask(args.length == 0 ? "" : String.join(" ", args));
            System.out.println("text=" + r.text + " masked=" + r.masked
                    + " count=" + r.maskedCount);
            return;
        }
        int failed = 0;
        failed += check("OTP 6 digit", "Kode OTP 123456", "Kode OTP ****", true, 1);
        failed += check("OTP dimasking, nominal utuh",
                "Kode OTP 123456. Nominal Rp150.015 masuk",
                "Kode OTP ****. Nominal Rp150.015 masuk", true, 1);
        failed += check("penanda kode verifikasi", "kode verifikasi 9999 untuk login",
                "kode verifikasi **** untuk login", true, 1);
        failed += check("penanda one-time", "one-time password 4321",
                "one-time password ****", true, 1);
        failed += check("penanda verification code", "Verification code 864201",
                "Verification code ****", true, 1);
        failed += check("3 digit tidak termasking", "OTP 123", "OTP 123", false, 0);
        failed += check("9 digit tidak termasking", "OTP 123456789", "OTP 123456789", false, 0);
        failed += check("tanpa penanda", "Tanpa penanda Rp150.015 dan 123456",
                "Tanpa penanda Rp150.015 dan 123456", false, 0);
        failed += check("nominal di luar jendela utuh",
                "Kode OTP 123456 lalu jauh kemudian pada bagian teks yang sama sekali baru ini muncul Rp1.000",
                "Kode OTP **** lalu jauh kemudian pada bagian teks yang sama sekali baru ini muncul Rp1.000",
                true, 1);
        failed += check("dua deret termasking", "OTP 1234 dan 5678", "OTP **** dan ****", true, 2);
        failed += check("penanda tanpa angka", "kode otp", "kode otp", false, 0);
        failed += check("Rp1.000 dalam jendela tetap utuh", "OTP untuk Rp1.000",
                "OTP untuk Rp1.000", false, 0);
        if (failed > 0) {
            System.out.println("SELF-TEST GAGAL: " + failed + " kasus merah.");
            System.exit(1);
        }
        System.out.println("SELF-TEST LULUS: 12 kasus OtpMasker hijau.");
    }

    private static int check(String label, String input, String wantText,
                             boolean wantMasked, int wantCount) {
        MaskResult r = mask(input);
        boolean ok = wantText.equals(r.text) && wantMasked == r.masked
                && wantCount == r.maskedCount;
        System.out.println((ok ? "[OK]   " : "[GAGAL]") + " " + label + " -> " + r.text
                + " masked=" + r.masked + " count=" + r.maskedCount
                + (ok ? "" : " (harusnya \"" + wantText + "\" " + wantMasked + "/" + wantCount + ")"));
        return ok ? 0 : 1;
    }
}
