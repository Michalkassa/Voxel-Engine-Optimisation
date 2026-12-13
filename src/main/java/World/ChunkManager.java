package World;

import org.joml.Vector3f;
import org.joml.Vector3i;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

// Owns the full-detail chunks around the player. Everything here runs on the main (render) thread:
// generation is the only work handed to other threads, through ChunkLoader.
//
// Each frame update() does, in order:
//   1. recenter the queues if the player moved into another chunk
//   2. unload chunks that are now out of range
//   3. collect chunks the workers have finished
//   4. request the nearest missing chunks, keeping a few in flight
//   5. build a couple of meshes for chunks whose neighbours are all loaded
public class ChunkManager {

    // Building a mesh and uploading it to the GPU happens on the render thread, so only a few per frame
    static final int MESHES_PER_FRAME = 2;
    // Requests waiting or running at once. Enough to keep every worker busy, few enough that when the player
    // moves, the new nearest chunks don't wait behind a long backlog of chunks that were nearest a moment ago.
    private static final int MAX_IN_FLIGHT = ChunkLoader.WORKER_COUNT * 2;

    private final ChunkStates states = new ChunkStates();
    private final ChunkLoader loader;

    private Vector3i streamCentre;
    private int streamDistance = -1;

    public ChunkManager(long seed) {
        this.loader = new ChunkLoader(new TerrainGenerator(seed), this);
    }

    // The per-frame update: stream chunks in and out around the player, then build a few meshes
    public void update(Vector3i playerChunk, int distance) {
        streamChunks(playerChunk, distance);
        buildQueuedMeshes(MESHES_PER_FRAME);
    }

    // Steps 1-4 of the update. Needs no GPU, so it can be called without a window.
    public void streamChunks(Vector3i centre, int distance) {
        if (!centre.equals(streamCentre) || distance != streamDistance) {
            streamCentre = new Vector3i(centre);
            streamDistance = distance;
            states.recenter(centre, distance);
        }

        unloadFarChunks();
        collectFinishedChunks();
        requestNearestChunks();
    }

    private void unloadFarChunks() {
        Optional<Chunk> toUnload;
        while ((toUnload = states.nextToUnload()).isPresent()) {
            toUnload.get().cleanup();
        }
    }

    private void collectFinishedChunks() {
        Optional<ChunkLoader.LoadResult> result;
        while ((result = loader.poll()).isPresent()) {
            if (result.get().succeeded()) {
                states.add(result.get().chunk());
            } else {
                states.requestFailed(result.get().position());
            }
        }
    }

    private void requestNearestChunks() {
        while (states.requestedCount() < MAX_IN_FLIGHT) {
            Optional<Vector3i> toLoad = states.nextToLoad();
            if (toLoad.isEmpty()) break;
            loader.request(toLoad.get());
        }
    }

    // Step 5 of the update. Creates GPU buffers, so it must run on the render thread.
    public void buildQueuedMeshes(int limit) {
        for (int i = 0; i < limit; i++) {
            Optional<Chunk> toMesh = states.nextToMesh();
            if (toMesh.isEmpty()) break;
            toMesh.get().buildMesh();
        }
    }

    // Startup: generates every chunk within distance of centre on the workers and waits until they are all loaded
    public void loadAround(Vector3i centre, int distance) {
        streamCentre = new Vector3i(centre);
        streamDistance = distance;
        states.recenter(centre, distance);

        List<Vector3i> missing = new ArrayList<>();
        Optional<Vector3i> toLoad;
        while ((toLoad = states.nextToLoad()).isPresent()) {
            missing.add(toLoad.get());
        }
        for (Chunk chunk : loader.loadAll(missing)) {
            states.add(chunk);
        }
    }

    // Startup: meshes every chunk that is ready. The vertex data is built on the workers while this thread
    // waits, so no chunk can change underneath them; the GPU upload then happens here on the render thread.
    public void buildAllQueuedMeshes() {
        List<Chunk> ready = new ArrayList<>();
        Optional<Chunk> toMesh;
        while ((toMesh = states.nextToMesh()).isPresent()) {
            ready.add(toMesh.get());
        }

        List<int[]> vertexData = loader.buildAllVertexData(ready);
        for (int i = 0; i < ready.size(); i++) {
            ready.get(i).uploadMesh(vertexData.get(i));
        }
    }

    // Generates one chunk right here on the calling thread. Mostly for tests; the game streams chunks instead.
    public void loadChunk(Vector3i position) {
        if (!states.isLoaded(position)) {
            states.add(loader.generate(position));
        }
    }

    // Ambient occlusion reads blocks diagonally across chunk corners, so all 8 neighbours are needed
    public boolean hasAllNeighbours(Vector3i position) {
        return states.hasAllNeighbours(position);
    }

