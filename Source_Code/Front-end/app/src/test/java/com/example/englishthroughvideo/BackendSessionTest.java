package com.example.englishthroughvideo;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BackendSessionTest {
    @Test public void onlyTheRejectedCurrentSessionIsCleared() {
        assertTrue(BackendApi.shouldClearSession(401, "current", "current"));
        assertFalse(BackendApi.shouldClearSession(401, "old", "current"));
        assertFalse(BackendApi.shouldClearSession(401, null, "current"));
        assertFalse(BackendApi.shouldClearSession(403, "current", "current"));
        assertFalse(BackendApi.shouldClearSession(401, "current", null));
    }
}
