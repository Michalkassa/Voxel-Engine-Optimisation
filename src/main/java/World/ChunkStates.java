package World;

import org.joml.Vector3i;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;

// Keeps every loaded chunk column and the queues of what still has to happen to them: load, unload or mesh.
// Only the main (render) thread uses this class, so plain collections are enough. The worker threads never
// touch it; they hand finished chunks back through ChunkLoader's finished queue.
public class ChunkStates {

    // The 8 chunks around a chunk. Meshing needs all of them because ambient occlusion looks across corners.
    private static final int[][] NEIGHBOUR_OFFSETS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    private final Map<Vector3i, Chunk> chunks = new HashMap<>();
    private final Queue<Vector3i> loadQueue = new ArrayDeque<>();
    private final Queue<Vector3i> unloadQueue = new ArrayDeque<>();
    private final Queue<Vector3i> meshQueue = new ArrayDeque<>();
    // Handed out by nextToLoad and not back yet, so the same chunk is never generated twice
    private final Set<Vector3i> requested = new HashSet<>();
    private final Set<Vector3i> meshed = new HashSet<>();

    // null until the first recenter; until then every chunk is accepted
    private Vector3i centre;
    private int distance;

    // Rebuilds the load and unload queues around a new centre chunk. Only needed when the player
    // moves into another chunk, not every frame.
    public void recenter(Vector3i centre, int distance) {
        this.centre = new Vector3i(centre);
        this.distance = distance;
        fillLoadQueue();
        fillUnloadQueue();
    }

    // Next position to generate, nearest first. It counts as requested until add or requestFailed is called.
    public Optional<Vector3i> nextToLoad() {
        while (!loadQueue.isEmpty()) {
            Vector3i position = loadQueue.poll();
            if (chunks.containsKey(position) || requested.contains(position)) continue;
            requested.add(position);
            return Optional.of(new Vector3i(position));
        }
        return Optional.empty();
    }

    public int requestedCount() {
        return requested.size();
    }

    // Generation failed, so forget the request; the next recenter queues the position again
    public void requestFailed(Vector3i position) {
        requested.remove(position);
    }

    // Removes the next out-of-range chunk and returns it so the caller can free its mesh
    public Optional<Chunk> nextToUnload() {
        while (!unloadQueue.isEmpty()) {
            Optional<Chunk> removed = remove(unloadQueue.poll());
            if (removed.isPresent()) return removed;
        }
        return Optional.empty();
    }

    // Stores a finished chunk and queues it and its neighbours for meshing, since a neighbour may have been
    // waiting for exactly this chunk. Returns false when the chunk is dropped: the player moved away while it
    // was being generated, or a chunk is already loaded there.
    public boolean add(Chunk chunk) {
        Vector3i position = new Vector3i(chunk.getChunkPosition());
        requested.remove(position);
        if (chunks.containsKey(position) || !isInRange(position)) return false;

        chunks.put(position, chunk);
        meshQueue.add(position);
        for (int[] offset : NEIGHBOUR_OFFSETS) {
            meshQueue.add(new Vector3i(position.x + offset[0], 0, position.z + offset[1]));
        }
        return true;
    }

    // Next loaded chunk that has all 8 neighbours and no mesh yet. Each chunk is handed out once.
    // Chunks still missing a neighbour are skipped here and queued again when that neighbour arrives.
    public Optional<Chunk> nextToMesh() {
        while (!meshQueue.isEmpty()) {
            Vector3i position = meshQueue.poll();
            Chunk chunk = chunks.get(position);
            if (chunk == null || meshed.contains(position) || !hasAllNeighbours(position)) continue;
            meshed.add(position);
            return Optional.of(chunk);
        }
        return Optional.empty();
    }

    public boolean hasAllNeighbours(Vector3i position) {
        for (int[] offset : NEIGHBOUR_OFFSETS) {
            if (!chunks.containsKey(new Vector3i(position.x + offset[0], 0, position.z + offset[1]))) {
                return false;
            }
        }
        return true;
    }

    // The chunk at a chunk position, or null when none is loaded there
    public Chunk get(Vector3i position) {
        return chunks.get(position);
    }

    public boolean isLoaded(Vector3i position) {
        return chunks.containsKey(position);
    }

    public Collection<Chunk> loaded() {
        return Collections.unmodifiableCollection(chunks.values());
    }

    public Set<Vector3i> positions() {
        return Collections.unmodifiableSet(chunks.keySet());
    }

    public Optional<Chunk> remove(Vector3i position) {
        meshed.remove(position);
        return Optional.ofNullable(chunks.remove(position));
    }

    public List<Chunk> removeAll() {
        List<Chunk> removed = new ArrayList<>(chunks.values());
        chunks.clear();
        loadQueue.clear();
        unloadQueue.clear();
        meshQueue.clear();
        requested.clear();
        meshed.clear();
        centre = null;
        return removed;
    }

    private boolean isInRange(Vector3i position) {
        if (centre == null) return true;
        return Math.abs(position.x - centre.x) <= distance && Math.abs(position.z - centre.z) <= distance;
    }

    // Walks outwards from the centre one square ring at a time, so the nearest chunks load first.
    // Ring k has 8k chunks: up the +x side, along +z, down the -x side, along -z, then back up +x to the start.
    private void fillLoadQueue() {
        loadQueue.clear();
        tryQueue(centre.x, centre.z);

        for (int k = 1; k <= distance; k++) {
            for (int z = 0; z < k; z++) tryQueue(centre.x + k, centre.z + z);
            for (int x = k; x > -k; x--) tryQueue(centre.x + x, centre.z + k);
            for (int z = k; z > -k; z--) tryQueue(centre.x - k, centre.z + z);
            for (int x = -k; x < k; x++) tryQueue(centre.x + x, centre.z - k);
            for (int z = -k; z < 0; z++) tryQueue(centre.x + k, centre.z + z);
        }
    }

    private void tryQueue(int x, int z) {
        Vector3i position = new Vector3i(x, 0, z);
        if (!chunks.containsKey(position) && !requested.contains(position)) {
            loadQueue.add(position);
        }
    }

    private void fillUnloadQueue() {
        unloadQueue.clear();
        for (Vector3i position : chunks.keySet()) {
            if (!isInRange(position)) {
                unloadQueue.add(position);
            }
        }
    }
}
