package World;

import org.joml.Vector3i;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// Generates chunk terrain on a pool of worker threads.
// The main thread asks for a chunk with request() and later picks up the result with poll(). The finished queue
// is the only thing the workers and the main thread share, which is why it is a ConcurrentLinkedQueue and
// everything else in the chunk system can use plain collections.
public class ChunkLoader {

    // Leave one core for the render thread
    static final int WORKER_COUNT = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
    private static final long SHUTDOWN_WAIT_SECONDS = 5;

    // A finished request. chunk is null when generation failed, so the caller can forget the request.
    public record LoadResult(Vector3i position, Chunk chunk) {
        public boolean succeeded() {
            return chunk != null;
        }
    }

    private final TerrainGenerator generator;
    // Stored in every chunk so it can look up its neighbours when it builds its mesh
    private final ChunkManager chunkManager;
    private final ExecutorService workers;
    private final Queue<LoadResult> finished = new ConcurrentLinkedQueue<>();

    public ChunkLoader(TerrainGenerator generator, ChunkManager chunkManager) {
        this.generator = generator;
        this.chunkManager = chunkManager;

        // Daemon threads so a stuck worker can never keep the game running after the window closes
        AtomicInteger workerNumber = new AtomicInteger();
        this.workers = Executors.newFixedThreadPool(WORKER_COUNT, task -> {
            Thread worker = new Thread(task, "ChunkWorker-" + workerNumber.incrementAndGet());
            worker.setDaemon(true);
            return worker;
        });
    }

    // Builds one chunk on the calling thread
    Chunk generate(Vector3i position) {
        return new Chunk(position, chunkManager, generator.generateChunkTerrain(position));
    }

    // Queues a chunk for a worker and returns straight away. The result shows up in poll().
    public void request(Vector3i position) {
        // Copy, so the caller can reuse or change its vector while the worker runs
        Vector3i copy = new Vector3i(position);
        workers.execute(() -> {
            try {
                finished.add(new LoadResult(copy, generate(copy)));
            } catch (RuntimeException e) {
                System.err.println("Failed to generate chunk at " + copy + ": " + e.getMessage());
                e.printStackTrace();
                finished.add(new LoadResult(copy, null));
            }
        });
    }

    // The next finished chunk, if any. Never blocks.
    public Optional<LoadResult> poll() {
        return Optional.ofNullable(finished.poll());
    }

    // Generates every position on the workers and waits for all of them. Used at startup, when the
    // game has nothing to draw until the area around the spawn exists.
    public List<Chunk> loadAll(List<Vector3i> positions) {
        List<Callable<Chunk>> tasks = new ArrayList<>(positions.size());
        for (Vector3i position : positions) {
            Vector3i copy = new Vector3i(position);
            tasks.add(() -> generate(copy));
        }
        return runAll(tasks);
    }

    // Builds the vertex data of every chunk on the workers and waits for all of them. Only safe while nothing
    // changes the chunks, because the workers read the chunks and their neighbours. Uploading the data to the GPU
    // still has to happen on the render thread.
    public List<int[]> buildAllVertexData(List<Chunk> chunks) {
        List<Callable<int[]>> tasks = new ArrayList<>(chunks.size());
        for (Chunk chunk : chunks) {
            tasks.add(chunk::buildVertexData);
        }
        return runAll(tasks);
    }

    // Stops the workers. Requests that have not started are dropped, and so is anything already finished.
    public void shutdown() {
        workers.shutdownNow();
        try {
            if (!workers.awaitTermination(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)) {
                System.err.println("Chunk workers did not stop within " + SHUTDOWN_WAIT_SECONDS + " seconds");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        finished.clear();
    }

    // invokeAll runs every task on the pool and returns once all are done, with results in the same order
    private <T> List<T> runAll(List<Callable<T>> tasks) {
        try {
            List<T> results = new ArrayList<>(tasks.size());
            for (Future<T> future : workers.invokeAll(tasks)) {
                results.add(future.get());
            }
            return results;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for chunk workers", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("A chunk worker failed: " + e.getCause().getMessage(), e.getCause());
        }
    }
}
