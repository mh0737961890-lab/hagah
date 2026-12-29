package il.hagah.tts;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;

public class GetSampleText extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String lang = getIntent().getStringExtra("language");
        String text = "eng".equals(lang) ? "In two hundred meters, turn right." : "בעוד 200 מטר פנה ימינה";
        setResult(TextToSpeech.LANG_AVAILABLE, new Intent().putExtra(TextToSpeech.Engine.EXTRA_SAMPLE_TEXT, text));
        finish();
    }
}
