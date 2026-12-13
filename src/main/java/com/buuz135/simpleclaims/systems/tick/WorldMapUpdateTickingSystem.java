package com.buuz135.simpleclaims.systems.tick;


import com.buuz135.simpleclaims.claim.ClaimManager;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.system.DelayedSystem;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import org.checkerframework.checker.nullness.compatqual.NonNullDecl;

public class WorldMapUpdateTickingSystem extends DelayedSystem<ChunkStore> {


    public WorldMapUpdateTickingSystem() {
        super(3);
    }

    @Override
    public void delayedTick(float v, int i, @NonNullDecl Store<ChunkStore> store) {
        World world = store.getExternalData().getWorld();
        final var chunks = ClaimManager.getInstance().getMapUpdateQueue().remove(world.getName());
        if (chunks != null) {
            world.execute(() -> {
                world.getWorldMapManager().clearImagesInChunks(chunks);
                for (PlayerRef playerRef : world.getPlayerRefs()) {
                    playerRef.getWorldMapTracker().clearChunks(chunks);
                }
            });
            ClaimManager.getInstance().getWorldsNeedingUpdates().remove(world.getName());
        }
    }

}
