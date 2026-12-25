// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package rikka.shizuku.server;

import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side monotonic timed-grant registry mirroring manager's TimedGrantsManager.
 * Binds every lease to the kernel boot ID and uses elapsedRealtime() so wall-clock
 * changes or device reboots can never extend an expired grant.
 */
public final class TimedLeaseTracker {

    public static final String EXTRA_PERMISSION_DURATION_MS =
            "shizuku:request-permission-reply-duration-ms";

    public static final long MIN_DURATION_MS = 30_000L;
    public static final long MAX_DURATION_MS = 24L * 60L * 60L * 1000L;
    private static final int MAX_ACTIVE_LEASES = 64;

    private static final class Lease {
        final int uid;
        final long grantedAtElapsedMs;
        final long expiresAtElapsedMs;
        final String bootId;

        Lease(int uid, long grantedAtElapsedMs, long expiresAtElapsedMs, String bootId) {
            this.uid = uid;
            this.grantedAtElapsedMs = grantedAtElapsedMs;
            this.expiresAtElapsedMs = expiresAtElapsedMs;
            this.bootId = bootId;
        }

        boolean isExpired(long nowElapsedMs, String currentBootId) {
            if (bootId == null || bootId.isEmpty() || !bootId.equals(currentBootId)) {
                return true;
            }
            if (nowElapsedMs < grantedAtElapsedMs) {
                return true;
            }
            return nowElapsedMs >= expiresAtElapsedMs;
        }
    }

    private final ConcurrentHashMap<Integer, Lease> leases = new ConcurrentHashMap<>();

    public boolean grant(int uid, long durationMs) {
        pruneExpired();
        if (durationMs <= 0L) {
            leases.remove(uid);
            return false;
        }
        if (leases.size() >= MAX_ACTIVE_LEASES && !leases.containsKey(uid)) {
            return false;
        }
        long clamped = Math.max(MIN_DURATION_MS, Math.min(MAX_DURATION_MS, durationMs));
        long now = SystemClock.elapsedRealtime();
        String bootId = readBootId();
        if (bootId.isEmpty()) {
            return false;
        }
        leases.put(uid, new Lease(uid, now, now + clamped, bootId));
        return true;
    }

    public boolean isAuthorized(int uid) {
        Lease lease = leases.get(uid);
        if (lease == null) {
            return false;
        }
        long now = SystemClock.elapsedRealtime();
        String bootId = readBootId();
        if (lease.isExpired(now, bootId)) {
            leases.remove(uid, lease);
            return false;
        }
        return true;
    }

    public void revoke(int uid) {
        leases.remove(uid);
    }

    public void pruneExpired() {
        long now = SystemClock.elapsedRealtime();
        String bootId = readBootId();
        for (Map.Entry<Integer, Lease> entry : leases.entrySet()) {
            if (entry.getValue().isExpired(now, bootId)) {
                leases.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    private static String readBootId() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/sys/kernel/random/boot_id"))) {
            String line = reader.readLine();
            return line != null ? line.trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }
}
