package org.acornmc.drchat;

import litebans.api.Database;

import java.util.UUID;

// Only call this if LiteBans is enabled, and never from the main thread
public class LitebansHook {

    public static boolean isMuted(UUID uuid) {
        return Database.get().isPlayerMuted(uuid, null);
    }

    public static boolean isBanned(UUID uuid) {
        return Database.get().isPlayerBanned(uuid, null);
    }
}
