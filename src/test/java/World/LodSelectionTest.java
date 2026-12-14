package World;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LodSelectionTest {

    private static final int DETAIL = 8;

    private static Map<Long, LodNode> coverage(List<LodNode> nodes) {
        Map<Long, LodNode> covered = new HashMap<>();
        for (LodNode node : nodes) {
            for (int x = node.minChunkX(); x <= node.maxChunkX(); x++) {
                for (int z = node.minChunkZ(); z <= node.maxChunkZ(); z++) {
                    LodNode previous = covered.put(key(x, z), node);
                    assertNull(previous, "chunk " + x + "," + z + " covered by " + previous + " and " + node);
                }
            }
        }
        return covered;
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    @Test
    void nodeGeometry() {
        LodNode node = new LodNode(2, -1, 3);

        assertEquals(4, node.sizeInChunks());
        assertEquals(4, node.voxelScale());
        assertEquals(-4, node.minChunkX());
        assertEquals(-1, node.maxChunkX());
        assertEquals(12, node.minChunkZ());
        assertEquals(15, node.maxChunkZ());
        assertTrue(node.containsChunk(-4, 12));
        assertTrue(node.containsChunk(-1, 15));
        assertFalse(node.containsChunk(0, 12));
    }

    @Test
    void nodeDistanceIsZeroInsideAndChebyshevOutside() {
        LodNode node = new LodNode(1, 0, 0);

        assertEquals(0, node.distanceInChunks(1, 1));
        assertEquals(3, node.distanceInChunks(4, 0));
        assertEquals(5, node.distanceInChunks(-2, 6));
    }

    @ParameterizedTest
    @CsvSource({"0,0,32", "5,-3,64", "-40,17,128", "100,100,48"})
    void selectionCoversRenderAreaExactlyOnce(int px, int pz, int renderDistance) {
        Map<Long, LodNode> covered = coverage(LodSelection.select(px, pz, DETAIL, renderDistance));

        for (int x = px - renderDistance; x <= px + renderDistance; x++) {
            for (int z = pz - renderDistance; z <= pz + renderDistance; z++) {
                assertTrue(covered.containsKey(key(x, z)), "chunk " + x + "," + z + " not covered");
            }
        }
    }

    @Test
    void nothingIsSelectedFarBeyondRenderDistance() {
        int renderDistance = 40;
        int limit = renderDistance + (1 << LodSelection.MAX_LEVEL);

        for (LodNode node : LodSelection.select(0, 0, DETAIL, renderDistance)) {
            assertTrue(node.distanceInChunks(0, 0) <= renderDistance, node.toString());
            assertTrue(Math.abs(node.minChunkX()) <= limit && Math.abs(node.minChunkZ()) <= limit, node.toString());
        }
    }

    @Test
    void chunksNearPlayerAreFullDetail() {
        Map<Long, LodNode> covered = coverage(LodSelection.select(3, -7, DETAIL, 64));

        for (int x = 3 - (DETAIL - 1); x <= 3 + DETAIL - 1; x++) {
            for (int z = -7 - (DETAIL - 1); z <= -7 + DETAIL - 1; z++) {
                assertEquals(0, covered.get(key(x, z)).level(), "chunk " + x + "," + z);
            }
        }
    }

    @Test
    void fullDetailChunksStayInsideLoadedRadius() {
        for (LodNode node : LodSelection.select(-11, 20, DETAIL, 128)) {
            if (node.level() == 0) {
                assertTrue(node.distanceInChunks(-11, 20) <= DETAIL, node.toString());
            }
        }
    }

    @Test
    void detailNeverIncreasesWithDistance() {
        List<LodNode> nodes = LodSelection.select(0, 0, DETAIL, 128);

        for (LodNode near : nodes) {
            for (LodNode far : nodes) {
                if (far.distanceInChunks(0, 0) >= 2 * near.distanceInChunks(0, 0) + (2 << near.level())) {
                    assertTrue(far.level() >= near.level(), near + " vs " + far);
                }
            }
        }
    }

    @Test
    void distantTerrainUsesCoarsestLevel() {
        Map<Long, LodNode> covered = coverage(LodSelection.select(0, 0, DETAIL, 128));

        assertEquals(LodSelection.MAX_LEVEL, covered.get(key(120, 0)).level());
        assertEquals(LodSelection.MAX_LEVEL, covered.get(key(-100, 110)).level());
    }

    @Test
    void largeRenderDistanceNeedsFarFewerNodesThanChunks() {
        int renderDistance = 128;
        List<LodNode> nodes = LodSelection.select(0, 0, DETAIL, renderDistance);
        int chunks = (2 * renderDistance + 1) * (2 * renderDistance + 1);

        assertTrue(nodes.size() < chunks / 50, nodes.size() + " nodes for " + chunks + " chunks");
    }

    @Test
    void neighbouringNodesDifferByAtMostOneLevel() {
        Map<Long, LodNode> covered = coverage(LodSelection.select(0, 0, DETAIL, 96));

        for (Map.Entry<Long, LodNode> entry : covered.entrySet()) {
            int x = (int) (entry.getKey() >> 32);
            int z = (int) (long) entry.getKey();
            LodNode east = covered.get(key(x + 1, z));
            LodNode south = covered.get(key(x, z + 1));
            if (east != null) assertTrue(Math.abs(east.level() - entry.getValue().level()) <= 1);
            if (south != null) assertTrue(Math.abs(south.level() - entry.getValue().level()) <= 1);
        }
    }

    @Test
    void splitDistanceDoublesEachLevel() {
        assertEquals(DETAIL, LodSelection.splitDistance(1, DETAIL));
        assertEquals(2 * DETAIL, LodSelection.splitDistance(2, DETAIL));
        assertEquals(8 * DETAIL, LodSelection.splitDistance(4, DETAIL));
    }

    @ParameterizedTest
    @CsvSource({"2,0,0", "3,7,-9", "4,-30,12"})
    void spreadSelectionCoversAreaOnceWithGradualLevels(int spread, int px, int pz) {
        int renderDistance = 128;
        Map<Long, LodNode> covered = coverage(LodSelection.select(px, pz, DETAIL, renderDistance, spread));

        for (int x = px - renderDistance; x <= px + renderDistance; x++) {
            for (int z = pz - renderDistance; z <= pz + renderDistance; z++) {
                LodNode node = covered.get(key(x, z));
                assertNotNull(node, "chunk " + x + "," + z + " not covered");
                LodNode east = covered.get(key(x + 1, z));
                LodNode south = covered.get(key(x, z + 1));
                if (east != null) assertTrue(Math.abs(east.level() - node.level()) <= 1);
                if (south != null) assertTrue(Math.abs(south.level() - node.level()) <= 1);
            }
        }
    }

    @Test
    void fullDetailAreaIsSixteenBySixteenChunksWhateverTheSpread() {
        for (int spread = 1; spread <= 4; spread++) {
            long fullDetail = LodSelection.select(0, 0, DETAIL, 128, spread).stream()
                    .filter(node -> node.level() == 0)
                    .count();
            assertEquals(16 * 16, fullDetail, "spread " + spread);
        }
    }

    @Test
    void spreadPushesCoarserLevelsFurtherOut() {
        assertEquals(DETAIL, LodSelection.splitDistance(1, DETAIL, 4));
        assertEquals(64, LodSelection.splitDistance(2, DETAIL, 4));
        assertEquals(128, LodSelection.splitDistance(3, DETAIL, 4));
        assertEquals(LodSelection.splitDistance(3, DETAIL), LodSelection.splitDistance(3, DETAIL, 1));

        Map<Long, LodNode> covered = coverage(LodSelection.select(0, 0, DETAIL, 128, 4));
        assertEquals(1, covered.get(key(40, 0)).level());
        assertEquals(2, covered.get(key(100, 0)).level());
    }

    // --- Extra levels for very large render distances ---

    @ParameterizedTest
    @CsvSource({"10,1,4", "64,1,4", "127,1,4", "255,2,4"})
    void maxLevelStaysAtTheBaseLevelForOrdinaryRenderDistances(int renderDistance, int spread, int expected) {
        assertEquals(expected, LodSelection.maxLevel(DETAIL, renderDistance, spread));
        assertEquals(LodSelection.MAX_LEVEL, expected);
    }

    @ParameterizedTest
    @CsvSource({"128,1,5", "255,1,5", "256,1,6", "1023,1,7", "1024,1,8", "256,2,5", "512,2,6"})
    void maxLevelGainsALevelEachTimeRenderDistanceReachesTheNextSplitDistance(int renderDistance, int spread, int expected) {
        assertEquals(expected, LodSelection.maxLevel(DETAIL, renderDistance, spread));
    }

    @Test
    void maxLevelForTheGameSettings() {
        // Detail 20, render 3000: levels start at 20, 40, 80, ... 2560 chunks, so level 8 is the last one used
        assertEquals(8, LodSelection.maxLevel(20, 3000, 1));
        assertEquals(7, LodSelection.maxLevel(20, 3000, 2));
    }

    @Test
    void maxLevelStaysInsideIntRangeForAbsurdRenderDistances() {
        int level = assertTimeoutPreemptively(java.time.Duration.ofSeconds(1),
                () -> LodSelection.maxLevel(1, Integer.MAX_VALUE, 1));

        assertTrue(level >= LodSelection.MAX_LEVEL && level <= 30, "level " + level);
    }

    @Test
    void hugeRenderDistanceUsesLevelsAboveTheBaseMaximum() {
        // Detail 8, render 400: level 6 starts at 256 chunks, level 7 would start at 512
        List<LodNode> nodes = LodSelection.select(0, 0, DETAIL, 400);

        assertEquals(6, nodeAt(nodes, 390, 0).level());
        assertEquals(6, nodeAt(nodes, -300, 380).level());
        assertEquals(5, nodeAt(nodes, 200, 0).level());
        assertTrue(nodes.stream().allMatch(node -> node.level() <= 6), "a node is coarser than level 6");
    }

    @ParameterizedTest
    @CsvSource({"0,0", "37,-91", "-600,250"})
    void hugeRenderDistanceStillCoversTheAreaExactlyOnce(int px, int pz) {
        int renderDistance = 400;
        List<LodNode> nodes = LodSelection.select(px, pz, DETAIL, renderDistance);
        Set<LodNode> set = new HashSet<>(nodes);
        int maxLevel = LodSelection.maxLevel(DETAIL, renderDistance, 1);

        for (LodNode node : nodes) {
            for (int up = 1; node.level() + up <= maxLevel; up++) {
                LodNode ancestor = new LodNode(node.level() + up, node.x() >> up, node.z() >> up);
                assertFalse(set.contains(ancestor), node + " overlaps " + ancestor);
            }
        }
        for (int x = px - renderDistance; x <= px + renderDistance; x++) {
            for (int z = pz - renderDistance; z <= pz + renderDistance; z++) {
                assertTrue(coveredBy(set, x, z, maxLevel), "chunk " + x + "," + z + " not covered");
            }
        }
    }

    @Test
    void hugeRenderDistanceKeepsTheNodeCountManageable() {
        // At the base maximum, 3000 chunks would need about 140000 level 4 nodes
        int renderDistance = 3000;
        List<LodNode> nodes = LodSelection.select(0, 0, 20, renderDistance);

        assertTrue(nodes.size() < 15_000, nodes.size() + " nodes");
    }

    @Test
    void neighbouringNodesDifferByAtMostOneLevelWithExtraLevels() {
        int renderDistance = 300;
        List<LodNode> nodes = LodSelection.select(0, 0, DETAIL, renderDistance);
        Map<Long, LodNode> covered = coverage(nodes);

        assertTrue(nodes.stream().anyMatch(node -> node.level() > LodSelection.MAX_LEVEL));
        for (Map.Entry<Long, LodNode> entry : covered.entrySet()) {
            int x = (int) (entry.getKey() >> 32);
            int z = (int) (long) entry.getKey();
            LodNode east = covered.get(key(x + 1, z));
            LodNode south = covered.get(key(x, z + 1));
            if (east != null) assertTrue(Math.abs(east.level() - entry.getValue().level()) <= 1);
            if (south != null) assertTrue(Math.abs(south.level() - entry.getValue().level()) <= 1);
        }
    }

    private static LodNode nodeAt(List<LodNode> nodes, int chunkX, int chunkZ) {
        return nodes.stream()
                .filter(node -> node.containsChunk(chunkX, chunkZ))
                .findFirst()
                .orElseThrow(() -> new AssertionError("chunk " + chunkX + "," + chunkZ + " not covered"));
    }

    private static boolean coveredBy(Set<LodNode> nodes, int chunkX, int chunkZ, int maxLevel) {
        for (int level = 0; level <= maxLevel; level++) {
            if (nodes.contains(new LodNode(level, chunkX >> level, chunkZ >> level))) return true;
        }
        return false;
    }
}
