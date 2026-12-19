package tatreez.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import tatreez.core.Model.Block;
import tatreez.core.Model.RunResult;
import tatreez.core.Model.Strategy;
import tatreez.core.Model.Tally;
import tatreez.core.Model.Task;

/**
 * Runs the four parts of the assignment and stores the measurements.
 *
 * Fairness rules applied to every configuration:
 *  - the same files, the same machine, the same JVM;
 *  - one warm-up pass first, so every timed run reads from the operating-system file cache
 *    (otherwise the first experiment would pay for the disk and the later ones would not);
 *  - each configuration is repeated and the mean is reported;
 *  - garbage collection is requested between runs, outside the timed region.
 */
public final class Benchmark {

    /** Progress callbacks. They are called from the benchmark thread. */
    public interface Listener {
        void log(String line);
        void progress(int done, int total, String what);
        void changed();
    }

    /** Part D block size: 8 MB. A 70 MB file gives 9 blocks, so 10 files give about 90 work units. */
    public static final long BLOCK_SIZE = 8L << 20;

    public final Dataset data;
    public final List<Measurement> results = new ArrayList<>();
    private final Listener listener;
    private volatile boolean cancelled;
    private int done, total;

    public Benchmark(Dataset data, Listener listener) { this.data = data; this.listener = listener; }

    public void cancel() { cancelled = true; }

    /** Runs the given parts (a string such as "A", "BD" or "ABCD"). */
    public void run(String parts, int reps, int[] threadCounts) throws Exception {
        cancelled = false;
        done = 0;
        total = plannedRuns(parts, reps, threadCounts);
        scan();
        for (char p : parts.toCharArray()) {
            if (cancelled) break;
            switch (p) {
                case 'A' -> baseline(Task.COUNT, reps, true);
                case 'B' -> { baseline(Task.COUNT, reps, false); perFile("B", Task.COUNT, reps); }
                case 'C' -> { baseline(Task.SHA256, reps, true); perFile("C", Task.SHA256, reps); }
                case 'D' -> {
                    baseline(Task.COUNT, reps, false);
                    baseline(Task.SHA256, reps, false);
                    List<Block> blocks = data.splitBlocks(BLOCK_SIZE);
                    for (Task task : Task.values())
                        for (int n : threadCounts)
                            measure("D", task, Strategy.POOL, n, blocks, reps);
                }
                default -> throw new IllegalArgumentException("Unknown part: " + p);
            }
        }
        listener.log(cancelled ? "Stopped." : "Finished.");
        listener.progress(total, total, cancelled ? "Stopped" : "Finished");
    }

    /** Reference pass: loads the files into the OS cache and records the correct totals. */
    public void scan() throws Exception {
        if (data.totals != null) return;
        listener.log("Warm-up pass over " + data.files.size() + " files (not timed)...");
        listener.progress(done, total, "Warm-up pass");
        RunResult r = Runner.run(data.fileBlocks(), Task.COUNT, Strategy.SEQUENTIAL, 1);
        data.totals = r.total();
        if (!data.files.isEmpty())            // let the JVM compile the hashing code before anything is timed
            Runner.run(data.fileBlocks().subList(0, 1), Task.SHA256, Strategy.SEQUENTIAL, 1);
        listener.log(String.format(Locale.US, "Dataset: %,d lines, %,d words, %,d characters, %.1f MB",
                r.total().lines(), r.total().words(), r.total().chars(), data.bytes / 1048576.0));
        listener.changed();
    }

    private void baseline(Task task, int reps, boolean force) throws Exception {
        if (!force && find(task, Strategy.SEQUENTIAL, 1) != null) return;
        measure(task == Task.COUNT ? "A" : "C", task, Strategy.SEQUENTIAL, 1, data.fileBlocks(), reps);
    }

    private void perFile(String part, Task task, int reps) throws Exception {
        measure(part, task, Strategy.THREAD_PER_FILE, data.files.size(), data.fileBlocks(), reps);
    }

