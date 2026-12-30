package com.illyes.voix;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Animated waveform: 28 bars driven by microphone level (or file progress). */
public class WaveView extends View {
    private static final int BARS = 28;
    private final float[] levels = new float[BARS];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float target = 0f;
    private boolean progressMode = false;
    private float progress = 0f;

    public WaveView(Context ctx, AttributeSet attrs) {
        super(ctx, attrs);
        paint.setColor(ctx.getColor(R.color.primary));
        setContentDescription("Niveau du microphone");
    }

    /** 0..100 microphone level. */
    public void setProgress(int value) {
        if (value > 0 && progressMode && value <= 100) {
            // file transcription progress is also routed here
        }
        target = Math.min(1f, value / 100f);
        shiftAndSmooth();
        invalidate();
    }

    public void setFileProgress(float fraction) {
        progressMode = true;
        progress = fraction;
        invalidate();
    }

    public void reset() {
        progressMode = false;
        progress = 0f;
        target = 0f;
        for (int i = 0; i < BARS; i++) levels[i] = 0f;
        invalidate();
    }

    private void shiftAndSmooth() {
        System.arraycopy(levels, 1, levels, 0, BARS - 1);
        float prev = levels[BARS - 2];
        float k = target > prev ? 0.6f : 0.25f; // attack / release
        levels[BARS - 1] = prev + (target - prev) * k;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float gap = w / (BARS * 2f);
        float barW = gap;
        float minH = 6 * getResources().getDisplayMetrics().density;
        for (int i = 0; i < BARS; i++) {
            float level;
            if (progressMode) {
                level = (i / (float) BARS) <= progress ? 0.75f : 0.12f;
            } else {
                // gentle bell weighting so the centre reads as the voice
                float bell = 0.55f + 0.45f * (float) Math.sin(Math.PI * i / (BARS - 1f));
                level = Math.max(levels[i] * bell, 0.10f + 0.16f * (float) Math.abs(Math.sin(i * 1.7)));
            }
            float barH = Math.max(minH, level * h);
            float x = gap + i * (barW + gap);
            float y = (h - barH) / 2f;
            paint.setAlpha(progressMode || target > 0.03f ? 255 : 110);
            rect.set(x, y, x + barW, y + barH);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint);
        }
    }
}
