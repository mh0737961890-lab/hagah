package il.hagah.tts;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final int OPEN = 1;
    private final Handler main = new Handler(Looper.getMainLooper());
    private EditText text;
    private TextView state;
    private Button offer;
    private String offeredClip;
    private boolean checkClipboard;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            String[] langs = {"אוטומטית", "עברית", "English"};
            state.setText("מצב: " + ReadingService.status + "   |   שפה: " + langs[Prefs.language(MainActivity.this)]);
            main.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(6, 10, 24));
        scroll.setFitsSystemWindows(true);
        LinearLayout root = column();
        root.setPadding(dp(16), dp(16), dp(16), dp(32));
        scroll.addView(root);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_logo);
        root.addView(logo, new LinearLayout.LayoutParams(-1, dp(120)));
        TextView title = label("הַגָּה", 34);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        state = label("", 16);
        state.setGravity(Gravity.CENTER);
        root.addView(state);

        offer = button("להקריא את הטקסט שהועתק?", v -> {
            text.setText(offeredClip);
            offer.setVisibility(View.GONE);
            play();
        });
        offer.setVisibility(View.GONE);
        root.addView(offer);

        text = new EditText(this);
        text.setHint("כתוב או הדבק טקסט");
        text.setTextColor(Color.WHITE);
        text.setHintTextColor(Color.GRAY);
        text.setMinLines(4);
        text.setMaxLines(10);
        text.setGravity(Gravity.TOP);
        root.addView(text);

        root.addView(button("▶  השמע", v -> play()));
        root.addView(button("■  עצור", v -> ReadingService.send(this, ReadingService.STOP)));
        root.addView(button("הדבק", v -> {
            String c = clip();
            if (c == null) toast("הלוח ריק");
            else text.setText(c);
        }));
        root.addView(button("פתח קובץ (PDF, Word, TXT)", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            startActivityForResult(i, OPEN);
        }));

        root.addView(label("שפת הקראה", 18));
        Spinner lang = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new String[]{"זיהוי אוטומטי", "עברית", "אנגלית"});
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        lang.setAdapter(a);
        lang.setBackgroundColor(Color.LTGRAY);
        lang.setSelection(Prefs.language(this));
        lang.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { Prefs.setLanguage(MainActivity.this, pos); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        root.addView(lang, new LinearLayout.LayoutParams(-1, dp(52)));

        speedControl(root, "מהירות בעברית", true);
        speedControl(root, "מהירות באנגלית", false);

        root.addView(button("בחירת הַגָּה כמנוע ההקראה של Android", v -> {
            try {
                startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
            } catch (ActivityNotFoundException e) {
                toast("פתח: הגדרות ← פלט טקסט לדיבור");
            }
        }));
        root.addView(button("אודות ורישיונות", v -> new AlertDialog.Builder(this).setTitle("הַגָּה " + BuildConfig.VERSION_NAME)
                .setMessage("נבנה: " + BuildConfig.BUILD_DATE + "\n\n" + getString(R.string.licenses))
                .setPositiveButton("סגור", null).show()));
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            new AlertDialog.Builder(this).setMessage("כדי להציג כפתורי השהיה ועצירה בזמן ההקראה, נדרשת הרשאה להתראות.")
                    .setPositiveButton("המשך", (d, w) -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2))
                    .setNegativeButton("לא עכשיו", null).show();
        }
        new Thread(() -> {
            try {
                Engine.get(this);
            } catch (Throwable t) {
                main.post(() -> toast("ההקראה אינה זמינה: " + t.getMessage()));
            }
        }).start();
        if (b == null) handle(getIntent());
        checkClipboard = true;
    }

    private void speedControl(LinearLayout root, String name, boolean hebrew) {
        root.addView(label(name, 18));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        SeekBar bar = new SeekBar(this);
        bar.setMax(Math.round((Prefs.MAX - Prefs.MIN) * 100));
        EditText num = new EditText(this);
        num.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        num.setTextColor(Color.WHITE);
        num.setSingleLine();
        Runnable show = () -> {
            float v = Prefs.speed(this, hebrew);
            bar.setProgress(Math.round((v - Prefs.MIN) * 100));
            num.setText(String.format(Locale.US, "%.2f", v));
        };
        show.run();
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (!user) return;
                float v = Prefs.MIN + p / 100f;
                Prefs.setSpeed(MainActivity.this, hebrew, v);
                num.setText(String.format(Locale.US, "%.2f", v));
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        num.setOnEditorActionListener((v, id, e) -> {
            try {
                Prefs.setSpeed(this, hebrew, Float.parseFloat(num.getText().toString()));
            } catch (NumberFormatException ignored) {
            }
            show.run();
            return false;
        });
        row.addView(bar, new LinearLayout.LayoutParams(0, dp(52), 1));
        row.addView(num, new LinearLayout.LayoutParams(dp(72), -2));
        root.addView(row);
        root.addView(button("איפוס מהירות", v -> {
            Prefs.setSpeed(this, hebrew, 1f);
            show.run();
        }));
    }

    private void play() {
        String t = text.getText().toString().trim();
        if (t.isEmpty()) {
            toast("אין טקסט להקראה");
            return;
        }
        ReadingService.pendingText = t;
        ReadingService.send(this, ReadingService.PLAY);
    }

    private void handle(Intent i) {
        if (i == null || i.getAction() == null) return;
        String a = i.getAction();
        Uri uri = null;
        CharSequence shared = null;
        if (Intent.ACTION_SEND.equals(a)) {
            shared = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            uri = i.getParcelableExtra(Intent.EXTRA_STREAM);
        } else if (Intent.ACTION_VIEW.equals(a)) uri = i.getData();
        else if (Build.VERSION.SDK_INT >= 23 && Intent.ACTION_PROCESS_TEXT.equals(a)) {
            shared = i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        } else if ("il.hagah.READ_CLIPBOARD".equals(a)) {
            checkClipboard = true;
            return;
        }
        // only content:// is accepted, so another app cannot point us at our private files
        if (uri != null && "content".equals(uri.getScheme())) open(uri);
        else if (shared != null) text.setText(shared);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handle(i);
    }

    private void open(Uri uri) {
        toast("פותח קובץ…");
        new Thread(() -> {
            try {
                String s = DocumentReader.read(this, uri);
                main.post(() -> {
                    // very long text stays out of the edit box and goes straight to the reader
                    if (s.length() > 100_000) {
                        ReadingService.pendingText = s;
                        ReadingService.send(this, ReadingService.PLAY);
                    } else text.setText(s);
                });
            } catch (Throwable e) {
                main.post(() -> new AlertDialog.Builder(this).setTitle("לא ניתן לפתוח את הקובץ")
                        .setMessage(e.getMessage()).setPositiveButton("סגור", null).show());
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == OPEN && res == RESULT_OK && data != null && data.getData() != null) open(data.getData());
    }

    private String clip() {
        ClipboardManager m = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData d = m.getPrimaryClip();
        if (d == null || d.getItemCount() == 0) return null;
        CharSequence s = d.getItemAt(0).getText();
        return s == null || s.toString().trim().isEmpty() ? null : s.toString();
    }

    /** Android allows reading the clipboard only while we are on screen. */
    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus || !checkClipboard) return;
        checkClipboard = false;
        String c = clip();
        if (c != null && !c.equals(text.getText().toString())) {
            offeredClip = c;
            offer.setVisibility(View.VISIBLE);
        }
    }

    @Override protected void onRestart() { super.onRestart(); checkClipboard = true; }
    @Override protected void onResume() { super.onResume(); refresh.run(); }
    @Override protected void onPause() { main.removeCallbacks(refresh); super.onPause(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView label(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setPadding(0, dp(8), 0, dp(4));
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(19);
        b.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.rgb(20, 60, 140));
        g.setCornerRadius(dp(14));
        b.setBackground(g);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(60));
        p.topMargin = dp(10);
        b.setLayoutParams(p);
        return b;
    }
}
