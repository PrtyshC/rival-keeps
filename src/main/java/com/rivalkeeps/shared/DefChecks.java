package com.rivalkeeps.shared;

/**
 * Startup checks for the balance records. A bad table fails with a clear message when it is
 * built, before any match runs.
 */
final class DefChecks {

    private DefChecks() {
    }

    static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
