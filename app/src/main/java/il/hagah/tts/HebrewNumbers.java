package il.hagah.tts;

import java.util.*;
import java.util.regex.*;

/** Rewrites digits and common abbreviations into spoken Hebrew before phonemization. */
public final class HebrewNumbers {
    private HebrewNumbers() {}

    private static final String[] F = {"","אחת","שתיים","שלוש","ארבע","חמש","שש","שבע","שמונה","תשע","עשר"};
    private static final String[] M = {"","אחד","שניים","שלושה","ארבעה","חמישה","שישה","שבעה","שמונה","תשעה","עשרה"};
    private static final String[] TENS = {"","","עשרים","שלושים","ארבעים","חמישים","שישים","שבעים","שמונים","תשעים"};
    private static final String[] HUND = {"","מאה","מאתיים","שלוש מאות","ארבע מאות","חמש מאות","שש מאות","שבע מאות","שמונה מאות","תשע מאות"};
    private static final Set<String> MASC = new HashSet<>(Arrays.asList(
            "מטר","מטרים","קילומטר","קילומטרים","שקל","שקלים","ימים","אחוז","אחוזים","רמזורים","חודשים","שבועות","צמתים","אנשים"));

    private static final Pattern NUM = Pattern.compile("(\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.(\\d+))?");

    public static String normalize(String text) {
        String s = text.replaceAll("ק[\"״]מ\\s*/\\s*ש(?:עה|['׳])?", "קילומטר לשעה")
                .replaceAll("קמ[\"״]ש", "קילומטר לשעה")
                .replaceAll("ק[\"״]מ", "קילומטר")
                .replaceAll("(\\d)\\s*מ['׳](?![א-ת])", "$1 מטר")
                .replaceAll("(?<![א-ת])רח['׳]", "רחוב")
                .replaceAll("(?<![א-ת])שד['׳]", "שדרות")
                .replaceAll("(\\d{1,2}):00(?!\\d)", "$1")
                .replace("%", " אחוז");
        // "ב-200" -> "ב200": the prefix letter attaches to the spoken word
        s = s.replaceAll("(?<![א-ת])([ובלמהכש]{1,2})[-־](?=\\d)", "$1");

        Matcher m = NUM.matcher(s);
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (m.find()) {
            if (m.start() < last) continue;
            out.append(s, last, m.start());
            String digits = m.group(1).replace(",", "");
            String frac = m.group(2);
            String after = s.substring(m.end());
            Matcher next = Pattern.compile("^\\s+([א-ת]+)").matcher(after);
            String noun = next.find() ? next.group(1) : null;
            boolean masc = noun != null && MASC.contains(noun);
            int end = m.end();
            String words;
            if (digits.length() > 9 || (digits.length() > 1 && digits.charAt(0) == '0')) {
                words = spell(digits);
                if (frac != null) words += " נקודה " + spell(frac);
            } else {
                long n = Long.parseLong(digits);
                if (frac != null) {
                    boolean half = frac.equals("5");
                    if (half && n >= 1 && noun != null && (noun.equals("קילומטר") || noun.equals("מטר"))) {
                        words = n == 1 ? noun + " וחצי" : count(n, true, true) + " וחצי " + noun;
                        end += next.end();
                    } else {
                        words = cardinal(n, masc) + " נקודה " + (frac.length() > 2 || frac.startsWith("0") ? spell(frac) : cardinal(Long.parseLong(frac), false));
                    }
                } else if (n == 1 && noun != null && (masc || noun.equals("דקה") || noun.equals("שעה"))) {
                    words = noun + (masc ? " אחד" : " אחת");
                    end += next.end();
                } else {
                    boolean counting = noun != null && (masc || noun.equals("דקות") || noun.equals("שעות") || noun.equals("שניות"));
                    words = count(n, masc, counting);
                }
            }
            out.append(words);
            last = end;
        }
        out.append(s.substring(last));
        return out.toString();
    }

    private static String count(long n, boolean masc, boolean beforeNoun) {
        if (n == 2 && beforeNoun) return masc ? "שני" : "שתי";
        return cardinal(n, masc);
    }

    private static String spell(String digits) {
        StringBuilder b = new StringBuilder();
        for (char c : digits.toCharArray()) {
            if (b.length() > 0) b.append(' ');
            b.append(c == '0' ? "אפס" : F[c - '0']);
        }
        return b.toString();
    }

    static String cardinal(long n, boolean masc) {
        if (n == 0) return "אפס";
        List<String> parts = new ArrayList<>();
        long millions = n / 1_000_000;
        n %= 1_000_000;
        if (millions == 1) parts.add("מיליון");
        else if (millions == 2) parts.add("שני מיליון");
        else if (millions > 2) parts.add(cardinal(millions, true) + " מיליון");
        long th = n / 1000;
        n %= 1000;
        if (th == 1) parts.add("אלף");
        else if (th == 2) parts.add("אלפיים");
        else if (th >= 3 && th <= 10) {
            String[] c = {"","","","שלושת","ארבעת","חמשת","ששת","שבעת","שמונת","תשעת","עשרת"};
            parts.add(c[(int) th] + " אלפים");
        } else if (th > 10) parts.add(cardinal(th, true) + " אלף");
        int h = (int) (n / 100), r = (int) (n % 100);
        if (h > 0) parts.add(HUND[h]);
        if (r > 0) {
            String[] u = masc ? M : F;
            if (r <= 10) parts.add(u[r]);
            else if (r < 20) {
                if (r == 11) parts.add(masc ? "אחד עשר" : "אחת עשרה");
                else if (r == 12) parts.add(masc ? "שנים עשר" : "שתים עשרה");
                else {
                    String[] teenF = {"","","","שלוש","ארבע","חמש","שש","שבע","שמונה","תשע"};
                    parts.add(masc ? M[r - 10] + " עשר" : teenF[r - 10] + " עשרה");
                }
            } else {
                parts.add(TENS[r / 10]);
                if (r % 10 > 0) parts.add(u[r % 10]);
            }
        }
        // "ו" before the last element: מאה וחמישים, אלף ומאתיים
        if (parts.size() > 1) {
            int i = parts.size() - 1;
            parts.set(i, "ו" + parts.get(i));
        }
        return String.join(" ", parts);
    }
}
