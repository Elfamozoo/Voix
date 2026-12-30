package com.illyes.voix;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Personal vocabulary: manual terms used as recognition hints (context biasing). */
public final class Vocab {
    private static final String KEY = "vocab_terms";

    public static List<String> terms(Context ctx) {
        String raw = prefs(ctx).getString(KEY, "");
        List<String> out = new ArrayList<>();
        if (raw != null) {
            for (String t : raw.split("\n")) if (!t.trim().isEmpty()) out.add(t.trim());
        }
        return out;
    }

    public static void save(Context ctx, List<String> terms) {
        StringBuilder sb = new StringBuilder();
        for (String t : terms) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(t);
        }
        prefs(ctx).edit().putString(KEY, sb.toString()).apply();
    }

    /** Up to 32 hints, as one context string for tinyasr biasing. */
    public static String contextString(Context ctx) {
        List<String> t = terms(ctx);
        if (t.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(32, t.size()); i++) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(t.get(i));
        }
        return sb.toString();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("voix", Context.MODE_PRIVATE);
    }
}
