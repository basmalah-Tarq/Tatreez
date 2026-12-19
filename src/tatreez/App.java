package tatreez;

import java.nio.file.Path;
import java.util.Arrays;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import tatreez.core.Benchmark;
import tatreez.core.Dataset;
import tatreez.core.Exporter;
import tatreez.ui.MainFrame;

/**
 * Entry point.
 *   (no arguments)                                   opens the window
 *   --show DIR                                      opens the window with the results of an earlier export
 *   --cli [--data DIR] [--reps N] [--threads 1,2,4] [--parts ABCD]   runs without a window and exports the results
 */
public final class App {

    public static void main(String[] args) throws Exception {
        String data = "data", parts = "ABCD", threads = MainFrame.DEFAULT_THREADS, shot = null, show = null;
        int reps = 10;
        boolean cli = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--cli" -> cli = true;
                case "--data" -> data = args[++i];
                case "--reps" -> reps = Integer.parseInt(args[++i]);
                case "--threads" -> threads = args[++i];
                case "--parts" -> parts = args[++i].toUpperCase();
                case "--selftest" -> shot = args[++i];
                case "--show" -> show = args[++i];
                default -> { System.err.println("Unknown option: " + args[i]); return; }
            }
        }
        int[] counts = Arrays.stream(threads.split("[,\\s]+")).filter(s -> !s.isBlank()).mapToInt(Integer::parseInt).sorted().distinct().toArray();

        if (cli) {
            Benchmark b = new Benchmark(Dataset.open(Path.of(data)), new Benchmark.Listener() {
                @Override public void log(String line) { System.out.println(line); }
                @Override public void progress(int done, int total, String what) { }
                @Override public void changed() { }
            });
            b.run(parts, reps, counts);
            System.out.println("Exported to " + Exporter.export(b, Path.of("results")).toAbsolutePath());
            return;
        }

        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
        MainFrame[] frame = new MainFrame[1];
        Path dataDir = Path.of(data);
        SwingUtilities.invokeAndWait(() -> { frame[0] = new MainFrame(dataDir); frame[0].setVisible(true); });

        if (shot != null) {          // developer check: run everything once, save screenshots, exit
            if (show != null) frame[0].loadResults(Path.of(show)); else frame[0].runBlocking(parts, reps, counts);
            Thread.sleep(800);
            for (String view : new String[]{"Dashboard", "Charts", "Results", "Method & System", "Log"}) {
                SwingUtilities.invokeAndWait(() -> frame[0].show(view));
                Thread.sleep(300);
                frame[0].snapshot(Path.of(shot + "_" + view.split(" ")[0] + ".png"));
            }
            if (show == null) frame[0].exportResults(false);
            System.exit(0);
        } else if (show != null) {
            Path dir = Path.of(show);
            new Thread(() -> frame[0].loadResults(dir)).start();
        }
    }
}
