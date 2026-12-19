package tatreez.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import tatreez.core.Model.Block;
import tatreez.core.Model.Tally;

/** The input files. Every experiment uses the same Dataset object, so the data never changes between runs. */
public final class Dataset {
    public final Path folder;
    public final List<Path> files;
    public final long bytes;
    /** Line/word/char totals from the reference pass; null until {@link Benchmark#scan()} has run. */
    public volatile Tally totals;

    private Dataset(Path folder, List<Path> files, long bytes) {
        this.folder = folder; this.files = files; this.bytes = bytes;
    }

    public static Dataset open(Path folder) throws IOException {
        List<Path> files;
        try (Stream<Path> s = Files.list(folder)) {
            files = s.filter(Files::isRegularFile)
                     .filter(p -> p.getFileName().toString().matches("(?i).*\\.(txt|log|csv|json|xml)"))
                     .sorted().toList();
        }
        long bytes = 0;
        for (Path p : files) bytes += Files.size(p);
        return new Dataset(folder, files, bytes);
    }

    /** One block per file. Used by Parts A, B and C. */
    public List<Block> fileBlocks() throws IOException {
        List<Block> out = new ArrayList<>();
        for (Path p : files) { long n = Files.size(p); out.add(new Block(p, 0, n, n)); }
        return out;
    }

    /** Every file cut into blocks of the given size. Used by Part D so that 32 or 64 threads all have work. */
    public List<Block> splitBlocks(long blockSize) throws IOException {
        List<Block> out = new ArrayList<>();
        for (Path p : files) {
            long n = Files.size(p);
            for (long at = 0; at < n; at += blockSize) out.add(new Block(p, at, Math.min(blockSize, n - at), n));
        }
        return out;
    }
}
