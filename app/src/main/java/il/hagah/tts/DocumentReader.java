package il.hagah.tts;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Xml;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import org.xmlpull.v1.XmlPullParser;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Extracts text from TXT, PDF and Word (.docx) files. */
final class DocumentReader {
    private DocumentReader() {}
    private static final int MAX = 20 * 1024 * 1024;

    static String read(Context c, Uri uri) throws Exception {
        ContentResolver r = c.getContentResolver();
        String name = "";
        try (Cursor q = r.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst()) name = q.getString(0);
        } catch (Exception ignored) {
        }
        if (name == null || name.isEmpty()) name = String.valueOf(uri.getLastPathSegment());
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        String type = String.valueOf(r.getType(uri));
        try (InputStream in = r.openInputStream(uri)) {
            if (lower.endsWith(".pdf") || type.equals("application/pdf")) {
                PDFBoxResourceLoader.init(c);
                try (PDDocument d = PDDocument.load(in)) {
                    PDFTextStripper s = new PDFTextStripper();
                    s.setSortByPosition(true);
                    String text = s.getText(d);
                    if (text.trim().isEmpty()) throw new IOException("ב-PDF אין טקסט (ייתכן שהוא סרוק כתמונה)");
                    return text;
                }
            }
            if (lower.endsWith(".docx") || type.contains("wordprocessingml")) return docx(in);
            if (lower.endsWith(".txt") || type.startsWith("text/")) return decode(bytes(in));
        }
        throw new IOException("סוג הקובץ אינו נתמך (נתמכים: PDF, DOCX, TXT)");
    }

    private static byte[] bytes(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (b.size() + n > MAX) throw new IOException("הקובץ גדול מדי");
            b.write(buf, 0, n);
        }
        return b.toByteArray();
    }

    private static String decode(byte[] b) throws IOException {
        if (b.length > 1 && ((b[0] == -1 && b[1] == -2) || (b[0] == -2 && b[1] == -1))) return new String(b, "UTF-16");
        try {
            String s = Charset.forName("UTF-8").newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(b)).toString();
            return s.startsWith("\uFEFF") ? s.substring(1) : s;
        } catch (CharacterCodingException e) {
            return new String(b, "windows-1255");
        }
    }

    private static String docx(InputStream in) throws Exception {
        ZipInputStream z = new ZipInputStream(in);
        ZipEntry e;
        while ((e = z.getNextEntry()) != null) {
            if (!e.getName().equals("word/document.xml")) continue;
            XmlPullParser p = Xml.newPullParser();
            p.setInput(new ByteArrayInputStream(bytes(z)), "UTF-8");
            StringBuilder out = new StringBuilder();
            boolean text = false;
            for (int t = p.next(); t != XmlPullParser.END_DOCUMENT; t = p.next()) {
                if (t == XmlPullParser.START_TAG) {
                    if ("w:t".equals(p.getName())) text = true;
                    else if ("w:tab".equals(p.getName()) || "w:br".equals(p.getName())) out.append(' ');
                } else if (t == XmlPullParser.END_TAG) {
                    if ("w:t".equals(p.getName())) text = false;
                    else if ("w:p".equals(p.getName())) out.append('\n');
                } else if (t == XmlPullParser.TEXT && text) out.append(p.getText());
            }
            return out.toString();
        }
        throw new IOException("קובץ Word לא תקין");
    }
}
