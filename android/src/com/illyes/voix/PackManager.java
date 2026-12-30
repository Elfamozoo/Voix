package com.illyes.voix;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * Language packs. French and English ship inside the APK (assets/models);
 * every other pack downloads on demand from the pinned tinyasr commit and
 * can be deleted again. Audio is never sent anywhere.
 */
public final class PackManager {
    public static final String COMMIT = "c2e03f26442ab2e4b9e14c3919a85eede2f86d84";
    private static final String BASE_URL =
            "https://raw.githubusercontent.com/dkaraush/tinyasr/" + COMMIT + "/models/";
    public static final String[] BUNDLED = {"fr-de.tzf", "en-ru-uk.tzf"};

    public static final class Pack {
        public String file;
        public String name;
        public List<String> langs = new ArrayList<>();
        public long sizeBytes;
        public String sha256; // may be null
        public boolean bundled() {
            for (String b : BUNDLED) if (b.equals(file)) return true;
            return false;
        }
    }

    public interface Progress { void onProgress(long done, long total); }

    private final Context ctx;
    private final File modelsDir;
    public final List<Pack> catalog = new ArrayList<>();

    public PackManager(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        modelsDir = new File(ctx.getFilesDir(), "models");
        //noinspection ResultOfMethodCallIgnored
        modelsDir.mkdirs();
        loadCatalog();
    }

    private void loadCatalog() {
        try (InputStream in = ctx.getAssets().open("catalog.json")) {
            byte[] buf = readAll(in);
            JSONArray arr = new JSONArray(new String(buf, StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Pack p = new Pack();
                p.file = o.getString("file");
                p.name = o.optString("name", p.file);
                p.sizeBytes = o.optLong("size_bytes", 0);
                p.sha256 = o.has("sha256") ? o.getString("sha256") : null;
                JSONArray langs = o.optJSONArray("langs");
                if (langs != null) for (int j = 0; j < langs.length(); j++) p.langs.add(langs.getString(j));
                if ("en-fa.tzf".equals(p.file)) continue; // not in the official demo catalog
                catalog.add(p);
            }
        } catch (Exception ignored) {
        }
    }

    public File modelFile(String file) { return new File(modelsDir, file); }
    public File vadFile() { return new File(modelsDir, "silero_vad.onnx"); }
    public File paraFile() { return new File(modelsDir, "tinypar.tpar"); }
    public boolean isInstalled(Pack p) { return modelFile(p.file).length() > 1_000_000; }

    public Pack packForLang(String lang) {
        for (Pack p : catalog) if (isInstalled(p) && p.langs.contains(lang)) return p;
        return null;
    }

    /** Extract bundled FR/EN + VAD + paragraph model from assets (first launch). */
    public void ensureBundled() throws Exception {
        extractAsset("models/fr-de.tzf.gz", modelFile("fr-de.tzf"));
        extractAsset("models/en-ru-uk.tzf.gz", modelFile("en-ru-uk.tzf"));
        extractAsset("models/silero_vad.onnx.gz", vadFile());
        extractAsset("models/tinypar.tpar.gz", paraFile());
    }

    private void extractAsset(String asset, File dest) throws Exception {
        if (dest.length() > 100_000) return;
        File tmp = new File(dest.getParent(), dest.getName() + ".tmp");
        try (InputStream in = new GZIPInputStream(new BufferedInputStream(ctx.getAssets().open(asset)));
             OutputStream out = new BufferedOutputStream(new FileOutputStream(tmp))) {
            copy(in, out, null, 0);
        }
        if (!tmp.renameTo(dest)) throw new IllegalStateException("rename failed: " + dest);
    }

    /** Download one pack (.gz), verify size (+ SHA-256 when known), decompress. */
    public void download(Pack p, Progress progress) throws Exception {
        File gz = new File(modelsDir, p.file + ".gz.part");
        HttpURLConnection conn = (HttpURLConnection) new URL(BASE_URL + p.file + ".gz").openConnection();
        conn.setConnectTimeout(30_000);
        conn.setReadTimeout(60_000);
        conn.setRequestProperty("User-Agent", "Voix-Android/1.0");
        try {
            int code = conn.getResponseCode();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            long total = conn.getContentLengthLong();
            if (total <= 0) total = p.sizeBytes;
            try (InputStream in = new BufferedInputStream(conn.getInputStream());
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(gz))) {
                copy(in, out, progress, total);
            }
        } finally {
            conn.disconnect();
        }
        if (p.sizeBytes > 0 && gz.length() != p.sizeBytes) {
            //noinspection ResultOfMethodCallIgnored
            gz.delete();
            throw new IllegalStateException("Taille inattendue : " + gz.length() + " / " + p.sizeBytes);
        }
        if (p.sha256 != null && !p.sha256.equals(sha256(gz))) {
            //noinspection ResultOfMethodCallIgnored
            gz.delete();
            throw new IllegalStateException("Empreinte SHA-256 incorrecte");
        }
        File dest = modelFile(p.file);
        File tmp = new File(modelsDir, p.file + ".tmp");
        try (InputStream in = new GZIPInputStream(new BufferedInputStream(new FileInputStream(gz)));
             OutputStream out = new BufferedOutputStream(new FileOutputStream(tmp))) {
            copy(in, out, null, 0);
        }
        //noinspection ResultOfMethodCallIgnored
        gz.delete();
        if (!tmp.renameTo(dest)) throw new IllegalStateException("rename failed: " + dest);
    }

    public boolean delete(Pack p) {
        if (p.bundled()) return false;
        return modelFile(p.file).delete();
    }

    private static void copy(InputStream in, OutputStream out, Progress progress, long total) throws Exception {
        byte[] buf = new byte[64 * 1024];
        long done = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            done += n;
            if (progress != null) progress.onProgress(done, total);
        }
        out.flush();
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        return bos.toByteArray();
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
