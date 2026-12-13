package com.buuz135.simpleclaims.map;

import com.buuz135.simpleclaims.Main;
import com.buuz135.simpleclaims.claim.ClaimManager;
import com.buuz135.simpleclaims.claim.chunk.ChunkInfo;
import com.buuz135.simpleclaims.claim.party.PartyInfo;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.packets.worldmap.MapImage;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.palette.BitFieldArr;
import com.hypixel.hytale.server.core.universe.world.map.WorldMap;
import com.hypixel.hytale.server.core.universe.world.worldmap.provider.chunk.ChunkWorldMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongSet;

import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class SimpleClaimsChunkWorldMap extends ChunkWorldMap {

    public static SimpleClaimsChunkWorldMap INSTANCE = new SimpleClaimsChunkWorldMap();

    @Override
    public CompletableFuture<WorldMap> generate(World world, int imageWidth, int imageHeight, LongSet chunksToGenerate) {
        return super.generate(world, imageWidth, imageHeight, chunksToGenerate).thenApply((worldMap) -> {
            for (var entry : worldMap.getChunks().long2ObjectEntrySet()) {
                applyClaim(world, entry.getLongKey(), entry.getValue());
            }

            return worldMap;
        });
    }

    private static void applyClaim(World world, long index, MapImage image) {
        int chunkX = ChunkUtil.xOfChunkIndex(index);
        int chunkZ = ChunkUtil.zOfChunkIndex(index);
        var claimedChunk = ClaimManager.getInstance().getChunk(world.getName(), chunkX, chunkZ);
        PartyInfo partyInfo = null;
        if (claimedChunk != null) {
            partyInfo = ClaimManager.getInstance().getPartyById(claimedChunk.getPartyOwner());
        }
        if (partyInfo == null) {
            var reservedChunk = Main.CONFIG.get().isEnablePerimeterReservation() && Main.CONFIG.get().isShowPerimeterReservationOnTheMap() ?
                    ClaimManager.getInstance().getReservedChunk(world.getName(), chunkX, chunkZ) : null;
            PartyInfo reservedPartyInfo = null;
            if (reservedChunk != null) {
                reservedPartyInfo = ClaimManager.getInstance().getPartyById(reservedChunk.getReservedBy());
            }
            if (reservedPartyInfo != null) {
                for (int i = 0; i < image.palette.length; ++i) {
                    image.palette[i] = getForceBlockColor(image.palette[i], reservedPartyInfo.getColor(), false, true);
                }
            }
            return;
        }

        UUID partyId = claimedChunk.getPartyOwner();
        var nearbyChunks = new ChunkInfo[]{
                ClaimManager.getInstance().getChunk(world.getName(), chunkX, chunkZ + 1),
                ClaimManager.getInstance().getChunk(world.getName(), chunkX, chunkZ - 1),
                ClaimManager.getInstance().getChunk(world.getName(), chunkX + 1, chunkZ),
                ClaimManager.getInstance().getChunk(world.getName(), chunkX - 1, chunkZ),
        };
        boolean westBorder = nearbyChunks[3] == null || !nearbyChunks[3].getPartyOwner().equals(partyId);
        boolean eastBorder = nearbyChunks[2] == null || !nearbyChunks[2].getPartyOwner().equals(partyId);
        boolean northBorder = nearbyChunks[1] == null || !nearbyChunks[1].getPartyOwner().equals(partyId);
        boolean southBorder = nearbyChunks[0] == null || !nearbyChunks[0].getPartyOwner().equals(partyId);
        boolean renderName = Main.CONFIG.get().isRenderClaimNamesOnWorldMap();

        if (image.bitsPerIndex == 0) {
            toPalette(image);
        }
        int partyColor = partyInfo.getColor();
        int[] original = image.palette;
        var palette = new IntArrayList(original.length);
        for (int color : original) {
            palette.add(getForceBlockColor(color, partyColor, false, false));
        }
        if (!westBorder && !eastBorder && !northBorder && !southBorder && !renderName) {
            image.palette = palette.toIntArray();
            return;
        }

        int width = image.width;
        int height = image.height;
        var indices = new BitFieldArr(image.bitsPerIndex, width * height);
        indices.set(image.packedIndices);
        int[] pixels = new int[width * height];
        int[] borderColors = new int[original.length];
        Arrays.fill(borderColors, -1);
        var borderSize = 2;
        for (int iz = 0; iz < height; ++iz) {
            for (int ix = 0; ix < width; ++ix) {
                int i = iz * width + ix;
                int colorIndex = indices.get(i);
                if ((ix <= borderSize && westBorder)
                        || (ix >= width - borderSize - 1 && eastBorder)
                        || (iz <= borderSize && northBorder)
                        || (iz >= height - borderSize - 1 && southBorder)) {
                    if (borderColors[colorIndex] == -1) {
                        borderColors[colorIndex] = palette.size();
                        palette.add(getForceBlockColor(original[colorIndex], partyColor, true, false));
                    }
                    colorIndex = borderColors[colorIndex];
                }
                pixels[i] = colorIndex;
            }
        }
        if (renderName) {
            String name = partyInfo.getName().toUpperCase();
            int black = palette.size();
            palette.add(0x000000FF);
            int white = palette.size();
            palette.add(0xFFFFFFFF);
            drawText(pixels, width, height, 1, 1, name, black);
            drawText(pixels, width, height, 1, 2, name, black);
            drawText(pixels, width, height, 1, 3, name, black);
            drawText(pixels, width, height, 2, 1, name, black);
            drawText(pixels, width, height, 2, 3, name, black);
            drawText(pixels, width, height, 3, 1, name, black);
            drawText(pixels, width, height, 3, 2, name, black);
            drawText(pixels, width, height, 3, 3, name, black);
            drawText(pixels, width, height, 2, 2, name, white);
        }

        int bitsPerIndex = calculateBitsRequired(palette.size());
        var packed = new BitFieldArr(bitsPerIndex, pixels.length);
        for (int i = 0; i < pixels.length; ++i) {
            packed.set(i, pixels[i]);
        }
        image.palette = palette.toIntArray();
        image.bitsPerIndex = (byte) bitsPerIndex;
        image.packedIndices = packed.get();
    }

    /**
     * Converts an image whose palette holds the raw pixels (bitsPerIndex 0) into palette and packed index form.
     */
    private static void toPalette(MapImage image) {
        int[] rawPixels = image.palette;
        var colorToIndex = new Int2IntOpenHashMap();
        colorToIndex.defaultReturnValue(-1);
        var palette = new IntArrayList();
        int[] pixels = new int[rawPixels.length];
        for (int i = 0; i < rawPixels.length; ++i) {
            int colorIndex = colorToIndex.get(rawPixels[i]);
            if (colorIndex == -1) {
                colorIndex = palette.size();
                colorToIndex.put(rawPixels[i], colorIndex);
                palette.add(rawPixels[i]);
            }
            pixels[i] = colorIndex;
        }
        int bitsPerIndex = calculateBitsRequired(palette.size());
        var packed = new BitFieldArr(bitsPerIndex, pixels.length);
        for (int i = 0; i < pixels.length; ++i) {
            packed.set(i, pixels[i]);
        }
        image.palette = palette.toIntArray();
        image.bitsPerIndex = (byte) bitsPerIndex;
        image.packedIndices = packed.get();
    }

    private static int calculateBitsRequired(int colorCount) {
        if (colorCount <= 16) return 4;
        if (colorCount <= 256) return 8;
        if (colorCount <= 4096) return 12;
        return 16;
    }

    private static int getForceBlockColor(int color, int partyColor, boolean isBorder, boolean isReserved) {
        int biomeTintR = partyColor >> 16 & 255;
        int biomeTintG = partyColor >> 8 & 255;
        int biomeTintB = partyColor >> 0 & 255;

        float overlayAlpha = isBorder ? 0.75f : 0.4f;
        overlayAlpha = isReserved ? 0.15f : overlayAlpha;

        int r = (int) ((color >> 24 & 255) * (1 - overlayAlpha) + biomeTintR * overlayAlpha);
        int g = (int) ((color >> 16 & 255) * (1 - overlayAlpha) + biomeTintG * overlayAlpha);
        int b = (int) ((color >> 8 & 255) * (1 - overlayAlpha) + biomeTintB * overlayAlpha);
        return (r & 255) << 24 | (g & 255) << 16 | (b & 255) << 8 | 255;
    }

    private static void drawText(int[] image, int width, int height, int x, int y, String text, int color) {
        for (int i = 0; i < text.length(); i++) {
            drawChar(image, width, height, x + i * 4 + 4, y + 4, text.charAt(i), color);
        }
    }

    private static void drawChar(int[] image, int width, int height, int x, int y, char c, int color) {
        if (c == ' ') return;
        byte[] glyph = getGlyph(c);
        for (int gy = 0; gy < 5; gy++) {
            for (int gx = 0; gx < 3; gx++) {
                if (((glyph[gy] >> (2 - gx)) & 1) == 1) {
                    int px = x + gx;
                    int py = y + gy;
                    if (px >= 0 && px < width && py >= 0 && py < height) {
                        image[py * width + px] = color;
                    }
                }
            }
        }
    }

    private static byte[] getGlyph(char c) {
        switch (Character.toUpperCase(c)) {
            case 'A':
                return new byte[]{0b010, 0b101, 0b111, 0b101, 0b101};
            case 'B':
                return new byte[]{0b110, 0b101, 0b110, 0b101, 0b110};
            case 'C':
                return new byte[]{0b011, 0b100, 0b100, 0b100, 0b011};
            case 'D':
                return new byte[]{0b110, 0b101, 0b101, 0b101, 0b110};
            case 'E':
                return new byte[]{0b111, 0b100, 0b110, 0b100, 0b111};
            case 'F':
                return new byte[]{0b111, 0b100, 0b110, 0b100, 0b100};
            case 'G':
                return new byte[]{0b011, 0b100, 0b101, 0b101, 0b011};
            case 'H':
                return new byte[]{0b101, 0b101, 0b111, 0b101, 0b101};
            case 'I':
                return new byte[]{0b111, 0b010, 0b010, 0b010, 0b111};
            case 'J':
                return new byte[]{0b001, 0b001, 0b001, 0b101, 0b010};
            case 'K':
                return new byte[]{0b101, 0b101, 0b110, 0b101, 0b101};
            case 'L':
                return new byte[]{0b100, 0b100, 0b100, 0b100, 0b111};
            case 'M':
                return new byte[]{0b101, 0b111, 0b101, 0b101, 0b101};
            case 'N':
                return new byte[]{0b101, 0b111, 0b111, 0b101, 0b101};
            case 'O':
                return new byte[]{0b010, 0b101, 0b101, 0b101, 0b010};
            case 'P':
                return new byte[]{0b110, 0b101, 0b110, 0b100, 0b100};
            case 'Q':
                return new byte[]{0b010, 0b101, 0b101, 0b011, 0b001};
            case 'R':
                return new byte[]{0b110, 0b101, 0b110, 0b101, 0b101};
            case 'S':
                return new byte[]{0b011, 0b100, 0b010, 0b001, 0b110};
            case 'T':
                return new byte[]{0b111, 0b010, 0b010, 0b010, 0b010};
            case 'U':
                return new byte[]{0b101, 0b101, 0b101, 0b101, 0b111};
            case 'V':
                return new byte[]{0b101, 0b101, 0b101, 0b101, 0b010};
            case 'W':
                return new byte[]{0b101, 0b101, 0b101, 0b111, 0b101};
            case 'X':
                return new byte[]{0b101, 0b101, 0b010, 0b101, 0b101};
            case 'Y':
                return new byte[]{0b101, 0b101, 0b010, 0b010, 0b010};
            case 'Z':
                return new byte[]{0b111, 0b001, 0b010, 0b100, 0b111};
            case ' ':
                return new byte[]{0b000, 0b000, 0b000, 0b000, 0b000};
            case '0':
                return new byte[]{0b111, 0b101, 0b101, 0b101, 0b111};
            case '1':
                return new byte[]{0b010, 0b110, 0b010, 0b010, 0b111};
            case '2':
                return new byte[]{0b111, 0b001, 0b111, 0b100, 0b111};
            case '3':
                return new byte[]{0b111, 0b001, 0b111, 0b001, 0b111};
            case '4':
                return new byte[]{0b101, 0b101, 0b111, 0b001, 0b001};
            case '5':
                return new byte[]{0b111, 0b100, 0b111, 0b001, 0b111};
            case '6':
                return new byte[]{0b111, 0b100, 0b111, 0b101, 0b111};
            case '7':
                return new byte[]{0b111, 0b001, 0b001, 0b001, 0b001};
            case '8':
                return new byte[]{0b111, 0b101, 0b111, 0b101, 0b111};
            case '9':
                return new byte[]{0b111, 0b101, 0b111, 0b001, 0b001};
            default:
                return new byte[]{0b000, 0b000, 0b000, 0b000, 0b000};
        }
    }
}
