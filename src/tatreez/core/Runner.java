package tatreez.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import tatreez.core.Model.Block;
import tatreez.core.Model.BlockResult;
import tatreez.core.Model.RunResult;
import tatreez.core.Model.Strategy;
import tatreez.core.Model.Tally;
import tatreez.core.Model.Task;

/**
 * Executes the work once and measures the wall-clock time.
 * The timer includes creating and joining the threads, because that cost is part of using threads.
 */
public final class Runner {
    private Runner() {}

    public static RunResult run(List<Block> blocks, Task task, Strategy strategy, int threads) throws Exception {
        long t0 = System.nanoTime();
        List<BlockResult> results = switch (strategy) {
            case SEQUENTIAL -> sequential(blocks, task);
            case THREAD_PER_FILE -> threadPerBlock(blocks, task);
            case POOL -> pool(blocks, task, threads);
        };
        long nanos = System.nanoTime() - t0;
        Tally total = Tally.ZERO;
        for (BlockResult r : results) total = total.plus(r.tally());
        return new RunResult(nanos, total, results.size());
    }

    /** Baseline: one block after another on the calling thread. */
    private static List<BlockResult> sequential(List<Block> blocks, Task task) throws Exception {
        List<BlockResult> out = new ArrayList<>(blocks.size());
        for (Block b : blocks) out.add(FileProcessor.process(b, task));
        return out;
    }

    /** One new thread for every block: start them all, then wait for all (join). */
    private static List<BlockResult> threadPerBlock(List<Block> blocks, Task task) throws Exception {
        BlockResult[] out = new BlockResult[blocks.size()];
        AtomicReference<Exception> error = new AtomicReference<>();
        Thread[] workers = new Thread[blocks.size()];
        for (int i = 0; i < workers.length; i++) {
            final int k = i;
            workers[i] = new Thread(() -> {
                try { out[k] = FileProcessor.process(blocks.get(k), task); }   // each thread writes its own slot
                catch (Exception e) { error.compareAndSet(null, e); }
            }, "file-thread-" + (i + 1));
            workers[i].start();
        }
        for (Thread t : workers) t.join();
        if (error.get() != null) throw error.get();
        return List.of(out);
    }

    /** A fixed number of threads take blocks from a shared queue until none are left. */
    private static List<BlockResult> pool(List<Block> blocks, Task task, int threads) throws Exception {
        AtomicInteger id = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(threads, r -> new Thread(r, "pool-thread-" + id.incrementAndGet()));
        try {
            List<Callable<BlockResult>> jobs = new ArrayList<>(blocks.size());
            for (Block b : blocks) jobs.add(() -> FileProcessor.process(b, task));
            List<BlockResult> out = new ArrayList<>(blocks.size());
            for (Future<BlockResult> f : pool.invokeAll(jobs)) out.add(f.get());
            return out;
        } finally {
            pool.shutdown();
        }
    }
}
