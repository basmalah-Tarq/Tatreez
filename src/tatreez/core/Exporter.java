package tatreez.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import tatreez.core.Model.Task;

/** Writes the measurements to CSV and text files, ready for the report. */
public final class Exporter {
    private Exporter() {}

    /** Creates results/run_<date>_<time>/ and returns it. */
    public static Path export(Benchmark b, Path resultsRoot) throws IOException {
        Path dir = resultsRoot.resolve("run_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")));
        Files.createDirectories(dir);

        StringBuilder sum = new StringBuilder("part,task,kind,strategy,threads,work_units,runs,mean_s,std_s,min_s,max_s,ci95_s,cv_percent,speedup,efficiency_percent,verified\n");
        StringBuilder raw = new StringBuilder("part,task,strategy,threads,run,seconds\n");
        for (Measurement m : b.all()) {
            sum.append(String.format(Locale.US, "%s,%s,%s,%s,%d,%d,%d,%.4f,%.4f,%.4f,%.4f,%.4f,%.2f,%.3f,%.1f,%s%n",
                    m.part(), m.task(), m.task().kind, m.strategy(), m.threads(), m.blocks(), m.seconds().length,
                    m.mean(), m.std(), m.min(), m.max(), m.ci95(), m.cv(), b.speedup(m), b.efficiency(m), m.verified()));
            for (int i = 0; i < m.seconds().length; i++)
                raw.append(String.format(Locale.US, "%s,%s,%s,%d,%d,%.4f%n", m.part(), m.task(), m.strategy(), m.threads(), i + 1, m.seconds()[i]));
        }
        Files.writeString(dir.resolve("summary.csv"), sum, StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("raw_runs.csv"), raw, StandardCharsets.UTF_8);

        StringBuilder info = new StringBuilder("TATREEZ - experiment record\n\nMACHINE\n");
        SystemInfo.collect().forEach((k, v) -> info.append(String.format("  %-20s %s%n", k, v)));
        info.append("\nDATASET\n");
        info.append(String.format(Locale.US, "  %-20s %s%n", "Folder", b.data.folder.toAbsolutePath()));
        info.append(String.format(Locale.US, "  %-20s %d%n", "Files", b.data.files.size()));
        info.append(String.format(Locale.US, "  %-20s %.1f MB%n", "Total size", b.data.bytes / 1048576.0));
        if (b.data.totals != null) {
            info.append(String.format(Locale.US, "  %-20s %,d%n", "Lines", b.data.totals.lines()));
            info.append(String.format(Locale.US, "  %-20s %,d%n", "Words", b.data.totals.words()));
            info.append(String.format(Locale.US, "  %-20s %,d%n", "Characters", b.data.totals.chars()));
        }
        info.append(String.format(Locale.US, "  %-20s %d MB%n", "Part D block size", Benchmark.BLOCK_SIZE >> 20));
        info.append("\nBEST THREAD COUNT (Part D)\n");
        for (Task t : Task.values()) {
            Measurement best = b.best(t);
            if (best != null) info.append(String.format(Locale.US, "  %-26s %d threads, %.3f s, speedup %.2fx%n", t.title, best.threads(), best.mean(), b.speedup(best)));
        }
        Files.writeString(dir.resolve("experiment_info.txt"), info, StandardCharsets.UTF_8);
        return dir;
    }
}
