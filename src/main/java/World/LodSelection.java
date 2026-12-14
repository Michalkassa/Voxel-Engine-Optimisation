package World;

import java.util.ArrayList;
import java.util.List;

public final class LodSelection {

    // Coarsest level at ordinary render distances; larger render distances add levels above it
    public static final int MAX_LEVEL = 4;
    // Keeps node sizes and chunk coordinates (level shifted) inside int range
    private static final int LEVEL_LIMIT = 30;

    private LodSelection() {
    }

    public static List<LodNode> select(int playerChunkX, int playerChunkZ, int detailDistance, int renderDistance) {
        return select(playerChunkX, playerChunkZ, detailDistance, renderDistance, 1);
    }

    // Quadtree over the render area: level 1 starts at detailDistance, and each coarser level starts at
    // detailDistance * spread * 2^(level - 1) chunks, so a larger spread keeps finer detail for longer
    public static List<LodNode> select(int playerChunkX, int playerChunkZ, int detailDistance, int renderDistance, int spread) {
        List<LodNode> selected = new ArrayList<>();
        int rootLevel = maxLevel(detailDistance, renderDistance, spread);
        int rootSize = 1 << rootLevel;
        int minRootX = Math.floorDiv(playerChunkX - renderDistance, rootSize);
        int maxRootX = Math.floorDiv(playerChunkX + renderDistance, rootSize);
        int minRootZ = Math.floorDiv(playerChunkZ - renderDistance, rootSize);
        int maxRootZ = Math.floorDiv(playerChunkZ + renderDistance, rootSize);

        for (int x = minRootX; x <= maxRootX; x++) {
            for (int z = minRootZ; z <= maxRootZ; z++) {
                collect(new LodNode(rootLevel, x, z), playerChunkX, playerChunkZ, detailDistance, renderDistance, spread, selected);
            }
        }
        return selected;
    }

    // The coarsest level the render area reaches: MAX_LEVEL, plus every level above it whose split distance
    // still falls inside the render distance
    public static int maxLevel(int detailDistance, int renderDistance, int spread) {
        int level = MAX_LEVEL;
        while (level < LEVEL_LIMIT && splitDistanceLong(level + 1, detailDistance, spread) <= renderDistance) {
            level++;
        }
        return level;
    }

    public static int splitDistance(int level, int detailDistance) {
        return splitDistance(level, detailDistance, 1);
    }

    public static int splitDistance(int level, int detailDistance, int spread) {
        return (int) splitDistanceLong(level, detailDistance, spread);
    }

    // In long so maxLevel can compare against any render distance without overflowing
    private static long splitDistanceLong(int level, int detailDistance, int spread) {
        if (level == 1) return detailDistance;
        return ((long) detailDistance << (level - 1)) * spread;
    }

    private static void collect(LodNode node, int playerChunkX, int playerChunkZ, int detailDistance,
                                int renderDistance, int spread, List<LodNode> selected) {
        int distance = node.distanceInChunks(playerChunkX, playerChunkZ);
        if (distance > renderDistance) return;

        if (node.level() == 0 || distance >= splitDistance(node.level(), detailDistance, spread)) {
            selected.add(node);
            return;
        }

        int childLevel = node.level() - 1;
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                LodNode child = new LodNode(childLevel, node.x() * 2 + dx, node.z() * 2 + dz);
                collect(child, playerChunkX, playerChunkZ, detailDistance, renderDistance, spread, selected);
            }
        }
    }
}
