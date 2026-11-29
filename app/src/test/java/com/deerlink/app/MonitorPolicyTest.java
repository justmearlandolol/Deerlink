package com.deerlink.app;

import org.junit.Test;
import static org.junit.Assert.*;

public class MonitorPolicyTest {
    @Test public void playbackDetectionIsConservative() {
        assertFalse(MonitorPolicy.playbackActive(0));
        assertTrue(MonitorPolicy.playbackActive(1));
        assertTrue(MonitorPolicy.playbackActive(5));
    }
    @Test public void permissionDenialPreventsMonitoring() {
        assertFalse(MonitorPolicy.canStart(false,true));
        assertFalse(MonitorPolicy.canStart(true,false));
        assertTrue(MonitorPolicy.canStart(true,true));
    }
    @Test public void notificationActionsAreBoundToCurrentConfirmation() {
        assertEquals(1,MonitorPolicy.action(4,10,10,true,false));
        assertEquals(2,MonitorPolicy.action(4,10,10,false,true));
        assertEquals(0,MonitorPolicy.action(4,10,9,true,false));
        assertEquals(0,MonitorPolicy.action(3,10,10,false,true));
    }
}
