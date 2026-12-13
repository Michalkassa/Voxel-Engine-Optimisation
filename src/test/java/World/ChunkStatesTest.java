package World;

import org.joml.Vector3i;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ChunkStatesTest {

    private ChunkStates states;

    @BeforeEach
    void setUp() {
        states = new ChunkStates();
    }

    private static Chunk emptyChunk(int x, int z) {
        return new Chunk(new Vector3i(x, 0, z), null, new byte[0][][]);
    }

    private static int ring(Vector3i position, Vector3i centre) {
        return Math.max(Math.abs(position.x - centre.x), Math.abs(position.z - centre.z));
    }

    private List<Vector3i> drainLoadQueue() {
        List<Vector3i> positions = new ArrayList<>();
        Optional<Vector3i> next;
        while ((next = states.nextToLoad()).isPresent()) {
            positions.add(next.get());
        }
        return positions;
    }

    private void addSquare(int centreX, int centreZ, int radius) {
        for (int x = centreX - radius; x <= centreX + radius; x++) {
            for (int z = centreZ - radius; z <= centreZ + radius; z++) {
                states.add(emptyChunk(x, z));
            }
        }
    }

    @Test
    void nothingIsLoadedOrQueuedInitially() {
        assertTrue(states.loaded().isEmpty());
        assertTrue(states.nextToLoad().isEmpty());
        assertTrue(states.nextToUnload().isEmpty());
        assertTrue(states.nextToMesh().isEmpty());
        assertEquals(0, states.requestedCount());
    }

    @Test
    void recenterQueuesEveryPositionInRangeNearestFirst() {
        Vector3i centre = new Vector3i(5, 0, -3);
        states.recenter(centre, 2);

        List<Vector3i> order = drainLoadQueue();

        assertEquals(25, order.size());
        assertEquals(25, new HashSet<>(order).size(), "no position is handed out twice");
        assertEquals(centre, order.get(0), "the player's own chunk comes first");
        for (int i = 1; i < order.size(); i++) {
            assertTrue(ring(order.get(i), centre) >= ring(order.get(i - 1), centre), "rings go outwards");
            assertTrue(ring(order.get(i), centre) <= 2, "nothing outside the distance");
        }
    }

    @Test
    void recenterSkipsChunksThatAreAlreadyLoaded() {
        states.add(emptyChunk(0, 0));
        states.add(emptyChunk(1, 0));

        states.recenter(new Vector3i(0, 0, 0), 1);
        List<Vector3i> order = drainLoadQueue();

        assertEquals(7, order.size());
        assertFalse(order.contains(new Vector3i(0, 0, 0)));
        assertFalse(order.contains(new Vector3i(1, 0, 0)));
    }

    @Test
    void handedOutPositionsCountAsRequestedUntilTheyArrive() {
        states.recenter(new Vector3i(0, 0, 0), 1);

        Vector3i first = states.nextToLoad().orElseThrow();
        Vector3i second = states.nextToLoad().orElseThrow();
        assertEquals(2, states.requestedCount());

        states.add(emptyChunk(first.x, first.z));
        assertEquals(1, states.requestedCount());

        states.requestFailed(second);
        assertEquals(0, states.requestedCount());
    }

    @Test
    void recenterDoesNotQueueARequestThatIsStillLoading() {
        states.recenter(new Vector3i(0, 0, 0), 0);
        Vector3i requested = states.nextToLoad().orElseThrow();

        states.recenter(new Vector3i(1, 0, 0), 1);

        assertFalse(drainLoadQueue().contains(requested));
    }

    @Test
    void aFailedRequestIsQueuedAgainOnTheNextRecenter() {
        states.recenter(new Vector3i(0, 0, 0), 0);
        Vector3i requested = states.nextToLoad().orElseThrow();
        states.requestFailed(requested);

        states.recenter(new Vector3i(0, 0, 0), 1);

        assertTrue(drainLoadQueue().contains(requested));
    }

    @Test
    void addStoresTheChunkAtItsPosition() {
        Chunk chunk = emptyChunk(3, -4);

        assertTrue(states.add(chunk));

        assertSame(chunk, states.get(new Vector3i(3, 0, -4)));
        assertTrue(states.isLoaded(new Vector3i(3, 0, -4)));
        assertEquals(Set.of(new Vector3i(3, 0, -4)), states.positions());
    }

    @Test
    void addDropsAChunkThatArrivesAfterThePlayerMovedAway() {
        states.recenter(new Vector3i(0, 0, 0), 2);

        assertFalse(states.add(emptyChunk(3, 0)));

        assertFalse(states.isLoaded(new Vector3i(3, 0, 0)));
        assertTrue(states.add(emptyChunk(2, -2)));
    }

    @Test
    void addKeepsTheChunkAlreadyLoadedAtThatPosition() {
        Chunk first = emptyChunk(0, 0);
        states.add(first);

        assertFalse(states.add(emptyChunk(0, 0)));

        assertSame(first, states.get(new Vector3i(0, 0, 0)));
    }

    @Test
    void recenterQueuesChunksOutOfRangeForUnloading() {
        addSquare(0, 0, 1);

        states.recenter(new Vector3i(1, 0, 0), 1);

        Set<Vector3i> unloaded = new HashSet<>();
        Optional<Chunk> next;
        while ((next = states.nextToUnload()).isPresent()) {
            unloaded.add(next.get().getChunkPosition());
        }
        assertEquals(Set.of(new Vector3i(-1, 0, -1), new Vector3i(-1, 0, 0), new Vector3i(-1, 0, 1)), unloaded);
        assertEquals(6, states.loaded().size());
        assertFalse(states.isLoaded(new Vector3i(-1, 0, 0)));
    }

    @Test
    void aChunkIsOnlyMeshedOnceAllEightNeighboursAreLoaded() {
        states.add(emptyChunk(0, 0));
        states.add(emptyChunk(1, 0));
        states.add(emptyChunk(-1, 0));
        states.add(emptyChunk(0, 1));
        states.add(emptyChunk(0, -1));
        assertTrue(states.nextToMesh().isEmpty(), "diagonals are needed for ambient occlusion");

        states.add(emptyChunk(1, 1));
        states.add(emptyChunk(1, -1));
        states.add(emptyChunk(-1, 1));
        assertTrue(states.nextToMesh().isEmpty());

        states.add(emptyChunk(-1, -1));
        assertEquals(new Vector3i(0, 0, 0), states.nextToMesh().orElseThrow().getChunkPosition());
        assertTrue(states.nextToMesh().isEmpty());
    }

    @Test
    void everyChunkWithAllNeighboursIsMeshedExactlyOnce() {
        addSquare(0, 0, 2);

        Set<Vector3i> meshed = new HashSet<>();
        Optional<Chunk> next;
        while ((next = states.nextToMesh()).isPresent()) {
            assertTrue(meshed.add(next.get().getChunkPosition()), "meshed twice: " + next.get().getChunkPosition());
        }

        Set<Vector3i> inner = new HashSet<>();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) inner.add(new Vector3i(x, 0, z));
        assertEquals(inner, meshed);
    }

    @Test
    void anUnloadedChunkIsMeshedAgainWhenItComesBack() {
        addSquare(0, 0, 1);
        assertTrue(states.nextToMesh().isPresent());

        states.remove(new Vector3i(0, 0, 0));
        states.add(emptyChunk(0, 0));

        assertEquals(new Vector3i(0, 0, 0), states.nextToMesh().orElseThrow().getChunkPosition());
    }

    @Test
    void hasAllNeighboursRequiresSidesAndDiagonals() {
        Vector3i centre = new Vector3i(0, 0, 0);
        addSquare(0, 0, 1);
        assertTrue(states.hasAllNeighbours(centre));

        states.remove(new Vector3i(1, 0, 1));
        assertFalse(states.hasAllNeighbours(centre));
    }

    @Test
    void removeReturnsTheRemovedChunk() {
        Chunk chunk = emptyChunk(2, 2);
        states.add(chunk);

        assertSame(chunk, states.remove(new Vector3i(2, 0, 2)).orElseThrow());
        assertTrue(states.remove(new Vector3i(2, 0, 2)).isEmpty());
    }

    @Test
    void removeAllEmptiesEverything() {
        addSquare(0, 0, 1);
        states.recenter(new Vector3i(5, 0, 5), 1);
        states.nextToLoad();

        List<Chunk> removed = states.removeAll();

        assertEquals(9, removed.size());
        assertTrue(states.loaded().isEmpty());
        assertTrue(states.nextToLoad().isEmpty());
        assertTrue(states.nextToUnload().isEmpty());
        assertTrue(states.nextToMesh().isEmpty());
        assertEquals(0, states.requestedCount());
    }
}
