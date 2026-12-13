package World;

import org.joml.Vector3i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ChunkLoaderTest {

    private static final long SEED = 42;
    private static final long TIMEOUT_MS = 10_000;

    private TerrainGenerator generator;
    private ChunkLoader loader;

    @BeforeEach
    void setUp() {
        generator = new TerrainGenerator(SEED);
        loader = new ChunkLoader(generator, null);
    }

    @AfterEach
    void tearDown() {
        loader.shutdown();
    }

    private List<ChunkLoader.LoadResult> waitForResults(ChunkLoader source, int count) throws InterruptedException {
        List<ChunkLoader.LoadResult> results = new ArrayList<>();
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        while (results.size() < count) {
            if (System.currentTimeMillis() > deadline) fail("only " + results.size() + " of " + count + " chunks finished");
            Optional<ChunkLoader.LoadResult> result = source.poll();
            if (result.isPresent()) {
                results.add(result.get());
            } else {
                Thread.sleep(5);
            }
        }
        return results;
    }

    private void assertSeededTerrain(Chunk chunk) {
        byte[][][] expected = generator.generateChunkTerrain(chunk.getChunkPosition());
        for (int x = 0; x < Chunk.CHUNK_SIZE; x++) {
            for (int y = 0; y < Chunk.CHUNK_HEIGHT; y++) {
                for (int z = 0; z < Chunk.CHUNK_SIZE; z++) {
                    assertEquals(expected[x][y][z], chunk.getBlock(x, y, z));
                }
            }
        }
    }

    @Test
    void usesMoreThanOneWorkerWhenCoresAllow() {
        assertTrue(ChunkLoader.WORKER_COUNT >= 1);
        if (Runtime.getRuntime().availableProcessors() > 2) {
            assertTrue(ChunkLoader.WORKER_COUNT > 1);
        }
    }

    @Test
    void nothingIsFinishedBeforeAnythingIsRequested() {
        assertTrue(loader.poll().isEmpty());
    }

    @Test
    void requestedChunksArriveInTheFinishedQueue() throws InterruptedException {
        Set<Vector3i> requested = Set.of(new Vector3i(0, 0, 0), new Vector3i(-2, 0, 5), new Vector3i(7, 0, -1));
        for (Vector3i position : requested) {
            loader.request(position);
        }

        Set<Vector3i> arrived = new HashSet<>();
        for (ChunkLoader.LoadResult result : waitForResults(loader, requested.size())) {
            assertTrue(result.succeeded());
            assertEquals(result.position(), result.chunk().getChunkPosition());
            arrived.add(result.position());
        }
        assertEquals(requested, arrived);
        assertTrue(loader.poll().isEmpty(), "each chunk arrives once");
    }

    @Test
    void requestedChunksUseTheSeededTerrain() throws InterruptedException {
        loader.request(new Vector3i(-1, 0, 3));

        assertSeededTerrain(waitForResults(loader, 1).get(0).chunk());
    }

    @Test
    void changingTheRequestedVectorAfterwardsDoesNotChangeTheRequest() throws InterruptedException {
        Vector3i position = new Vector3i(4, 0, 4);
        loader.request(position);
        position.set(100, 0, 100);

        assertEquals(new Vector3i(4, 0, 4), waitForResults(loader, 1).get(0).position());
    }

    @Test
    void aFailedGenerationIsReportedInsteadOfLost() throws InterruptedException {
        ChunkLoader failing = new ChunkLoader(new TerrainGenerator(SEED) {
            @Override
            public byte[][][] generateChunkTerrain(Vector3i chunkPosition) {
                throw new IllegalStateException("generation failed on purpose");
            }
        }, null);
        try {
            failing.request(new Vector3i(1, 0, 1));

            ChunkLoader.LoadResult result = waitForResults(failing, 1).get(0);

            assertFalse(result.succeeded());
            assertEquals(new Vector3i(1, 0, 1), result.position());
            assertNull(result.chunk());
        } finally {
            failing.shutdown();
        }
    }

    @Test
    void loadAllWaitsAndReturnsChunksInTheGivenOrder() {
        List<Vector3i> positions = List.of(new Vector3i(0, 0, 0), new Vector3i(1, 0, 0), new Vector3i(-3, 0, 2));

        List<Chunk> chunks = loader.loadAll(positions);

        assertEquals(positions.size(), chunks.size());
        for (int i = 0; i < positions.size(); i++) {
            assertEquals(positions.get(i), chunks.get(i).getChunkPosition());
        }
        assertSeededTerrain(chunks.get(2));
        assertTrue(loader.poll().isEmpty(), "loadAll does not use the finished queue");
    }

    @Test
    void loadAllFailsLoudlyWhenGenerationFails() {
        ChunkLoader failing = new ChunkLoader(new TerrainGenerator(SEED) {
            @Override
            public byte[][][] generateChunkTerrain(Vector3i chunkPosition) {
                throw new IllegalStateException("generation failed on purpose");
            }
        }, null);
        try {
            assertThrows(IllegalStateException.class, () -> failing.loadAll(List.of(new Vector3i())));
        } finally {
            failing.shutdown();
        }
    }

    @Test
    void buildAllVertexDataMatchesBuildingEachChunkOnItsOwn() {
        List<Chunk> chunks = loader.loadAll(List.of(new Vector3i(0, 0, 0), new Vector3i(5, 0, 5)));

        List<int[]> data = loader.buildAllVertexData(chunks);

        assertEquals(2, data.size());
        for (int i = 0; i < chunks.size(); i++) {
            assertArrayEquals(chunks.get(i).buildVertexData(), data.get(i));
        }
    }

    @Test
    void shutdownStopsTheWorkersAndDropsEverythingStillQueued() {
        for (int x = 0; x < 20; x++) {
            loader.request(new Vector3i(x, 0, 0));
        }

        loader.shutdown();

        assertTrue(loader.poll().isEmpty());
    }
}
