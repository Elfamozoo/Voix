package com.illyes.voix;

import android.inputmethodservice.InputMethodService;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Voix keyboard: hold the big button, speak, release — text is committed
 * at the cursor in any app. This replaces the accessibility insertion,
 * which Play Protect blocks for sideloaded apps.
 */
public class VoixIme extends InputMethodService {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private PackManager packs;
    private long modelPtr = 0;
    private String loadedPackFile = null;
    private volatile boolean recording = false;
    private Button dictateBtn;
    private TextView statusView;
    private ToneGenerator tones;

    @Override
    public void onCreate() {
        super.onCreate();
        packs = new PackManager(this);
        tones = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60);
    }

    @Override
    public View onCreateInputView() {
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(12), pad, dp(16));
        root.setBackgroundColor(getColor(R.color.background));

        statusView = new TextView(this);
        statusView.setText("Maintiens le bouton, parle, relâche : le texte s'écrit au curseur.");
        statusView.setTextSize(14);
        statusView.setTextColor(getColor(R.color.on_surface_variant));
        root.addView(statusView);

        dictateBtn = new Button(this);
        dictateBtn.setText("Maintenir pour dicter");
        dictateBtn.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_mic, 0, 0, 0);
        dictateBtn.setCompoundDrawablePadding(dp(8));
        dictateBtn.setTextSize(18);
        dictateBtn.setTextColor(getColor(R.color.on_primary));
        dictateBtn.setBackgroundResource(R.drawable.bg_pill);
        dictateBtn.setElevation(dp(4));
        dictateBtn.setContentDescription("Maintenir pour dicter, relâcher pour insérer le texte");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(72));
        lp.topMargin = dp(12);
        root.addView(dictateBtn, lp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button space = smallButton("Espace", v -> commit(" "));
        Button enter = smallButton("Entrée", v -> commit("\n"));
        Button back = smallButton("Effacer", v -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.deleteSurroundingText(1, 0);
        });
        Button switchKb = smallButton("Clavier", v -> switchToPreviousInputMethod());
        row.addView(space, weight());
        row.addView(enter, weight());
        row.addView(back, weight());
        row.addView(switchKb, weight());
        root.addView(row);

        dictateBtn.setOnTouchListener((v, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startDictation();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    recording = false;
                    return true;
            }
            return false;
        });
        return root;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, dp(56), 1f);
    }

    private Button smallButton(String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(15);
        b.setTextColor(getColor(R.color.on_surface));
        b.setBackgroundResource(R.drawable.bg_action);
        b.setElevation(dp(1));
        b.setOnClickListener(click);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void commit(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(text, 1);
    }

    private String selectedLang() {
        return getSharedPreferences("voix", MODE_PRIVATE).getString("lang", "fr");
    }

    private void setStatus(String s) {
        ui.post(() -> { if (statusView != null) statusView.setText(s); });
    }

    private void startDictation() {
        if (recording) return;
        String lang = selectedLang();
        PackManager.Pack pack = packs.packForLang(lang);
        if (pack == null) {
            Toast.makeText(this, "Langue non installée : ouvre Voix → Langues.", Toast.LENGTH_LONG).show();
            return;
        }
        recording = true;
        dictateBtn.setText("Enregistrement… relâche pour insérer");
        bg.execute(() -> {
            try {
                packs.ensureBundled();
                if (modelPtr == 0 || !pack.file.equals(loadedPackFile)) {
                    if (modelPtr != 0) TinyAsr.freeModel(modelPtr);
                    modelPtr = TinyAsr.loadModel(
                            packs.modelFile(pack.file).getAbsolutePath(),
                            packs.vadFile().getAbsolutePath(),
                            packs.paraFile().getAbsolutePath());
                    loadedPackFile = pack.file;
                    if (modelPtr == 0) throw new IllegalStateException(TinyAsr.lastError());
                }
                runCapture(lang);
            } catch (Throwable t) {
                recording = false;
                ui.post(() -> {
                    dictateBtn.setText("Maintenir pour dicter");
        dictateBtn.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_mic, 0, 0, 0);
        dictateBtn.setCompoundDrawablePadding(dp(8));
                    setStatus("Erreur : " + t.getMessage());
                });
            }
        });
    }

    private void runCapture(String lang) {
        int sampleRate = 16000;
        int minBuf = AudioRecord.getMinBufferSize(sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                Math.max(minBuf, sampleRate));
        long session = TinyAsr.newSession(modelPtr, lang);
        if (session == 0) {
            recorder.release();
            throw new IllegalStateException(TinyAsr.lastError());
        }
        String ctx = Vocab.contextString(this);
        if (ctx != null) TinyAsr.setSessionContext(session, ctx);
        List<String> words = new ArrayList<>();
        List<Boolean> joins = new ArrayList<>();
        tones.startTone(ToneGenerator.TONE_PROP_BEEP, 120);
        recorder.startRecording();
        short[] buf = new short[1600];
        float[] pcm = new float[1600];
        try {
            while (recording) {
                int n = recorder.read(buf, 0, buf.length);
                if (n <= 0) continue;
                for (int i = 0; i < n; i++) pcm[i] = buf[i] / 32768f;
                collect(TinyAsr.push(session, pcm, n), words, joins);
            }
            collect(TinyAsr.finish(session), words, joins);
        } finally {
            try { recorder.stop(); } catch (Exception ignored) {}
            recorder.release();
            TinyAsr.freeSession(session);
        }
        tones.startTone(ToneGenerator.TONE_PROP_ACK, 120);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.size(); i++) {
            if (sb.length() > 0 && !joins.get(i)) sb.append(' ');
            sb.append(words.get(i));
        }
        String text = sb.toString().trim();
        ui.post(() -> {
            dictateBtn.setText("Maintenir pour dicter");
        dictateBtn.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_mic, 0, 0, 0);
        dictateBtn.setCompoundDrawablePadding(dp(8));
            if (text.isEmpty()) {
                setStatus("Aucune parole détectée. Réessaie.");
            } else {
                InputConnection ic = getCurrentInputConnection();
                CharSequence before = ic != null ? ic.getTextBeforeCursor(1, 0) : null;
                String sep = (before != null && before.length() > 0
                        && !before.toString().endsWith(" ")
                        && !before.toString().endsWith("\n")) ? " " : "";
                commit(sep + text);
                setStatus("Texte inséré. Maintiens pour dicter la suite.");
            }
        });
    }

    private void collect(String json, List<String> words, List<Boolean> joins) {
        try {
            JSONArray events = new JSONArray(json);
            for (int i = 0; i < events.length(); i++) {
                JSONObject e = events.getJSONObject(i);
                String type = e.optString("type");
                if ("commit".equals(type) || "replace".equals(type)) {
                    if ("replace".equals(type)) { words.clear(); joins.clear(); }
                    JSONArray arr = e.optJSONArray("words");
                    if (arr == null) continue;
                    for (int j = 0; j < arr.length(); j++) {
                        JSONObject w = arr.getJSONObject(j);
                        String t = w.optString("text", "");
                        if (!t.isEmpty()) { words.add(t); joins.add(w.optBoolean("join", false)); }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        recording = false;
        if (modelPtr != 0) TinyAsr.freeModel(modelPtr);
        if (tones != null) tones.release();
        bg.shutdownNow();
        super.onDestroy();
    }
}
