package com.deerlink.app;

/** Small, Android-independent rules shared by the service and unit tests. */
final class MonitorPolicy {
    private MonitorPolicy() {}
    static int action(int phase, long currentSince, long actionSince, boolean yes, boolean no) {
        if (phase != 4 || currentSince != actionSince) return 0;
        return yes ? 1 : no ? 2 : 0;
    }
    static boolean playbackActive(int activeConfigurations) { return activeConfigurations > 0; }
    static boolean canStart(boolean bluetoothPermission, boolean notificationsEnabled) {
        return bluetoothPermission && notificationsEnabled;
    }
}
