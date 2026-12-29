package il.hagah.tts;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TextTest {
    private static void he(String in, String out) { assertEquals(out, HebrewNumbers.normalize(in)); }

    @Test public void navigationNumbers() {
        he("בעוד 200 מטר פנה ימינה", "בעוד מאתיים מטר פנה ימינה");
        he("בעוד 1.5 ק\"מ צא ביציאה 3", "בעוד קילומטר וחצי צא ביציאה שלוש");
        he("בעוד 1 קילומטר", "בעוד קילומטר אחד");
        he("בעוד 2 דקות", "בעוד שתי דקות");
        he("ב-500 מטר", "בחמש מאות מטר");
        he("80 קמ\"ש", "שמונים קילומטר לשעה");
    }

    @Test public void mixedLanguages() {
        assertEquals(3, TextSplitter.runs("פנה ימינה לרחוב Main Street ואז שמאלה", true).size());
    }
}
