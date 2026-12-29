package il.hagah.tts;

import java.util.*;

/** Splits text into short sentences and into Hebrew / English runs. */
public final class TextSplitter {
    private TextSplitter() {}

    public static final class Run {
        public final boolean hebrew;
        public final String text;
        Run(boolean hebrew, String text) { this.hebrew = hebrew; this.text = text; }
    }

    public static boolean isHebrew(char c) { return c >= 0x0591 && c <= 0x05F4; }

    private static boolean isLatin(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= 0xC0 && c <= 0x24F);
    }

    /** Digits and punctuation stay with the surrounding language. */
    public static List<Run> runs(String text, boolean defaultHebrew) {
        List<Run> out = new ArrayList<>();
        Boolean cur = null;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Boolean lang = isHebrew(c) ? Boolean.TRUE : isLatin(c) ? Boolean.FALSE : null;
            if (lang == null) continue;
            if (cur == null) cur = lang;
            else if (!cur.equals(lang)) {
                int cut = i;
                // a number right before the new word belongs to it only in English -> Hebrew
                while (cut > start && !Character.isWhitespace(text.charAt(cut - 1))) cut--;
                if (cut <= start) cut = i;
                add(out, cur, text.substring(start, cut));
                start = cut;
                cur = lang;
            }
        }
        add(out, cur == null ? defaultHebrew : cur, text.substring(start));
        return out;
    }

    private static void add(List<Run> out, boolean he, String s) {
        if (!s.trim().isEmpty()) out.add(new Run(he, s.trim()));
    }

    /** Short chunks give a fast first sound and allow stopping quickly. */
    public static List<String> sentences(String text, int max) {
        List<String> out = new ArrayList<>();
        for (String s : text.split("(?<=[.!?;])\\s+|\\n+")) {
            s = s.trim();
            while (s.length() > max) {
                int cut = s.lastIndexOf(',', max);
                if (cut < max / 3) cut = s.lastIndexOf(' ', max);
                if (cut <= 0) cut = max - 1;
                out.add(s.substring(0, cut + 1).trim());
                s = s.substring(cut + 1).trim();
            }
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }
}
