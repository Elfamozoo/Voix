package com.illyes.voix;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioManager;
import android.media.MediaRecorder;
import android.media.ToneGenerator;
import android.provider.Settings;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.EditText;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Voix — dictée locale TinyASR.
 * Français et anglais intégrés, autres langues en packs téléchargeables.
 * L'audio ne quitte jamais l'appareil.
 */
public class MainActivity extends Activity {
    private static final int REQ_MIC = 42;
    private static final int REQ_FILE = 43;
    private static final Map<String, String> LANG_NAMES = new HashMap<>();
    static {
        LANG_NAMES.put("km", "ភាសាខ្មែរ"); LANG_NAMES.put("fa", "فارسی");
        LANG_NAMES.put("uz", "O'zbekcha"); LANG_NAMES.put("ur", "اردو");
        LANG_NAMES.put("bn", "বাংলা"); LANG_NAMES.put("ta", "தமிழ்");
        LANG_NAMES.put("te", "తెలుగు"); LANG_NAMES.put("ml", "മലയാളം");
        LANG_NAMES.put("mr", "मराठी"); LANG_NAMES.put("ne", "नेपाली");
        LANG_NAMES.put("si", "සිංහල"); LANG_NAMES.put("my", "မြန်မာ");
        LANG_NAMES.put("lo", "ລາວ"); LANG_NAMES.put("th", "ไทย");
        LANG_NAMES.put("vi", "Tiếng Việt"); LANG_NAMES.put("id", "Bahasa Indonesia");
        LANG_NAMES.put("ms", "Bahasa Melayu"); LANG_NAMES.put("tl", "Tagalog");
        LANG_NAMES.put("sw", "Kiswahili"); LANG_NAMES.put("am", "አማርኛ");
        LANG_NAMES.put("ha", "Hausa"); LANG_NAMES.put("yo", "Yorùbá");
        LANG_NAMES.put("ig", "Igbo"); LANG_NAMES.put("zu", "isiZulu");
        LANG_NAMES.put("fr", "Français"); LANG_NAMES.put("en", "English");
        LANG_NAMES.put("de", "Deutsch"); LANG_NAMES.put("ru", "Русский");
        LANG_NAMES.put("uk", "Українська"); LANG_NAMES.put("es", "Español");
        LANG_NAMES.put("it", "Italiano"); LANG_NAMES.put("pt", "Português");
        LANG_NAMES.put("ar", "العربية"); LANG_NAMES.put("zh-Hans", "中文简体");
        LANG_NAMES.put("zh-Hant", "中文繁體"); LANG_NAMES.put("ja", "日本語");
        LANG_NAMES.put("ko", "한국어"); LANG_NAMES.put("hi", "हिन्दी");
        LANG_NAMES.put("tr", "Türkçe"); LANG_NAMES.put("nl", "Nederlands");
        LANG_NAMES.put("pl", "Polski"); LANG_NAMES.put("sv", "Svenska");
        LANG_NAMES.put("da", "Dansk"); LANG_NAMES.put("fi", "Suomi");
        LANG_NAMES.put("el", "Ελληνικά"); LANG_NAMES.put("he", "עברית");
        LANG_NAMES.put("fa", "فارسی"); LANG_NAMES.put("ur", "اردو");
        LANG_NAMES.put("vi", "Tiếng Việt"); LANG_NAMES.put("th", "ไทย");
        LANG_NAMES.put("id", "Bahasa Indonesia"); LANG_NAMES.put("ms", "Bahasa Melayu");
        LANG_NAMES.put("ro", "Română"); LANG_NAMES.put("hu", "Magyar");
        LANG_NAMES.put("cs", "Čeština"); LANG_NAMES.put("sk", "Slovenčina");
        LANG_NAMES.put("bg", "Български"); LANG_NAMES.put("hr", "Hrvatski");
        LANG_NAMES.put("sr", "Српски"); LANG_NAMES.put("lt", "Lietuvių");
        LANG_NAMES.put("lv", "Latviešu"); LANG_NAMES.put("et", "Eesti");
        LANG_NAMES.put("ka", "ქართული"); LANG_NAMES.put("hy", "Հայերեն");
        LANG_NAMES.put("kk", "Қазақша"); LANG_NAMES.put("uz-Latn", "Oʻzbekcha");
    }
    static String langName(String code) {
        String n = LANG_NAMES.get(code);
        return n != null ? n : code;
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private PackManager packs;
    private SharedPreferences prefs;

    private LinearLayout chipsRow;
    private TextView statusView, transcriptView, timerView;
    private WaveView levelView;
    private TextView recordLabel;
    private android.animation.ObjectAnimator pulse;
    private android.widget.ImageButton recordBtn;
    private ScrollView transcriptScroll;

    private String selectedLang = "fr";
    private long modelPtr = 0;
    private String loadedPackFile = null;
    private volatile boolean recording = false;
    private volatile boolean transcribingFile = false;
    private volatile boolean cancelFile = false;
    private volatile boolean preparing = true;
    private Thread recordThread;
    private long recordStartMs = 0;

    private static final class Word { String text; boolean join; double start = -1; double end = -1; }
    private final List<Word> committed = new ArrayList<>();
    private List<Word> partial = new ArrayList<>();

    @Override
    protected void attachBaseContext(android.content.Context base) {
        String theme = base.getSharedPreferences("voix", MODE_PRIVATE)
                .getString("theme", "system");
        if ("system".equals(theme)) { super.attachBaseContext(base); return; }
        android.content.res.Configuration cfg =
                new android.content.res.Configuration(base.getResources().getConfiguration());
        int night = "dark".equals(theme)
                ? android.content.res.Configuration.UI_MODE_NIGHT_YES
                : android.content.res.Configuration.UI_MODE_NIGHT_NO;
        cfg.uiMode = (cfg.uiMode & ~android.content.res.Configuration.UI_MODE_NIGHT_MASK) | night;
        super.attachBaseContext(base.createConfigurationContext(cfg));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("voix", MODE_PRIVATE);
        String themePref = prefs.getString("theme", "system");
        if ("dark".equals(themePref)) setTheme(R.style.AppThemeDark);
        else if ("light".equals(themePref)) setTheme(R.style.AppThemeLight);
        setContentView(R.layout.activity_main);
        View root = findViewById(R.id.root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars());
            v.setPadding(v.getPaddingLeft(), bars.top + dp(8),
                    v.getPaddingRight(), bars.bottom + dp(8));
            return insets;
        });
        selectedLang = prefs.getString("lang", "fr");
        packs = new PackManager(this);