    public Chunk getChunk(Vector3f world_position) {
        int chunkX = Math.floorDiv((int) Math.floor(world_position.x + 0.5f), Chunk.CHUNK_SIZE);
        int chunkZ = Math.floorDiv((int) Math.floor(world_position.z + 0.5f), Chunk.CHUNK_SIZE);
        return getChunk(new Vector3i(chunkX, 0, chunkZ));
    }

    public Chunk getChunk(Vector3i position) {
        return states.get(position);
    }

    public boolean isBlockAt(Vector3i world_position) {
        Vector3i chunkCoordinates = new Vector3i(Math.floorDiv(world_position.x, Chunk.CHUNK_SIZE), 0, Math.floorDiv(world_position.z, Chunk.CHUNK_SIZE));
        Vector3i localCoordinates = new Vector3i(Math.floorMod(world_position.x, Chunk.CHUNK_SIZE), world_position.y, Math.floorMod(world_position.z, Chunk.CHUNK_SIZE));

        Chunk chunk = getChunk(chunkCoordinates);

        if (chunk == null || localCoordinates.y < 0 || localCoordinates.y >= Chunk.CHUNK_HEIGHT) {
            return false;
        }

        try {
            return chunk.getBlock(localCoordinates.x, localCoordinates.y, localCoordinates.z) != 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public byte getBlockAt(Vector3i world_position) {
        Vector3i chunkCoordinates = new Vector3i(Math.floorDiv(world_position.x, Chunk.CHUNK_SIZE), 0, Math.floorDiv(world_position.z, Chunk.CHUNK_SIZE));
        Vector3i localCoordinates = new Vector3i(Math.floorMod(world_position.x, Chunk.CHUNK_SIZE), world_position.y, Math.floorMod(world_position.z, Chunk.CHUNK_SIZE));

        Chunk chunk = getChunk(chunkCoordinates);

        if (chunk == null || localCoordinates.y < 0 || localCoordinates.y >= Chunk.CHUNK_HEIGHT) {
            return 0;
        }

        try {
            return chunk.getBlock(localCoordinates.x, localCoordinates.y, localCoordinates.z);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    public void setBlockAt(Vector3i world_position, byte block_type) {
        Vector3i chunkCoordinates = new Vector3i(Math.floorDiv(world_position.x, Chunk.CHUNK_SIZE), 0, Math.floorDiv(world_position.z, Chunk.CHUNK_SIZE));
        Vector3i localCoordinates = new Vector3i(Math.floorMod(world_position.x, Chunk.CHUNK_SIZE), world_position.y, Math.floorMod(world_position.z, Chunk.CHUNK_SIZE));

        Chunk chunk = getChunk(chunkCoordinates);

        if (chunk == null || localCoordinates.y < 0 || localCoordinates.y >= Chunk.CHUNK_HEIGHT) {
            throw new RuntimeException("Trying to set block that doesnt Exist");
        }
        chunk.setBlock(localCoordinates, block_type);
        if (chunk.hasMesh()) {
            chunk.buildMesh();
        }

        // Blocks on an edge shade faces in the neighbouring chunk, and corner blocks in the diagonal one too
        int edgeX = edgeDirection(localCoordinates.x);
        int edgeZ = edgeDirection(localCoordinates.z);
        if (edgeX != 0) rebuildMeshedChunk(chunkCoordinates.x + edgeX, chunkCoordinates.z);
        if (edgeZ != 0) rebuildMeshedChunk(chunkCoordinates.x, chunkCoordinates.z + edgeZ);
        if (edgeX != 0 && edgeZ != 0) rebuildMeshedChunk(chunkCoordinates.x + edgeX, chunkCoordinates.z + edgeZ);
    }

    private static int edgeDirection(int local) {
        if (local == 0) return -1;
        if (local == Chunk.CHUNK_SIZE - 1) return 1;
        return 0;
    }

    private void rebuildMeshedChunk(int chunkX, int chunkZ) {
        Chunk chunk = getChunk(new Vector3i(chunkX, 0, chunkZ));
        if (chunk != null && chunk.hasMesh()) {
            chunk.buildMesh();
        }
    }

    public void unloadChunk(Vector3i position) {
        states.remove(position).ifPresent(Chunk::cleanup);
    }

    public boolean isChunkLoaded(Vector3i position) {
        return states.isLoaded(position);
    }

    public Set<Vector3i> getLoadedChunks() {
        return new HashSet<>(states.positions());
    }

    // Stops the workers first so nothing new arrives, then frees every chunk's GPU buffers
    public void cleanup() {
        loader.shutdown();
        for (Chunk chunk : states.removeAll()) {
            chunk.cleanup();
        }
    }
}
