package tatreez.core;

import java.nio.file.Path;

/** Small immutable data types shared by the whole program. */
public final class Model {
    private Model() {}

    /** The work done on the data. COUNT mostly reads; SHA256 mostly computes. */
    public enum Task {
        COUNT("Count lines/words/chars", "I/O-bound"),
        SHA256("SHA-256 hashing", "CPU-bound");

        public final String title, kind;
        Task(String title, String kind) { this.title = title; this.kind = kind; }
    }

    /** How the work units are executed. */
    public enum Strategy {
        SEQUENTIAL("Sequential (no threads)"),
        THREAD_PER_FILE("One thread per file"),
        POOL("Fixed thread pool");

        public final String title;
        Strategy(String title) { this.title = title; }
    }

    /** One unit of work: a byte range of a file. A whole file is the range [0, size). */
    public record Block(Path file, long start, long length, long fileSize) {
        public boolean endsFile() { return start + length >= fileSize; }
    }

    /** Counters for a piece of text. Tallies of neighbouring blocks can be added. */
    public record Tally(long bytes, long lines, long words, long chars) {
        public static final Tally ZERO = new Tally(0, 0, 0, 0);
        public Tally plus(Tally o) {
            return new Tally(bytes + o.bytes, lines + o.lines, words + o.words, chars + o.chars);
        }
        public boolean sameCounts(Tally o) {
            return o != null && lines == o.lines && words == o.words && chars == o.chars;
        }
    }

    /** What one thread produced for one block. */
    public record BlockResult(Block block, Tally tally, String sha256, String thread) {}

    /** One timed execution over the whole dataset. */
    public record RunResult(long nanos, Tally total, int blocks) {
        public double seconds() { return nanos / 1e9; }
    }
}
