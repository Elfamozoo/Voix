package com.illyes.voix;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Floating hold-to-talk bubble: Android equivalent of holding Option on macOS.
 * Hold the bubble, speak, release — text is inserted at the cursor
 * (accessibility) or copied to the clipboard as a fallback.
 */
public class BubbleService extends Service {
    private WindowManager wm;
    private ImageButton bubble;
    private WindowManager.LayoutParams params;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private PackManager packs;
    private long modelPtr = 0;
    private String loadedPackFile = null;
    private volatile boolean recording = false;
    private ToneGenerator tones;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        packs = new PackManager(this);
        tones = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60);
        startForegroundNotification();
        showBubble();
    }

    private void startForegroundNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                "voix_bubble", "Bulle de dictée", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "voix_bubble")
                .setContentTitle("Voix — bulle active")
                .setContentText("Maintiens la bulle pour dicter dans n'importe quelle app.")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(1, n);
        }
    }

    private void showBubble() {
        wm = getSystemService(WindowManager.class);
        bubble = new ImageButton(this);
        bubble.setImageResource(R.drawable.ic_mic);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFC2410C, 0xFFC2410C});
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bubble.setBackground(bg);
        bubble.setElevation(10 * getResources().getDisplayMetrics().density);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        bubble.setPadding(pad, pad, pad, pad);
        bubble.setContentDescription("Maintenir pour dicter, relâcher pour insérer le texte");
        int size = (int) (64 * getResources().getDisplayMetrics().density);
        params = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.END;
        params.x = 24;
        params.y = 240;
        bubble.setOnTouchListener(new android.view.View.OnTouchListener() {
            private float downX, downY;
            private int startX, startY;
            private boolean moved;
            @Override
            public boolean onTouch(android.view.View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX(); downY = e.getRawY();
                        startX = params.x; startY = params.y; moved = false;
                        startDictation();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                        if (Math.abs(dx) > 24 || Math.abs(dy) > 24) moved = true;
                        if (moved) {
                            params.x = startX - (int) dx;
                            params.y = startY + (int) dy;
                            wm.updateViewLayout(bubble, params);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        stopDictation();
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, params);
    }

    private String selectedLang() {
        SharedPreferences p = getSharedPreferences("voix", MODE_PRIVATE);
        return p.getString("lang", "fr");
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
        bubble.setImageResource(R.drawable.ic_stop);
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
                    bubble.setImageResource(R.drawable.ic_mic);
                    Toast.makeText(this, "Voix : " + t.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void stopDictation() {
        recording = false;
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
        List<String> committed = new ArrayList<>();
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
                collect(TinyAsr.push(session, pcm, n), committed, joins);
            }
            collect(TinyAsr.finish(session), committed, joins);
        } finally {
            try { recorder.stop(); } catch (Exception ignored) {}
            recorder.release();
            TinyAsr.freeSession(session);
        }
        tones.startTone(ToneGenerator.TONE_PROP_ACK, 120);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < committed.size(); i++) {
            if (sb.length() > 0 && !joins.get(i)) sb.append(' ');
            sb.append(committed.get(i));
        }
        String text = sb.toString().trim();
        ui.post(() -> {
            bubble.setImageResource(R.drawable.ic_mic);
            if (text.isEmpty()) {
                Toast.makeText(this, "Aucune parole détectée.", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            cm.setPrimaryClip(ClipData.newPlainText("dictée", text));
            Toast.makeText(this, "Texte copié — colle-le où tu veux. (Le clavier Voix écrit directement au curseur.)", Toast.LENGTH_LONG).show();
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
        if (bubble != null && wm != null) wm.removeView(bubble);
        if (modelPtr != 0) TinyAsr.freeModel(modelPtr);
        if (tones != null) tones.release();
        bg.shutdownNow();
        super.onDestroy();
    }
}
