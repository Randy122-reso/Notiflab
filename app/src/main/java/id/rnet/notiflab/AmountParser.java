package id.rnet.notiflab;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser nominal Indonesia untuk NotifLab — murni Java, tanpa dependensi Android,
 * wajib lolos kompilasi javac polos dan lulus {@code main("--selftest")} di CI (§4, §16.1).
 *
 * Aturan normatif (Perencanaan-NotifLab.md §4 dan §13.3):
 * - Pola Rp dicari lebih dulu: Rp150.015, Rp 150.015, Rp.150.015, Rp150.015,00.
 * - Pola pemisah ribuan polos: 150.015.
 * - Koma adalah desimal: akhiran ,00 dibuang; desimal lain masuk amount_flags
 *   sebagai decimal_comma dan tidak dihitung nominal.
 * - Angka polos 6 digit tanpa Rp dan tanpa pemisah ditandai unseparated_6digit,
 *   tidak dimasukkan ke amounts (OTP, tanggal, nomor referensi tidak dikira nominal).
 * - Nominal dibatasi 15 digit; lebih dari itu ditandai over_15_digits.
 * - Nominal sama dalam 1 teks hanya masuk amounts satu kali, urut kemunculan.
 */
public final class AmountParser {

    /** Batas digit nominal (§9: max_amount_digits=15). */
    public static final int MAX_AMOUNT_DIGITS = 15;

    // Pola Rp: "rp" case-insensitive tidak menempel huruf/angka, titik/spasi opsional,
    // angka berpemisah titik, akhiran koma-desimal opsional (,00 dibuang).
    private static final Pattern RP = Pattern.compile(
            "(?i)(?<![a-z0-9])rp[.\\s]*(\\d{1,3}(?:\\.\\d{3})+)(?:,(\\d{1,2}))?(?!\\d)");

    // Pola koma desimal: ribuan titik atau angka polos, lalu koma dan 2 digit desimal.
    private static final Pattern COMMA_DECIMAL = Pattern.compile(
            "(?<!\\d)(\\d{1,3}(?:\\.\\d{3})+|\\d+),(\\d{2})(?!\\d)");

    // Pola nominal berpemisah ribuan tanpa Rp; tidak boleh bersambung digit/desimal/koma.
    private static final Pattern THOUSANDS = Pattern.compile(
            "(?<![\\d.,])(\\d{1,3}(?:\\.\\d{3})+)(?!\\d|\\.\\d|,\\d)");

    // Angka polos tepat 6 digit; tidak menempel angka, desimal, atau koma.
    private static final Pattern PLAIN6 = Pattern.compile(
            "(?<![\\d.,])(\\d{6})(?!\\d|\\.\\d|,\\d)");

    /** Hasil ekstraksi: nominal unik berurutan + penanda format (§10 amounts/amount_flags). */
    public static final class AmountResult {
        public final List<Long> amounts = new ArrayList<>();
        public final List<String> flags = new ArrayList<>();
    }

    private AmountParser() {
    }

