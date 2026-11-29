package com.deerlink.app;

final class Core {
    static { System.loadLibrary("deerlink_core"); }
    static final int OFF = 0, DISCONNECTED = 1, PLAYING = 2, IDLE = 3, WAITING = 4, GRACE = 5, MANUAL = 6;
    static native long step(int phase, long since, long now, boolean enabled, boolean connected,
                            boolean playing, int action, long timeout, long grace);
    static int phase(long result) { return (int) (result >>> 56); }
    static long since(long result) { return result & 0x00ffffffffffffffL; }
}
