package com.illyes.voix;

/** Thin JNI wrapper over tinyasr (Apache-2.0). One model loaded at a time. */
public final class TinyAsr {
    static { System.loadLibrary("voix"); }
    private TinyAsr() {}
    public static native int version();
    public static native String lastError();
    public static native long loadModel(String asrPath, String vadPath, String paraPath);
    public static native void freeModel(long model);
    public static native long newSession(long model, String lang);
    public static native String push(long session, float[] pcm, int n);
    public static native String finish(long session);
    public static native void freeSession(long session);
    public static native void setSessionContext(long session, String terms);
    public static native void setFileContext(long file, String terms);
    public static native long newFile(long model, String lang);
    public static native void pushFile(long file, float[] pcm, int n);
    public static native void finishFile(long file);
    /** Next JSON array of words, or null when more audio is needed / done. */
    public static native String nextFile(long file);
    public static native float filePosition(long file);
    public static native void freeFile(long file);
}
