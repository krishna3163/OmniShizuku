package rikka.shizuku.server;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link ShizukuConfigManager#shouldMigrateLegacyAllowed(boolean, boolean)}.
 *
 * <p>Issue #73: a granted runtime permission must never overwrite an existing config entry in a
 * way that erases previously stored grants. Migration is therefore gated on the legacy permission
 * state only: it is allowed if and only if the legacy runtime permission was granted.</p>
 */
public class ShizukuConfigManagerTest {

    @Test
    public void shouldMigrateLegacyAllowed_legacyDenied_withoutStoredEntry_returnsFalse() {
        assertFalse(
                "Denied legacy permission must not be migrated even without a stored entry",
                ShizukuConfigManager.shouldMigrateLegacyAllowed(false, false));
    }

    @Test
    public void shouldMigrateLegacyAllowed_legacyDenied_withStoredEntry_returnsFalse() {
        assertFalse(
                "Denied legacy permission must not be migrated when a stored entry exists",
                ShizukuConfigManager.shouldMigrateLegacyAllowed(true, false));
    }

    @Test
    public void shouldMigrateLegacyAllowed_legacyGranted_withoutStoredEntry_returnsTrue() {
        assertTrue(
                "Granted legacy permission should be migrated when no stored entry exists",
                ShizukuConfigManager.shouldMigrateLegacyAllowed(false, true));
    }

    @Test
    public void shouldMigrateLegacyAllowed_legacyGranted_withStoredEntry_returnsTrue() {
        assertTrue(
                "Granted legacy permission should be migrated even when a stored entry exists",
                ShizukuConfigManager.shouldMigrateLegacyAllowed(true, true));
    }

    /**
     * Exhaustive truth-table check: the migration decision must be exactly the legacy permission
     * state, independent of whether a stored entry is present.
     */
    @Test
    public void shouldMigrateLegacyAllowed_matchesLegacyAllowedForAllInputs() {
        boolean[] storedEntryStates = {false, true};
        boolean[] legacyAllowedStates = {false, true};

        for (boolean hasStoredEntry : storedEntryStates) {
            for (boolean legacyAllowed : legacyAllowedStates) {
                assertEquals(
                        "hasStoredEntry=" + hasStoredEntry + ", legacyAllowed=" + legacyAllowed,
                        legacyAllowed,
                        ShizukuConfigManager.shouldMigrateLegacyAllowed(hasStoredEntry, legacyAllowed));
            }
        }
    }
}
