package com.buuz135.simpleclaims.util;

import com.hypixel.hytale.server.core.permissions.PermissionsModule;
import com.hypixel.hytale.server.core.permissions.provider.PermissionProvider;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Permissions {

    public static final String CLAIM_CHUNK_AMOUNT = "simpleclaims.party.claim_chunk_amount";
    public static final String MAX_ADD_CHUNK_AMOUNT = "simpleclaims.admin.max_add_chunk_amount";
    public static final String CLAIM_CHUNK_GAIN_MINUTES = "simpleclaims.player.claim_chunk_gain_minutes";

    private static final String[] INT_PERMISSIONS = {CLAIM_CHUNK_AMOUNT, MAX_ADD_CHUNK_AMOUNT, CLAIM_CHUNK_GAIN_MINUTES};
    private static final long CACHE_TIME = 60_000;
    private static final Map<UUID, CachedPermissions> CACHE = new ConcurrentHashMap<>();

    public static int getPermissionClaimAmount(UUID uuid) { //TODO Check of admin parties
        return getIntPermission(uuid, CLAIM_CHUNK_AMOUNT);
    }

    public static int getPermissionMaxAddChunkAmount(UUID uuid) {
        return getIntPermission(uuid, MAX_ADD_CHUNK_AMOUNT);
    }

    public static int getPermissionClaimChunkGainMinutes(UUID uuid) {
        return getIntPermission(uuid, CLAIM_CHUNK_GAIN_MINUTES);
    }

    public static void invalidate(UUID uuid) {
        CACHE.computeIfPresent(uuid, (key, cached) -> new CachedPermissions(cached.values(), 0));
    }

    public static void invalidateAll() {
        CACHE.replaceAll((key, cached) -> new CachedPermissions(cached.values(), 0));
    }

    public static boolean isResolved(UUID uuid) {
        getIntPermission(uuid, CLAIM_CHUNK_AMOUNT);
        return CACHE.containsKey(uuid);
    }

    static void update(UUID uuid, Set<String> nodes) {
        CACHE.put(uuid, resolve(nodes));
    }

    private static int getIntPermission(UUID uuid, String permissionNode) {
        var cached = CACHE.get(uuid);
        if (cached == null || cached.expiresAt() < System.currentTimeMillis()) {
            var nodes = getNodes(uuid);
            if (nodes == null) {
                return cached == null ? -1 : cached.values().get(permissionNode);
            }
            cached = resolve(nodes);
            CACHE.put(uuid, cached);
        }
        return cached.values().get(permissionNode);
    }

    private static CachedPermissions resolve(Set<String> nodes) {
        var values = new HashMap<String, Integer>();
        for (String permission : INT_PERMISSIONS) {
            values.put(permission, -1);
        }
        for (String node : nodes) {
            for (String permission : INT_PERMISSIONS) {
                if (node.startsWith(permission + ".")) {
                    try {
                        var parsed = Integer.parseInt(node.replace(permission + ".", ""));
                        if (parsed > values.get(permission)) values.put(permission, parsed);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return new CachedPermissions(values, System.currentTimeMillis() + CACHE_TIME);
    }

    private static Set<String> getNodes(UUID uuid) {
        var userNodes = new HashSet<String>();
        for (PermissionProvider provider : PermissionsModule.get().getProviders()) {
            if (provider.getName().equals("LuckPerms")) {
                var perms = LuckPermsHelper.getPerms(uuid);
                if (perms == null) return null;
                userNodes.addAll(perms);
                return userNodes;
            }
            userNodes.addAll(provider.getUserPermissions(uuid));
            for (String s : provider.getGroupsForUser(uuid)) {
                userNodes.addAll(provider.getGroupPermissions(s));
            }
        }
        return userNodes;
    }

    private record CachedPermissions(Map<String, Integer> values, long expiresAt) {
    }
}