    private void measure(String part, Task task, Strategy strategy, int threads, List<Block> blocks, int reps) throws Exception {
        if (cancelled) return;
        String what = "Part " + part + " | " + task.title + " | " + strategy.title + (strategy == Strategy.POOL ? " x" + threads : "");
        listener.log(what);
        double[] seconds = new double[reps];
        boolean verified = true;
        for (int i = 0; i < reps; i++) {
            if (cancelled) return;
            listener.progress(done, total, what + "  (run " + (i + 1) + "/" + reps + ")");
            System.gc();
            Thread.sleep(150);
            RunResult r = Runner.run(blocks, task, strategy, threads);
            seconds[i] = r.seconds();
            Tally t = r.total();
            verified &= t.bytes() == data.bytes && (task != Task.COUNT || t.sameCounts(data.totals));
            done++;
        }
        Measurement m = new Measurement(part, task, strategy, threads, blocks.size(), seconds, verified);
        synchronized (results) {
            results.removeIf(x -> x.task() == task && x.strategy() == strategy && x.threads() == threads);
            results.add(m);
        }
        listener.log(String.format(Locale.US, "   mean %.3f s   std %.3f s   speedup %.2fx   %s",
                m.mean(), m.std(), speedup(m), verified ? "result verified" : "RESULT MISMATCH"));
        listener.changed();
    }

    private int plannedRuns(String parts, int reps, int[] threadCounts) {
        boolean count = find(Task.COUNT, Strategy.SEQUENTIAL, 1) != null, sha = find(Task.SHA256, Strategy.SEQUENTIAL, 1) != null;
        int runs = 0;
        for (char p : parts.toCharArray()) {
            if (p == 'A') { runs++; count = true; }
            if (p == 'B') { if (!count) { runs++; count = true; } runs++; }
            if (p == 'C') { runs += 2; sha = true; }
            if (p == 'D') { if (!count) { runs++; count = true; } if (!sha) { runs++; sha = true; } runs += 2 * threadCounts.length; }
        }
        return runs * reps;
    }

    /** Reads the measurements of an earlier export (its raw_runs.csv) so they can be shown again. */
    public void load(java.nio.file.Path exportDir) throws Exception {
        scan();
        java.util.Map<String, List<Double>> runs = new java.util.LinkedHashMap<>();
        List<String> lines = java.nio.file.Files.readAllLines(exportDir.resolve("raw_runs.csv"));
        for (String line : lines.subList(1, lines.size())) {
            String[] f = line.split(",");
            runs.computeIfAbsent(f[0] + "," + f[1] + "," + f[2] + "," + f[3], k -> new ArrayList<>()).add(Double.parseDouble(f[5]));
        }
        int perFile = data.files.size(), split = data.splitBlocks(BLOCK_SIZE).size();
        synchronized (results) {
            results.clear();
            runs.forEach((key, v) -> {
                String[] f = key.split(",");
                Strategy st = Strategy.valueOf(f[2]);
                results.add(new Measurement(f[0], Task.valueOf(f[1]), st, Integer.parseInt(f[3]), st == Strategy.POOL ? split : perFile,
                        v.stream().mapToDouble(Double::doubleValue).toArray(), true));
            });
        }
        listener.log("Loaded earlier results from " + exportDir);
        listener.progress(1, 1, "Showing saved results from " + exportDir.getFileName());
        listener.changed();
    }

    // ---- queries used by the window and the exporter ----

    public Measurement find(Task task, Strategy strategy, int threads) {
        synchronized (results) {
            for (Measurement m : results)
                if (m.task() == task && m.strategy() == strategy && (strategy != Strategy.POOL || m.threads() == threads)) return m;
            return null;
        }
    }

    public List<Measurement> pool(Task task) {
        synchronized (results) {
            return results.stream().filter(m -> m.task() == task && m.strategy() == Strategy.POOL)
                    .sorted((a, b) -> Integer.compare(a.threads(), b.threads())).toList();
        }
    }

    public List<Measurement> all() {
        synchronized (results) {
            return results.stream().sorted((a, b) -> {
                int c = a.part().compareTo(b.part());
                if (c == 0) c = a.task().compareTo(b.task());
                if (c == 0) c = a.strategy().compareTo(b.strategy());
                return c != 0 ? c : Integer.compare(a.threads(), b.threads());
            }).toList();
        }
    }

    /** Speedup = sequential time / this time, for the same task. NaN when the baseline is missing. */
    public double speedup(Measurement m) {
        Measurement base = find(m.task(), Strategy.SEQUENTIAL, 1);
        return base == null ? Double.NaN : base.mean() / m.mean();
    }

    /** Efficiency = speedup / threads, in percent. 100% means every thread is fully useful. */
    public double efficiency(Measurement m) { return 100 * speedup(m) / m.threads(); }

    /** The pool size with the lowest mean time for the task, or null. */
    public Measurement best(Task task) {
        Measurement best = null;
        for (Measurement m : pool(task)) if (best == null || m.mean() < best.mean()) best = m;
        return best;
    }
}
