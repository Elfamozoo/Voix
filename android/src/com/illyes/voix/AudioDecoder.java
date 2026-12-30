package com.illyes.voix;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * Decodes any audio/video file Android can read (mp3, m4a, wav, ogg, mp4…)
 * into 16 kHz mono float PCM, streamed in chunks. Everything stays on device.
 */
public final class AudioDecoder {
    public interface Sink {
        void onPcm(float[] pcm, int n);
        void onProgress(double fraction);
        boolean isCancelled();
    }

    /** Streaming linear resampler to 16 kHz. */
    static final class Resampler {
        private final double step; // input samples per output sample
        private double pos = 0;
        private float prev = 0;
        private boolean havePrev = false;

        Resampler(int inputRate) { step = inputRate / 16000.0; }

        float[] process(float[] in, int n) {
            if (step == 1.0) {
                float[] out = new float[n];
                System.arraycopy(in, 0, out, 0, n);
                return out;
            }
            List<Float> out = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                float cur = in[i];
                if (!havePrev) { prev = cur; havePrev = true; continue; }
                while (pos < 1.0) {
                    out.add((float) (prev + (cur - prev) * pos));
                    pos += step;
                }
                pos -= 1.0;
                prev = cur;
            }
            float[] arr = new float[out.size()];
            for (int i = 0; i < arr.length; i++) arr[i] = out.get(i);
            return arr;
        }
    }

    public static void decode(Context ctx, Uri uri, Sink sink) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try {
            extractor.setDataSource(ctx, uri, null);
            int track = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { track = i; format = f; break; }
            }
            if (track < 0 || format == null) {
                throw new IllegalStateException("Aucune piste audio dans ce fichier.");
            }
            extractor.selectTrack(track);
            long durationUs = format.containsKey(MediaFormat.KEY_DURATION)
                    ? format.getLong(MediaFormat.KEY_DURATION) : 0;
            String mime = format.getString(MediaFormat.KEY_MIME);
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            int sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
            int pcmEncoding = AudioFormat.ENCODING_PCM_16BIT;
            Resampler resampler = new Resampler(sampleRate);

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false, outputDone = false;
            while (!outputDone) {
                if (sink.isCancelled()) return;
                if (!inputDone) {
                    int inIdx = codec.dequeueInputBuffer(10_000);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = codec.getInputBuffer(inIdx);
                        int size = extractor.readSampleData(inBuf, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outIdx = codec.dequeueOutputBuffer(info, 10_000);
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat out = codec.getOutputFormat();
                    if (out.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        resampler = new Resampler(sampleRate);
                    }
                    if (out.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    }
                    if (out.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = out.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    }
                } else if (outIdx >= 0) {
                    ByteBuffer outBuf = codec.getOutputBuffer(outIdx);
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset);
                        outBuf.limit(info.offset + info.size);
                        outBuf.order(ByteOrder.nativeOrder());
                        float[] mono = toMono(outBuf, channels, pcmEncoding);
                        float[] pcm16k = resampler.process(mono, mono.length);
                        if (pcm16k.length > 0) sink.onPcm(pcm16k, pcm16k.length);
                    }
                    if (durationUs > 0 && info.presentationTimeUs > 0) {
                        sink.onProgress(Math.min(1.0, (double) info.presentationTimeUs / durationUs));
                    }
                    codec.releaseOutputBuffer(outIdx, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true;
                }
            }
            sink.onProgress(1.0);
        } finally {
            if (codec != null) {
                try { codec.stop(); } catch (Exception ignored) {}
                codec.release();
            }
            extractor.release();
        }
    }

    private static float[] toMono(ByteBuffer buf, int channels, int pcmEncoding) {
        if (channels < 1) channels = 1;
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            int frames = buf.remaining() / 4 / channels;
            float[] mono = new float[frames];
            for (int i = 0; i < frames; i++) {
                double sum = 0;
                for (int c = 0; c < channels; c++) sum += buf.getFloat();
                mono[i] = (float) (sum / channels);
            }
            return mono;
        }
        int frames = buf.remaining() / 2 / channels;
        float[] mono = new float[frames];
        for (int i = 0; i < frames; i++) {
            double sum = 0;
            for (int c = 0; c < channels; c++) sum += buf.getShort() / 32768.0;
            mono[i] = (float) (sum / channels);
        }
        return mono;
    }
}
