package com.buuz135.simpleclaims.util;

import com.buuz135.simpleclaims.claim.ClaimManager;
import com.buuz135.simpleclaims.claim.party.PartyInfo;
import com.buuz135.simpleclaims.claim.party.PartyOverrides;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class BenchChestCache {
    public static final long DEFAULT_TTL_MS = 3000L;

    private BenchChestCache() {}

    private record Key(UUID playerId, String worldName, int bx, int by, int bz) {}

    private record Entry(long expiresAtMs, List<ItemContainer> chests) {}

    private static final Map<Key, Entry> CACHE = new ConcurrentHashMap<>();

    public static List<ItemContainer> getAllowedChests(World world, PlayerRef playerRef, int bx, int by, int bz) {
        return getAllowedChests(world, playerRef, bx, by, bz, DEFAULT_TTL_MS);
    }

    public static List<ItemContainer> getAllowedChests(World world, PlayerRef playerRef, int bx, int by, int bz, long ttlMs) {
        long now = System.currentTimeMillis();
        Key key = new Key(playerRef.getUuid(), world.getName(), bx, by, bz);
        Entry e = CACHE.get(key);
        if (e != null && now < e.expiresAtMs) return e.chests;

        List<ItemContainer> scanned = scanAllowedChests(world, playerRef, bx, by, bz);
        List<ItemContainer> view = Collections.unmodifiableList(scanned);

        CACHE.put(key, new Entry(now + ttlMs, view));
        return view;
    }

    private static List<ItemContainer> scanAllowedChests(World world, PlayerRef playerRef, int bx, int by, int bz) {
        var cfg = world.getGameplayConfig().getCraftingConfig();
        int limit = cfg.getBenchMaterialChestLimit();
        int h = cfg.getBenchMaterialHorizontalChestSearchRadius();
        int v = cfg.getBenchMaterialVerticalChestSearchRadius();

        UUID uuid = playerRef.getUuid();
        String worldName = world.getName();

        int minChunkX = ChunkUtil.chunkCoordinate(bx - h);
        int minChunkZ = ChunkUtil.chunkCoordinate(bz - h);
        int minChunkY = ChunkUtil.chunkCoordinate(by - v);
        int sizeX = ChunkUtil.chunkCoordinate(bx + h) - minChunkX + 1;
        int sizeZ = ChunkUtil.chunkCoordinate(bz + h) - minChunkZ + 1;
        int sizeY = ChunkUtil.chunkCoordinate(by + v) - minChunkY + 1;
        var sections = new BlockComponentSection[sizeX][sizeZ][];
        for (int cx = 0; cx < sizeX; cx++) {
            int x = ChunkUtil.minBlock(minChunkX + cx);
            for (int cz = 0; cz < sizeZ; cz++) {
                int z = ChunkUtil.minBlock(minChunkZ + cz);
                if (!ClaimManager.getInstance().isAllowedToInteract(uuid, worldName, x, z, PartyInfo::isChestInteractEnabled, PartyOverrides.PARTY_PROTECTION_INTERACT_CHEST)) continue;

                var column = sections[cx][cz] = new BlockComponentSection[sizeY];
                for (int cy = 0; cy < sizeY; cy++) {
                    column[cy] = WorldBlockUtil.getBlockComponentSection(world, x, ChunkUtil.minBlock(minChunkY + cy), z);
                }
            }
        }

        Set<ItemContainer> unique = Collections.newSetFromMap(new IdentityHashMap<>());
        List<ItemContainer> allowed = new ArrayList<>(limit);

        var containerType = ItemContainerBlock.getComponentType();
        for (int x = bx - h; x <= bx + h; x++) {
            var row = sections[ChunkUtil.chunkCoordinate(x) - minChunkX];
            for (int z = bz - h; z <= bz + h; z++) {
                var column = row[ChunkUtil.chunkCoordinate(z) - minChunkZ];
                if (column == null) continue;

                for (int y = by - v; y <= by + v; y++) {
                    var section = column[ChunkUtil.chunkCoordinate(y) - minChunkY];
                    if (section == null) continue;
                    var component = WorldBlockUtil.getBlockComponent(section, ChunkUtil.indexBlock(x, y, z), containerType);
                    if (component == null) continue;

                    ItemContainer c = component.getItemContainer();
                    if (unique.add(c)) {
                        allowed.add(c);
                        if (allowed.size() >= limit) return allowed;
                    }
                }
            }
        }

        return allowed;
    }

    public static void pruneExpired() {
        long now = System.currentTimeMillis();
        CACHE.entrySet().removeIf(e -> now >= e.getValue().expiresAtMs);
    }

    public static void clearPlayer(UUID playerId) {
        CACHE.keySet().removeIf(k -> k.playerId.equals(playerId));
    }
}
