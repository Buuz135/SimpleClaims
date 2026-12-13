package com.buuz135.simpleclaims.claim.player_name;

import dev.unnm3d.codeclib.config.FieldName;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerNameTracker {

    private Map<UUID, PlayerName> names;

    public PlayerNameTracker() {
        this.names = new ConcurrentHashMap<>();
    }

    public PlayerName[] getNames() {
        return names.values().toArray(new PlayerName[0]);
    }

    public void setNames(PlayerName[] names) {
        this.names = new ConcurrentHashMap<>();
        for (PlayerName name : names) {
            this.names.put(name.uuid, name);
        }
    }

    public String getPlayerName(UUID uuid) {
        if (names.containsKey(uuid)) return names.get(uuid).name;
        return "Unknown";
    }

    @Nullable
    public UUID getPlayerUUID(String name) {
        for (UUID uuid : names.keySet()) {
            if (names.get(uuid).name.equalsIgnoreCase(name)) return uuid;
        }
        return null;
    }

    public void setPlayerName(UUID uuid, String name, long lastSeen, float playTime) {
        names.put(uuid, new PlayerName(uuid, name, lastSeen, playTime));
    }

    public Map<UUID, PlayerName> getNamesMap() {
        return names;
    }

    public static class PlayerName {

        @FieldName("UUID")
        private UUID uuid;
        @FieldName("Name")
        private String name;
        @FieldName("LastSeen")
        private long lastSeen;
        @FieldName("PlayTime")
        private float playTime;

        public PlayerName(UUID uuid, String name, long lastSeen, float playTime) {
            this.uuid = uuid;
            this.name = name;
            this.lastSeen = lastSeen;
            this.playTime = playTime;
        }

        public PlayerName() {
            this(UUID.randomUUID(), "", 0, 0);
        }

        public UUID getUuid() {
            return uuid;
        }

        public String getName() {
            return name;
        }

        public long getLastSeen() {
            return lastSeen;
        }

        public float getPlayTime() {
            return playTime;
        }
    }
}