    /** Menggabungkan field teks record dengan pemisah baris (§13.3 langkah 1). */
    public static String combine(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(p);
        }
        return sb.toString();
    }

    /** Ekstraksi nominal dari gabungan teks (sudah dimasking bila masking aktif). */
    public static AmountResult extract(String combinedText) {
        AmountResult result = new AmountResult();
        if (combinedText == null || combinedText.trim().isEmpty()) {
            result.flags.add("empty");
            return result;
        }
        String text = combinedText;
        Set<Long> unique = new LinkedHashSet<>();
        Set<String> flagSet = new LinkedHashSet<>();
        List<int[]> used = new ArrayList<>();

        // 1) Koma desimal diproses lebih dulu supaya rentangnya tidak diambil pola lain.
        Matcher cm = COMMA_DECIMAL.matcher(text);
        while (cm.find()) {
            String cents = cm.group(2);
            if (!"00".equals(cents)) {
                // Desimal selain ,00 masuk flag, bukan amounts (§13.3 langkah 6).
                flagSet.add("decimal_comma");
                used.add(new int[]{cm.start(), cm.end()});
                continue;
            }
            // ,00 dibuang; bagian rupiahnya dihitung bila rentangnya belum dipakai pola lain.
            if (!overlap(used, cm.start(), cm.end()) && withinLimit(cm.group(1))) {
                long v = parseGroup(cm.group(1));
                if (v > 0) {
                    unique.add(v);
                    used.add(new int[]{cm.start(), cm.end()});
                }
            }
        }

        // 2) Pola Rp.
        Matcher rm = RP.matcher(text);
        while (rm.find()) {
            if (overlap(used, rm.start(), rm.end())) {
                continue;
            }
            String cents = rm.group(2);
            if (cents != null && !"00".equals(cents)) {
                flagSet.add("decimal_comma");
                used.add(new int[]{rm.start(), rm.end()});
                continue;
            }
            if (!withinLimit(rm.group(1))) {
                flagSet.add("over_15_digits");
                used.add(new int[]{rm.start(), rm.end()});
                continue;
            }
            long v = parseGroup(rm.group(1));
            if (v > 0) {
                unique.add(v);
            }
            used.add(new int[]{rm.start(), rm.end()});
        }

        // 3) Nominal berpemisah ribuan tanpa Rp.
        Matcher tm = THOUSANDS.matcher(text);
        while (tm.find()) {
            if (overlap(used, tm.start(), tm.end())) {
                continue;
            }
            if (!withinLimit(tm.group(1))) {
                flagSet.add("over_15_digits");
                used.add(new int[]{tm.start(), tm.end()});
                continue;
            }
            long v = parseGroup(tm.group(1));
            if (v > 0) {
                unique.add(v);
            }
            used.add(new int[]{tm.start(), tm.end()});
        }

        // 4) Angka polos 6 digit: hanya ditandai, tidak dihitung nominal (§13.3 langkah 7).
        Matcher pm = PLAIN6.matcher(text);
        while (pm.find()) {
            if (overlap(used, pm.start(), pm.end())) {
                continue;
            }
            flagSet.add("unseparated_6digit");
            used.add(new int[]{pm.start(), pm.end()});
        }

        result.amounts.addAll(unique);
        result.flags.addAll(flagSet);
        if (result.amounts.isEmpty() && result.flags.isEmpty()) {
            result.flags.add("empty");
        }
        return result;
    }

    private static boolean withinLimit(String groupedDigits) {
        return digitCount(groupedDigits) <= MAX_AMOUNT_DIGITS;
    }

    private static int digitCount(String groupedDigits) {
        int n = 0;
        for (int i = 0; i < groupedDigits.length(); i++) {
            if (Character.isDigit(groupedDigits.charAt(i))) {
                n++;
            }
        }
        return n;
    }

    private static long parseGroup(String groupedDigits) {
        StringBuilder sb = new StringBuilder(groupedDigits.length());
        for (int i = 0; i < groupedDigits.length(); i++) {
            char c = groupedDigits.charAt(i);
            if (Character.isDigit(c)) {
                sb.append(c);
            }
        }
        return Long.parseLong(sb.toString());
    }

    private static boolean overlap(List<int[]> used, int start, int end) {
        for (int[] span : used) {
            if (start < span[1] && span[0] < end) {
                return true;
            }
        }
        return false;
    }

    /** Self-test wajib hijau di CI sebelum build APK (§16.1): exit 0 bila semua kasus lulus. */
    public static void main(String[] args) {
        if (args.length == 0 || !"--selftest".equals(args[0])) {
            AmountResult r = extract(combine(args));
            System.out.println("amounts=" + r.amounts + " flags=" + r.flags);
            return;
        }
        int failed = 0;
        failed += check("pola Rp dasar", "Pembayaran Rp150.015 masuk", "[150015]", "[]");
        failed += check("Rp dengan akhiran ,00", "Rp 150.015,00 berhasil", "[150015]", "[]");
        failed += check("pemisah ribuan polos", "150.015", "[150015]", "[]");
        failed += check("OTP polos bukan nominal", "Kode OTP 123456", "[]", "[unseparated_6digit]");
        failed += check("Rp1.000 abaikan tanggal", "Pembayaran Rp1.000 pada 24/12/2025", "[1000]", "[]");
        failed += check("koma desimal", "Tagihan 1.500,15 ditolak", "[]", "[decimal_comma]");
        failed += check("6 digit polos", "150015", "[]", "[unseparated_6digit]");
        failed += check("duplikat 1 kali", "Rp150.015 dan Rp150.015", "[150015]", "[]");
        failed += check("Rp titik", "Rp.150.015 masuk", "[150015]", "[]");
        failed += check("Rp akhiran ,00 tanpa spasi", "Rp150.015,00", "[150015]", "[]");
        failed += check("lebih dari 15 digit", "Rp123.456.789.012.345.678", "[]", "[over_15_digits]");
        failed += check("tanpa nominal", "Tidak ada nominal di sini", "[]", "[empty]");
        failed += check("dua nominal beda", "Rp1.000 dan Rp2.500", "[1000, 2500]", "[]");
        failed += check("jam tidak diambil", "23:30:05 Rp150.015", "[150015]", "[]");
        failed += check("tanggal bertitik tidak diambil", "24.12.2025 Rp150.015", "[150015]", "[]");
        failed += check("nominal dan desimal campur", "Tagihan 150.015 dan kembalian 1.500,15", "[150015]", "[decimal_comma]");
        failed += check("desimal di Rp", "Rp150.015,50 ditolak", "[]", "[decimal_comma]");
        failed += check("Rp tanpa pemisah ditandai", "kosong Rp150015", "[]", "[unseparated_6digit]");
        if (failed > 0) {
            System.out.println("SELF-TEST GAGAL: " + failed + " kasus merah.");
            System.exit(1);
        }
        System.out.println("SELF-TEST LULUS: 18 kasus AmountParser hijau.");
    }

    private static int check(String label, String text, String wantAmounts, String wantFlags) {
        AmountResult r = extract(text);
        boolean ok = r.amounts.toString().equals(wantAmounts)
                && r.flags.toString().equals(wantFlags);
        System.out.println((ok ? "[OK]   " : "[GAGAL]") + " " + label + " -> amounts="
                + r.amounts + " flags=" + r.flags
                + (ok ? "" : " (harusnya " + wantAmounts + " / " + wantFlags + ")"));
        return ok ? 0 : 1;
    }
}