        chipsRow = findViewById(R.id.chips);
        statusView = findViewById(R.id.status);
        transcriptView = findViewById(R.id.transcript);
        timerView = findViewById(R.id.timer);
        levelView = findViewById(R.id.level);
        recordLabel = findViewById(R.id.record_label);
        recordBtn = findViewById(R.id.btn_record);
        transcriptScroll = findViewById(R.id.transcript_scroll);

        recordBtn.setOnTouchListener((v, e) -> {
            if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(120).start();
            } else if (e.getAction() == android.view.MotionEvent.ACTION_UP
                    || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
            }
            return false;
        });
        recordBtn.setOnClickListener(v -> {
            if (transcribingFile) { cancelFile = true; setStatus("Annulation…"); }
            else if (recording) stopRecording();
            else startRecording();
        });
        findViewById(R.id.btn_file).setOnClickListener(v -> pickFile());
        findViewById(R.id.btn_copy).setOnClickListener(v -> copyTranscript());
        findViewById(R.id.btn_share).setOnClickListener(v -> shareTranscript());
        findViewById(R.id.btn_clear).setOnClickListener(v -> clearTranscript());
        findViewById(R.id.btn_languages).setOnClickListener(v -> showLanguages());
        findViewById(R.id.btn_history).setOnClickListener(v -> showHistory());
        findViewById(R.id.btn_settings).setOnClickListener(v -> showSettings());
        transcriptView.setTextSize(prefs.getInt("text_size", 21));
        findViewById(R.id.btn_vocab).setOnClickListener(v -> showVocab());
        findViewById(R.id.btn_bubble).setOnClickListener(v -> toggleBubble());
        findViewById(R.id.btn_bubble).setOnLongClickListener(v -> { showKeyboardSetup(); return true; });
        try {
            int v = TinyAsr.version();
            if (v <= 0) setStatus("Moteur TinyASR indisponible.");
        } catch (Throwable t) {
            setStatus("Moteur natif impossible à charger : " + t.getMessage());
        }
        if (!prefs.getBoolean("seen_setup", false)) showSetup();

        setStatus("Préparation des langues intégrées (français, anglais)…");
        recordBtn.setEnabled(false);
        bg.execute(() -> {
            try {
                packs.ensureBundled();
                ui.post(() -> {
                    preparing = false;
                    recordBtn.setEnabled(true);
                    refreshChips();
                    setStatus("Prêt. Français et anglais fonctionnent hors ligne.");
                });
            } catch (Throwable e) {
                ui.post(() -> setStatus("Erreur de préparation : " + e.getMessage()));
            }
        });
        renderTranscript();
        handleShareIntent(getIntent());
    }

    // ---------- UI helpers ----------
    private void setStatus(String s) { statusView.setText(s); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void refreshChips() {
        chipsRow.removeAllViews();
        List<String> langs = new ArrayList<>();
        for (String first : new String[]{"fr", "en"}) {
            if (packs.packForLang(first) != null) langs.add(first);
        }
        for (PackManager.Pack p : packs.catalog) {
            if (!packs.isInstalled(p)) continue;
            for (String l : p.langs) if (!langs.contains(l)) langs.add(l);
        }
        if (!langs.contains(selectedLang) && !langs.isEmpty()) selectedLang = langs.get(0);
        for (String lang : langs) {
            Button chip = new Button(this);
            boolean sel = lang.equals(selectedLang);
            chip.setText(langName(lang));
            chip.setAllCaps(false);
            chip.setTextSize(14);
            chip.setMinHeight(dp(44));
            chip.setPadding(dp(16), 0, dp(16), 0);
            chip.setBackgroundResource(sel ? R.drawable.bg_chip_selected : R.drawable.bg_chip);
            chip.setTextColor(getColor(sel ? R.color.background : R.color.on_surface));
            chip.setStateListAnimator(null);
            chip.setElevation(sel ? dp(3) : 0);
            chip.setContentDescription("Langue de dictée : " + langName(lang) + (sel ? ", sélectionnée" : ""));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
            lp.setMarginEnd(dp(8));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                if (recording || transcribingFile) { toast("Termine d'abord l'opération en cours."); return; }
                selectedLang = lang;
                prefs.edit().putString("lang", lang).apply();
                refreshChips();
                setStatus("Langue : " + langName(lang) + ". Appuie sur Dicter.");
            });
            chipsRow.addView(chip);
        }
    }

    private String renderWords(List<Word> words) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.size(); i++) {
            Word w = words.get(i);
            if (i > 0 && !w.join) sb.append(' ');
            sb.append(w.text);
        }
        return sb.toString();
    }

    private void renderTranscript() {
        String done = cleanDictation(renderWords(committed));
        String part = renderWords(partial);
        if (done.isEmpty() && part.isEmpty()) {
            transcriptView.setText(R.string.transcript_hint);
            transcriptView.setTextColor(getColor(R.color.on_surface_variant));
            return;
        }
        transcriptView.setTextColor(getColor(R.color.on_surface));
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(done);
        if (!part.isEmpty()) {
            if (sb.length() > 0 && (partial.isEmpty() || !partial.get(0).join)) sb.append(' ');
            int start = sb.length();
            sb.append(part);
            sb.setSpan(new StyleSpan(Typeface.ITALIC), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        transcriptView.setText(sb);
        transcriptScroll.post(() -> transcriptScroll.fullScroll(View.FOCUS_DOWN));
    }

    private String plainTranscript() {
        String done = renderWords(committed);
        String part = renderWords(partial);
        String raw = part.isEmpty() ? done.trim()
                : (done + (done.isEmpty() ? "" : " ") + part).trim();
        return cleanDictation(raw);
    }

    /** Punctuation commands + light cleanup (fillers, repeats, capitalisation). */
    static String cleanDictation(String t) {
        if (t == null || t.isEmpty()) return t == null ? "" : t;
        t = t.replaceAll("(?i)\\bà la ligne\\b", "\n");
        t = t.replaceAll("(?i)\\bnouveau paragraphe\\b", "\n\n");
        t = t.replaceAll("(?i)[. ]*\\bpoints? d'interrogation\\b\\.?", " ?");
        t = t.replaceAll("(?i)[. ]*\\bpoints? d'exclamation\\b\\.?", " !");
        t = t.replaceAll("(?i)\\s+point-virgule\\b", " ;");
        t = t.replaceAll("(?i)\\s+deux points\\b", " :");
        t = t.replaceAll("(?i)\\s+virgule\\b", ",");
        t = t.replaceAll("(?i)\\s+point\\b", ".");
        t = t.replaceAll("(?i)\\b(euh+|hum+|bah)\\b[ ,]*", "");
        t = t.replaceAll("(?i)\\b(\\w+) \\1\\b", "$1");
        t = t.replaceAll("\\s*[,;]\\s*([!?])", " $1");
        t = t.replaceAll("\\s+([,.])", "$1");
        t = t.replaceAll(" +", " ").replaceAll(" *\n *", "\n").trim();
        StringBuilder sb = new StringBuilder(t);
        boolean cap = true;
        for (int i = 0; i < sb.length(); i++) {
            char c = sb.charAt(i);
            if (cap && Character.isLetter(c)) { sb.setCharAt(i, Character.toUpperCase(c)); cap = false; }
            else if (c == '.' || c == '!' || c == '?' || c == '\n') cap = true;
        }
        return sb.toString();
    }

    private String buildSrt() {
        StringBuilder sb = new StringBuilder();
        List<Word> words = new ArrayList<>();
        for (Word w : committed) if (w.start >= 0 && !w.text.trim().isEmpty()) words.add(w);
        int idx = 1;
        for (int i = 0; i < words.size(); i += 8) {
            List<Word> chunk = words.subList(i, Math.min(words.size(), i + 8));
            double start = chunk.get(0).start;
            double end = Math.max(start + 0.5, chunk.get(chunk.size() - 1).end);
            sb.append(idx++).append("\n")
              .append(srtTime(start)).append(" --> ").append(srtTime(end)).append("\n")
              .append(cleanDictation(renderWords(chunk))).append("\n\n");
        }
        return sb.toString();
    }

    private static String srtTime(double sec) {
        long ms = Math.round(sec * 1000);
        return String.format(Locale.US, "%02d:%02d:%02d,%03d",
                ms / 3600000, (ms / 60000) % 60, (ms / 1000) % 60, ms % 1000);
    }

    private void shareTextFile(String name, String content, String mime) {
        try {
            File f = new File(getCacheDir(), name);
            Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
            Uri uri = androidxFileUri(f);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mime);
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Exporter"));
        } catch (Exception e) {
            toast("Export impossible : " + e.getMessage());
        }
    }

    private Uri androidxFileUri(File f) {
        return android.net.Uri.parse("content://com.illyes.voix.files/" + f.getName());
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void copyTranscript() {
        String t = plainTranscript();
        if (t.isEmpty()) { toast("Rien à copier pour l'instant."); return; }
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("dictée", t));
        toast("Texte copié.");
    }

    private void shareTranscript() {
        String t = plainTranscript();
        if (t.isEmpty()) { toast("Rien à partager pour l'instant."); return; }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, t);
        startActivity(Intent.createChooser(i, "Partager la dictée"));
    }

    private void clearTranscript() {
        if (recording || transcribingFile) { toast("Termine d'abord l'opération en cours."); return; }
        committed.clear();
        partial = new ArrayList<>();
        renderTranscript();
        setStatus("Texte effacé.");
    }

    // ---------- Recording ----------
    private void startRecording() {
        if (preparing) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        PackManager.Pack pack = packs.packForLang(selectedLang);
        if (pack == null) {
            setStatus("Cette langue n'est pas installée. Ouvre « Langues » pour la télécharger.");
            return;
        }
        recordBtn.setEnabled(false);
        setStatus("Chargement du modèle " + langName(selectedLang) + "…");
        bg.execute(() -> {
            try {
                ensureModelLoaded(pack);
                ui.post(this::beginCapture);
            } catch (Throwable e) {
                ui.post(() -> {
                    recordBtn.setEnabled(true);
                    setStatus("Impossible de charger le modèle : " + e.getMessage());
                });
            }
        });
    }

    private void ensureModelLoaded(PackManager.Pack pack) {
        if (modelPtr != 0 && pack.file.equals(loadedPackFile)) return;
        if (modelPtr != 0) { TinyAsr.freeModel(modelPtr); modelPtr = 0; loadedPackFile = null; }
        long m = TinyAsr.loadModel(
                packs.modelFile(pack.file).getAbsolutePath(),
                packs.vadFile().getAbsolutePath(),
                packs.paraFile().getAbsolutePath());
        if (m == 0) throw new IllegalStateException(TinyAsr.lastError());
        modelPtr = m;
        loadedPackFile = pack.file;
    }

    private void beginCapture() {
        int sampleRate = 16000;
        int minBuf = AudioRecord.getMinBufferSize(sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord recorder;
        try {
            recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minBuf, sampleRate));
        } catch (SecurityException e) {
            recordBtn.setEnabled(true);
            setStatus("Permission micro refusée.");
            return;
        }
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
            recordBtn.setEnabled(true);
            setStatus("Micro indisponible.");
            recorder.release();
            return;
        }
        long session = TinyAsr.newSession(modelPtr, selectedLang);
        String vocabCtx = Vocab.contextString(this);
        if (session != 0 && vocabCtx != null) TinyAsr.setSessionContext(session, vocabCtx);
        if (session == 0) {
            recordBtn.setEnabled(true);
            setStatus("Erreur moteur : " + TinyAsr.lastError());
            recorder.release();
            return;
        }
        recording = true;
        recordStartMs = System.currentTimeMillis();
        recordBtn.setEnabled(true);
        recordLabel.setText(R.string.stop);
        recordBtn.setBackgroundResource(R.drawable.bg_stop);
        recordBtn.setImageResource(R.drawable.ic_stop);
        startPulse();
        recordBtn.setContentDescription("Arrêter la dictée");
        setStatus("Enregistrement en " + langName(selectedLang) + "… parle normalement.");
        beep(ToneGenerator.TONE_PROP_BEEP);
        tickTimer();

        recordThread = new Thread(() -> {
            short[] buf = new short[1600]; // 100 ms
            float[] pcm = new float[1600];
            recorder.startRecording();
            try {
                while (recording) {
                    int n = recorder.read(buf, 0, buf.length);
                    if (n <= 0) continue;
                    double sum = 0;
                    for (int i = 0; i < n; i++) {
                        pcm[i] = buf[i] / 32768f;
                        sum += (double) pcm[i] * pcm[i];
                    }
                    double rms = Math.sqrt(sum / n);
                    int level = (int) Math.min(100, rms * 400);
                    ui.post(() -> levelView.setProgress(level));
                    String json = TinyAsr.push(session, pcm, n);
                    handleEvents(json);
                }
                String json = TinyAsr.finish(session);
                handleEvents(json);
            } finally {
                try { recorder.stop(); } catch (Exception ignored) {}
                recorder.release();
                TinyAsr.freeSession(session);
                ui.post(this::onRecordingStopped);
            }
        }, "voix-record");
        recordThread.start();
    }

    private void tickTimer() {
        if (!recording) return;
        long sec = (System.currentTimeMillis() - recordStartMs) / 1000;
        timerView.setText(String.format(Locale.FRANCE, "%d:%02d", sec / 60, sec % 60));
        ui.postDelayed(this::tickTimer, 500);
    }

    private void stopRecording() {
        recording = false;
        recordBtn.setEnabled(false);
        setStatus("Finalisation du texte…");
    }

    private void startPulse() {
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        stopPulse();
        pulse = android.animation.ObjectAnimator.ofFloat(recordBtn, "scaleX", 1f, 1.06f);
        pulse.setDuration(600);
        pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        pulse.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        pulse.addUpdateListener(a -> recordBtn.setScaleY((Float) a.getAnimatedValue()));
        pulse.start();
    }

    private void stopPulse() {
        if (pulse != null) { pulse.cancel(); pulse = null; }
        recordBtn.setScaleX(1f);
        recordBtn.setScaleY(1f);
    }

    private void beep(int tone) {
        try {
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60);
            tg.startTone(tone, 120);
            ui.postDelayed(tg::release, 300);
        } catch (Exception ignored) {}
    }

    private void onRecordingStopped() {
        beep(ToneGenerator.TONE_PROP_ACK);
        levelView.reset();
        recordBtn.setEnabled(true);
        recordLabel.setText(R.string.dictate);
        recordBtn.setBackgroundResource(R.drawable.bg_record);
        recordBtn.setImageResource(R.drawable.ic_mic);
        stopPulse();
        recordBtn.setContentDescription("Commencer la dictée");
        String text = plainTranscript();
        if (!text.isEmpty()) {
            saveHistory(selectedLang, text);
            setStatus("Terminé. Texte sauvegardé dans l'historique.");
        } else {
            setStatus("Aucune parole détectée. Réessaie plus près du micro.");
        }
        renderTranscript();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShareIntent(intent);
    }

    private void handleShareIntent(Intent intent) {
        if (intent == null) return;
        Uri shared = null;
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            shared = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        } else if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            shared = intent.getData();
        }
        if (shared == null) return;
        final Uri uri = shared;
        setStatus("Fichier reçu, préparation de la transcription…");
        bg.execute(() -> {
            try { packs.ensureBundled(); } catch (Throwable ignored) {}
            ui.post(() -> { preparing = false; recordBtn.setEnabled(true); refreshChips(); transcribeFile(uri); });
        });
    }

    private List<Word> parseWords(JSONArray arr) {
        List<Word> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Word w = new Word();
            w.text = o.optString("text", "");
            w.join = o.optBoolean("join", false);
            w.start = o.optDouble("start", -1);
            w.end = o.optDouble("end", -1);
            if (!w.text.isEmpty()) out.add(w);
        }
        return out;
    }

    private void handleEvents(String json) {
        try {
            JSONArray events = new JSONArray(json);
            boolean changed = false;
            for (int i = 0; i < events.length(); i++) {
                JSONObject e = events.getJSONObject(i);
                String type = e.optString("type");
                if ("commit".equals(type)) {
                    committed.addAll(parseWords(e.optJSONArray("words")));
                    partial = new ArrayList<>();
                    changed = true;
                } else if ("replace".equals(type)) {
                    committed.clear();
                    committed.addAll(parseWords(e.optJSONArray("words")));
                    partial = new ArrayList<>();
                    changed = true;
                } else if ("partial".equals(type)) {
                    List<Word> p = parseWords(e.optJSONArray("open"));
                    p.addAll(parseWords(e.optJSONArray("tail")));
                    partial = p;
                    changed = true;
                }
            }
            if (changed) ui.post(this::renderTranscript);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startRecording();
            } else {
                setStatus("Sans le micro, la dictée ne peut pas fonctionner. Tu peux l'autoriser dans les réglages de l'app.");
            }
        }
    }

    // ---------- File transcription ----------
    private void pickFile() {
        if (recording || transcribingFile || preparing) {
            toast("Termine d'abord l'opération en cours.");
            return;
        }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "video/*"});
        startActivityForResult(i, REQ_FILE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            transcribeFile(data.getData());
        }
    }

    private String fileName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) return c.getString(idx);
            }
        } catch (Exception ignored) {
        }
        return "fichier audio";
    }

    private void transcribeFile(Uri uri) {
        PackManager.Pack pack = packs.packForLang(selectedLang);
        if (pack == null) {
            setStatus("Cette langue n'est pas installée. Ouvre « Langues » pour la télécharger.");
            return;
        }
        String name = fileName(uri);
        transcribingFile = true;
        cancelFile = false;
        recordLabel.setText(R.string.cancel);
        recordBtn.setBackgroundResource(R.drawable.bg_stop);
        recordBtn.setImageResource(R.drawable.ic_stop);
        recordBtn.setContentDescription("Annuler la transcription du fichier");
        setStatus("Transcription de « " + name + " » en " + langName(selectedLang) + "…");
        bg.execute(() -> {
            long file = 0;
            try {
                ensureModelLoaded(pack);
                file = TinyAsr.newFile(modelPtr, selectedLang);
                String vocabCtx = Vocab.contextString(this);
                if (file != 0 && vocabCtx != null) TinyAsr.setFileContext(file, vocabCtx);
                if (file == 0) throw new IllegalStateException(TinyAsr.lastError());
                final long f = file;
                final boolean[] started = {false};
                AudioDecoder.decode(this, uri, new AudioDecoder.Sink() {
                    @Override public void onPcm(float[] pcm, int n) {
                        TinyAsr.pushFile(f, pcm, n);
                        drainFile(f, started);
                    }
                    @Override public void onProgress(double fraction) {
                        int pct = (int) Math.round(fraction * 100);
                        ui.post(() -> {
                            levelView.setFileProgress(pct / 100f);
                            timerView.setText(pct + " %");
                        });
                    }
                    @Override public boolean isCancelled() { return cancelFile; }
                });
                if (!cancelFile) {
                    TinyAsr.finishFile(f);
                    drainFile(f, started);
                }
                boolean cancelled = cancelFile;
                ui.post(() -> onFileDone(name, cancelled));
            } catch (Exception e) {
                ui.post(() -> onFileError(e));
            } finally {
                if (file != 0) TinyAsr.freeFile(file);
            }
        });
    }

    private void drainFile(long file, boolean[] started) {
        String json;
        while ((json = TinyAsr.nextFile(file)) != null) {
            try {
                List<Word> words = parseWords(new JSONArray(json));
                if (words.isEmpty()) continue;
                ui.post(() -> {
                    if (!started[0] && !committed.isEmpty()) {
                        Word br = new Word();
                        br.text = "\n\n";
                        br.join = true;
                        committed.add(br);
                        if (!words.isEmpty()) words.get(0).join = true;
                    }
                    started[0] = true;
                    committed.addAll(words);
                    renderTranscript();
                });
            } catch (Exception ignored) {
            }
        }
    }

    private void resetRecordButton() {
        recordBtn.setEnabled(true);
        recordLabel.setText(R.string.dictate);
        recordBtn.setBackgroundResource(R.drawable.bg_record);
        recordBtn.setImageResource(R.drawable.ic_mic);
        stopPulse();
        recordBtn.setContentDescription("Commencer la dictée");
        levelView.reset();
        timerView.setText("0:00");
    }

    private void onFileDone(String name, boolean cancelled) {
        transcribingFile = false;
        resetRecordButton();
        String text = plainTranscript();
        if (!cancelled && !text.isEmpty()) {
            saveHistory(selectedLang, text);
            setStatus("« " + name + " » transcrit. Texte sauvegardé dans l'historique.");
        } else if (cancelled) {
            setStatus("Transcription annulée. Le texte déjà reconnu est conservé.");
        } else {
            setStatus("Aucune parole détectée dans « " + name + " ».");
        }
        renderTranscript();
    }

    private void onFileError(Exception e) {
        transcribingFile = false;
        resetRecordButton();
        setStatus("Impossible de transcrire ce fichier : " + e.getMessage());
    }

    // ---------- Setup / Vocabulary / Bubble (TinyDictate equivalents) ----------
    private void showSetup() {
        new AlertDialog.Builder(this)
                .setTitle("Bienvenue dans Voix")
                .setMessage("1. Choisis ta langue (français et anglais sont intégrés, hors ligne).\n\n"
                        + "2. Appuie sur « Dicter », parle, appuie sur « Arrêter ».\n\n"
                        + "3. « Fichier » transcrit un audio ou une vidéo.\n\n"
                        + "4. « Bulle » affiche un bouton flottant : maintiens-le dans n'importe quelle app, parle, relâche — le texte est copié, prêt à coller. Appui long sur « Bulle » pour activer le clavier Voix, qui écrit directement au curseur.\n\n"
                        + "5. « Vocabulaire » aide à reconnaître tes noms et termes techniques.\n\n"
                        + "Ton audio ne quitte jamais ton téléphone.")
                .setPositiveButton("Commencer", (d, w) ->
                        prefs.edit().putBoolean("seen_setup", true).apply())
                .setOnDismissListener(d -> prefs.edit().putBoolean("seen_setup", true).apply())
                .show();
    }

    private void showVocab() {
        List<String> terms = Vocab.terms(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView info = new TextView(this);
        info.setText("Ces termes sont donnés au moteur comme indices de reconnaissance (noms, sigles, termes techniques). Touche un terme pour le supprimer.");
        info.setTextSize(14);
        root.addView(info);
        EditText input = new EditText(this);
        input.setHint("Nouveau terme (ex. pfSense, Illyes…)");
        input.setSingleLine(true);
        root.addView(input);
        ListView list = new ListView(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, new ArrayList<>(terms));
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> {
            String removed = adapter.getItem(pos);
            adapter.remove(removed);
            Vocab.save(this, adapterToList(adapter));
            toast("« " + removed + " » supprimé.");
        });
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(280)));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Vocabulaire personnel")
                .setView(root)
                .setPositiveButton("Ajouter", (d, w) -> { })
                .setNegativeButton("Fermer", null)
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String t = input.getText().toString().trim();
            if (t.isEmpty()) return;
            if (t.length() > 40) { toast("40 caractères maximum."); return; }
            adapter.add(t);
            Vocab.save(this, adapterToList(adapter));
            input.setText("");
            toast("« " + t + " » ajouté.");
        });
    }

    private List<String> adapterToList(ArrayAdapter<String> adapter) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < adapter.getCount(); i++) out.add(adapter.getItem(i));
        return out;
    }

    private boolean bubbleRunning = false;

    private void toggleBubble() {
        if (bubbleRunning) {
            stopService(new Intent(this, BubbleService.class));
            bubbleRunning = false;
            setStatus("Bulle désactivée.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            setStatus("Autorise d'abord le micro, puis réappuie sur « Bulle ».");
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Afficher la bulle")
                    .setMessage("Android demande une autorisation pour afficher la bulle par-dessus les autres apps. Active « Autoriser l'affichage par-dessus d'autres apps » pour Voix, puis reviens ici et réappuie sur « Bulle ».")
                    .setPositiveButton("Ouvrir les réglages", (d, w) -> startActivity(new Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("Plus tard", null)
                    .show();
            return;
        }
        startBubble();
    }

    private void showKeyboardSetup() {
        new AlertDialog.Builder(this)
                .setTitle("Clavier Voix : écrire au curseur")
                .setMessage("Pour dicter directement dans n'importe quel champ, active le clavier « Voix » dans les réglages, puis choisis-le avec l'icône clavier quand tu écris. Maintiens le gros bouton, parle, relâche : le texte s'écrit au curseur.\n\nLa bulle, elle, copie le texte dans le presse-papiers.")
                .setPositiveButton("Ouvrir les réglages clavier", (d, w) ->
                        startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)))
                .setNegativeButton("Plus tard", null)
                .show();
    }

    private void startBubble() {
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 44);
        }
        startForegroundService(new Intent(this, BubbleService.class));
        bubbleRunning = true;
        setStatus("Bulle active : maintiens-la dans n'importe quelle app, parle, relâche. Réappuie sur « Bulle » pour la retirer.");
        toast("Bulle activée");
    }

    // ---------- Languages ----------
    private void showLanguages() {
        if (recording || transcribingFile) { toast("Termine d'abord l'opération en cours."); return; }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView intro = new TextView(this);
        intro.setText("Français et anglais sont intégrés. Les autres langues se téléchargent une fois, puis fonctionnent hors ligne.");
        intro.setTextSize(14);
        intro.setTextColor(getColor(R.color.on_surface_variant));
        root.addView(intro);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Langues")
                .setView(root)
                .setPositiveButton("Fermer", null)
                .create();

        for (PackManager.Pack p : packs.catalog) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(8));

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(this);
            name.setText(packDisplayName(p));
            name.setTextSize(16);
            name.setTextColor(getColor(R.color.on_surface));
            name.setTextDirection(View.TEXT_DIRECTION_LTR);
            name.setGravity(Gravity.START);
            TextView sub = new TextView(this);
            sub.setTextSize(12);
            sub.setTextColor(getColor(R.color.on_surface_variant));
            texts.addView(name);
            texts.addView(sub);
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            Button action = new Button(this);
            action.setAllCaps(false);
            action.setMinHeight(dp(48));
            row.addView(action);
            list.addView(row);
            bindPackRow(p, sub, action, dialog);
        }
        dialog.show();
    }

    private String packDisplayName(PackManager.Pack p) {
        StringBuilder sb = new StringBuilder();
        int shown = Math.min(3, p.langs.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) sb.append(", ");
            sb.append(langName(p.langs.get(i)));
        }
        if (p.langs.size() > shown) {
            sb.append(" +").append(p.langs.size() - shown).append(" variantes");
        }
        return sb.length() > 0 ? sb.toString() : p.name;
    }

    private void bindPackRow(PackManager.Pack p, TextView sub, Button action, AlertDialog dialog) {
        boolean installed = packs.isInstalled(p);
        String size = String.format(Locale.FRANCE, "%.0f Mo", p.sizeBytes / 1_000_000.0);
        if (p.bundled()) {
            sub.setText(size + " · intégré à l'app");
            action.setText("Installé");
            action.setEnabled(false);
        } else if (installed) {
            sub.setText(size + " · installé, hors ligne");
            action.setText("Supprimer");
            action.setEnabled(true);
            action.setOnClickListener(v -> {
                if (p.file.equals(loadedPackFile) && modelPtr != 0) {
                    TinyAsr.freeModel(modelPtr); modelPtr = 0; loadedPackFile = null;
                }
                packs.delete(p);
                refreshChips();
                bindPackRow(p, sub, action, dialog);
                toast("Pack supprimé, espace libéré.");
            });
        } else {
            sub.setText(size + " · à télécharger");
            action.setText("Télécharger");
            action.setEnabled(true);
            action.setOnClickListener(v -> {
                action.setEnabled(false);
                action.setText("0 %");
                bg.execute(() -> {
                    try {
                        packs.download(p, (done, total) -> {
                            int pct = total > 0 ? (int) (done * 100 / total) : 0;
                            ui.post(() -> action.setText(pct + " %"));
                        });
                        ui.post(() -> {
                            refreshChips();
                            bindPackRow(p, sub, action, dialog);
                            toast(packDisplayName(p) + " installé.");
                        });
                    } catch (Exception e) {
                        ui.post(() -> {
                            bindPackRow(p, sub, action, dialog);
                            toast("Téléchargement échoué : " + e.getMessage());
                        });
                    }
                });
            });
        }
    }

    // ---------- History ----------
    private File historyFile() { return new File(getFilesDir(), "history.json"); }

    private JSONArray loadHistory() {
        try {
            File f = historyFile();
            if (!f.exists()) return new JSONArray();
            return new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void saveHistory(String lang, String text) {
        try {
            JSONArray arr = loadHistory();
            // Avoid duplicates of the same final text.
            if (arr.length() > 0 && text.equals(arr.getJSONObject(0).optString("text"))) return;
            JSONObject o = new JSONObject();
            o.put("ts", System.currentTimeMillis());
            o.put("lang", lang);
            o.put("text", text);
            String srt = buildSrt();
            if (!srt.isEmpty()) o.put("srt", srt);
            int words = text.trim().isEmpty() ? 0 : text.trim().split("\\s+").length;
            prefs.edit()
                    .putInt("stat_words", prefs.getInt("stat_words", 0) + words)
                    .putInt("stat_dictations", prefs.getInt("stat_dictations", 0) + 1)
                    .apply();
            JSONArray out = new JSONArray();
            out.put(o);
            for (int i = 0; i < arr.length() && i < 99; i++) out.put(arr.getJSONObject(i));
            Files.write(historyFile().toPath(), out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    private void showHistory() {
        JSONArray arr = loadHistory();
        if (arr.length() == 0) {
            toast("Historique vide pour l'instant.");
            return;
        }
        List<String> labels = new ArrayList<>();
        List<JSONObject> items = new ArrayList<>();
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.FRANCE);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            items.add(o);
            String text = o.optString("text");
            String preview = text.length() > 90 ? text.substring(0, 90) + "…" : text;
            labels.add(df.format(new Date(o.optLong("ts"))) + " · " + langName(o.optString("lang")) + "\n" + preview);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), 0);
        EditText search = new EditText(this);
        search.setHint("Rechercher dans l'historique…");
        search.setSingleLine(true);
        root.addView(search);
        ListView lv = new ListView(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels);
        lv.setAdapter(adapter);
        root.addView(lv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            public void onTextChanged(CharSequence c, int a, int b, int d) { adapter.getFilter().filter(c); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Historique")
                .setView(root)
                .setNeutralButton("Exporter", (d, w) -> exportHistory(items))
                .setNegativeButton("Tout effacer", (d, w) -> {
                    //noinspection ResultOfMethodCallIgnored
                    historyFile().delete();
                    toast("Historique effacé.");
                })
                .setPositiveButton("Fermer", null)
                .create();
        lv.setOnItemLongClickListener((parent, view, pos, id) -> {
            JSONObject o = items.get(pos);
            String srt = o.optString("srt");
            if (!srt.isEmpty()) shareTextFile("voix-sous-titres.srt", srt, "application/x-subrip");
            else shareTextFile("voix-dictee.txt", o.optString("text"), "text/plain");
            return true;
        });
        lv.setOnItemClickListener((parent, view, pos, id) -> {
            String text = items.get(pos).optString("text");
            committed.clear();
            Word w = new Word();
            w.text = text;
            committed.add(w);
            partial = new ArrayList<>();
            renderTranscript();
            dialog.dismiss();
        });
        dialog.show();
    }

    private void exportHistory(List<JSONObject> items) {
        StringBuilder sb = new StringBuilder("# Historique Voix\n\n");
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.FRANCE);
        for (JSONObject o : items) {
            sb.append("## ").append(df.format(new Date(o.optLong("ts"))))
              .append(" · ").append(langName(o.optString("lang"))).append("\n\n")
              .append(o.optString("text")).append("\n\n");
        }
        shareTextFile("voix-historique.md", sb.toString(), "text/markdown");
    }

    private void showSettings() {
        int words = prefs.getInt("stat_words", 0);
        int dictations = prefs.getInt("stat_dictations", 0);
        int minutesSaved = Math.max(0, Math.round(words / 40f - words / 150f));
        String theme = prefs.getString("theme", "system");
        String themeLabel = "dark".equals(theme) ? "Sombre" : "light".equals(theme) ? "Clair" : "Système";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(8), dp(20), dp(8));

        TextView stats = new TextView(this);
        stats.setText(dictations + " dictées  ·  " + words + " mots\n~" + minutesSaved + " min gagnées vs clavier");
        stats.setTextSize(15);
        stats.setTextColor(getColor(R.color.on_primary_container));
        stats.setBackgroundResource(R.drawable.bg_badge);
        stats.setPadding(dp(16), dp(14), dp(16), dp(14));
        root.addView(stats);

        String[][] rows = {
            {"Thème", themeLabel},
            {"Taille du texte", prefs.getInt("text_size", 21) + " sp"},
            {"Mises à jour", "Vérifier sur GitHub"}
        };
        AlertDialog[] holder = new AlertDialog[1];
        for (int i = 0; i < rows.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(16), dp(4), dp(16));
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            row.setClickable(true);
            TextView label = new TextView(this);
            label.setText(rows[i][0]);
            label.setTextSize(16);
            label.setTextColor(getColor(R.color.on_surface));
            row.addView(label, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView value = new TextView(this);
            value.setText(rows[i][1]);
            value.setTextSize(15);
            value.setTextColor(getColor(R.color.primary));
            row.addView(value);
            TextView chevron = new TextView(this);
            chevron.setText("  ›");
            chevron.setTextSize(18);
            chevron.setTextColor(getColor(R.color.on_surface_variant));
            row.addView(chevron);
            row.setOnClickListener(v -> {
                if (idx == 0) {
                    String[] keys = {"system", "light", "dark"};
                    String[] labels = {"Système", "Clair", "Sombre"};
                    android.widget.PopupMenu menu = new android.widget.PopupMenu(this, row);
                    for (int j = 0; j < keys.length; j++) {
                        android.view.MenuItem item = menu.getMenu().add(0, j, j, labels[j]);
                        item.setCheckable(true);
                        item.setChecked(keys[j].equals(prefs.getString("theme", "system")));
                    }
                    menu.setOnMenuItemClickListener(item -> {
                        prefs.edit().putString("theme", keys[item.getItemId()]).apply();
                        if (holder[0] != null) holder[0].dismiss();
                        recreate();
                        return true;
                    });
                    menu.show();
                } else if (idx == 1) {
                    int[] sizes = {17, 19, 21, 24, 28};
                    android.widget.PopupMenu menu = new android.widget.PopupMenu(this, row);
                    for (int j = 0; j < sizes.length; j++) {
                        android.view.MenuItem item = menu.getMenu().add(0, j, j, sizes[j] + " sp");
                        item.setCheckable(true);
                        item.setChecked(sizes[j] == prefs.getInt("text_size", 21));
                    }
                    menu.setOnMenuItemClickListener(item -> {
                        int next = sizes[item.getItemId()];
                        prefs.edit().putInt("text_size", next).apply();
                        transcriptView.setTextSize(next);
                        value.setText(next + " sp");
                        return true;
                    });
                    menu.show();
                } else {
                    if (holder[0] != null) holder[0].dismiss();
                    checkUpdates();
                }
            });
            root.addView(row);
            if (i < rows.length - 1) {
                View div = new View(this);
                div.setBackgroundColor(getColor(R.color.outline_variant));
                root.addView(div, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1));
            }
        }
        holder[0] = new AlertDialog.Builder(this)
                .setTitle("Réglages")
                .setView(root)
                .setPositiveButton("Fermer", null)
                .create();
        holder[0].show();
    }

    private void checkUpdates() {
        toast("Vérification sur GitHub…");
        bg.execute(() -> {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                        new java.net.URL("https://api.github.com/repos/Elfamozoo/Voix/releases/latest").openConnection();
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setConnectTimeout(8000);
                String body = new String(c.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                String tag = new JSONObject(body).optString("tag_name", "");
                ui.post(() -> {
                    if ("v3.1.5".equals(tag)) toast("Voix est à jour (" + tag + ").");
                    else new AlertDialog.Builder(this)
                            .setTitle("Mise à jour disponible : " + tag)
                            .setMessage("Télécharge le nouvel APK depuis GitHub Releases.")
                            .setPositiveButton("Ouvrir GitHub", (d, w) -> startActivity(new Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/Elfamozoo/Voix/releases/latest"))))
                            .setNegativeButton("Plus tard", null)
                            .show();
                });
            } catch (Exception e) {
                ui.post(() -> toast("Vérification impossible : " + e.getMessage()));
            }
        });
    }

    @Override
    protected void onDestroy() {
        recording = false;
        if (modelPtr != 0) { TinyAsr.freeModel(modelPtr); modelPtr = 0; }
        bg.shutdownNow();
        super.onDestroy();
    }
}
