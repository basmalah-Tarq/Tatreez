package tatreez.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import tatreez.core.Benchmark;
import tatreez.core.Dataset;
import tatreez.core.Exporter;
import tatreez.core.Measurement;
import tatreez.core.Model.Strategy;
import tatreez.core.Model.Task;
import tatreez.core.SystemInfo;

/** The application window. All measuring happens on a background thread; this class only shows it. */
public final class MainFrame extends JFrame implements Benchmark.Listener {

    public static final String DEFAULT_THREADS = "1, 2, 3, 4, 6, 8, 12, 16, 32, 64";
    private static final String[] VIEWS = {"Dashboard", "Charts", "Results", "Method & System", "Log"};

    private Benchmark bench;
    private volatile boolean running;

    private final JLabel folderLabel = Theme.label(" ", Font.PLAIN, 12f, Theme.INK), folderInfo = Theme.label(" ", Font.PLAIN, 12f, Theme.MUTED);
    private final JSpinner reps = new JSpinner(new SpinnerNumberModel(10, 1, 30, 1));
    private final JTextField threads = new JTextField(DEFAULT_THREADS);
    private final List<JButton> runButtons = new ArrayList<>();
    private final JButton stop = Theme.button("Stop", Theme.CLOTH, Color.WHITE), export = Theme.button("Export results", Theme.OLIVE, Color.WHITE);

    private final Theme.Stat sData = new Theme.Stat("Dataset", Theme.OLIVE), sA = new Theme.Stat("A  Sequential", Theme.RED),
            sB = new Theme.Stat("B  Thread per file", Theme.RED), sC = new Theme.Stat("C  SHA-256", Theme.RED),
            sD = new Theme.Stat("D  Best pool size", Theme.RED);
    private final Chart[] bars = new Chart[2], speed = new Chart[2];
    private final Chart time = new Chart("Part D: execution time by thread count", "Threads in the pool", "Seconds", Chart.Kind.LINE, Chart.Mark.LOWEST),
            eff = new Chart("Part D: efficiency (speedup / threads)", "Threads in the pool", "Percent", Chart.Kind.LINE, Chart.Mark.NONE);

    private final DefaultTableModel table = new DefaultTableModel(new String[]{"Part", "Task", "Strategy", "Threads", "Runs", "Mean (s)",
            "Std (s)", "Min (s)", "Max (s)", "Speedup", "Efficiency", "Check"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTextArea log = new JTextArea();
    private final JLabel status = Theme.label("Ready.", Font.PLAIN, 12.5f, Theme.INK);
    private final Progress progress = new Progress();
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private final Map<String, JButton> nav = new LinkedHashMap<>();

    public MainFrame(Path dataDir) {
        super("Tatreez - Multithreaded File Processing Benchmark");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setIconImages(List.of(Theme.icon(16), Theme.icon(32), Theme.icon(64)));
        for (int i = 0; i < 2; i++) {
            bars[i] = new Chart("Parts A, B, C: sequential vs one thread per file", "", "Seconds", Chart.Kind.BAR, Chart.Mark.NONE);
            speed[i] = new Chart("Part D: speedup over the sequential baseline", "Threads in the pool", "Speedup (x)", Chart.Kind.LINE, Chart.Mark.HIGHEST);
        }
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.CREAM);
        root.add(new Header(), BorderLayout.NORTH);
        root.add(controls(), BorderLayout.WEST);
        root.add(main(), BorderLayout.CENTER);
        root.add(footer(), BorderLayout.SOUTH);
        setContentPane(root);
        setSize(1280, 800);
        setMinimumSize(new Dimension(1080, 680));
        setLocationRelativeTo(null);
        show("Dashboard");
        open(dataDir);
    }

    // ---------------------------------------------------------------- layout

    private JComponent controls() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(Theme.PAPER);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.LINE),
                BorderFactory.createEmptyBorder(18, 18, 18, 18)));
        p.setPreferredSize(new Dimension(268, 10));

        section(p, "Dataset");
        row(p, folderLabel);
        row(p, folderInfo);
        JButton choose = Theme.button("Choose folder...", Theme.CREAM, Theme.INK);
        choose.addActionListener(e -> chooseFolder());
        runButtons.add(choose);
        row(p, choose);

        section(p, "Settings");
        row(p, Theme.label("Repetitions per configuration", Font.PLAIN, 12f, Theme.MUTED));
        reps.setFont(Theme.font(Font.PLAIN, 13f));
        row(p, reps);
        p.add(Box.createVerticalStrut(6));
        row(p, Theme.label("Thread counts for Part D", Font.PLAIN, 12f, Theme.MUTED));
        threads.setFont(Theme.font(Font.PLAIN, 13f));
        row(p, threads);

        section(p, "Experiments");
        String[][] parts = {{"A", "A   Sequential baseline"}, {"B", "B   One thread per file"}, {"C", "C   SHA-256 (CPU work)"}, {"D", "D   Thread scalability"}};
        for (String[] part : parts) {
            JButton b = Theme.button(part[1], Theme.CREAM, Theme.INK);
            b.setHorizontalAlignment(SwingConstants.LEFT);
            b.addActionListener(e -> start(part[0]));
            runButtons.add(b);
            row(p, b);
            p.add(Box.createVerticalStrut(5));
        }
        p.add(Box.createVerticalStrut(4));
        JButton all = Theme.button("Run all parts", Theme.RED, Color.WHITE);
        all.addActionListener(e -> start("ABCD"));
        runButtons.add(all);
        row(p, all);
        p.add(Box.createVerticalStrut(5));
        stop.setEnabled(false);
        stop.addActionListener(e -> { if (bench != null) bench.cancel(); status.setText("Stopping after the current run..."); });
        row(p, stop);
        p.add(Box.createVerticalGlue());
        export.addActionListener(e -> exportResults(true));
        row(p, export);
        return p;
    }

    private static void section(JPanel p, String title) {
        if (p.getComponentCount() > 0) p.add(Box.createVerticalStrut(18));
        row(p, Theme.label(title.toUpperCase(), Font.BOLD, 11f, Theme.RED));
        p.add(Box.createVerticalStrut(6));
    }

    private static void row(JPanel p, JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
        p.add(c);
    }

    private JComponent main() {
        JPanel navBar = new JPanel();
        navBar.setLayout(new BoxLayout(navBar, BoxLayout.X_AXIS));
        navBar.setOpaque(false);
        navBar.setBorder(BorderFactory.createEmptyBorder(14, 18, 0, 18));
        for (String v : VIEWS) {
            JButton b = Theme.button(v, Theme.CREAM, Theme.MUTED);
            b.addActionListener(e -> show(v));
            nav.put(v, b);
            navBar.add(b);
            navBar.add(Box.createHorizontalStrut(4));
        }

        JPanel stats = new JPanel(new GridLayout(1, 5, 12, 0));
        stats.setOpaque(false);
        for (Theme.Stat s : new Theme.Stat[]{sData, sA, sB, sC, sD}) stats.add(s);
        JPanel dashCharts = grid(1, 2, bars[0], speed[0]);
        JPanel dash = new JPanel(new BorderLayout(0, 12));
        dash.add(stats, BorderLayout.NORTH);
        dash.add(dashCharts, BorderLayout.CENTER);

        JTable t = new JTable(table);
        t.setFont(Theme.font(Font.PLAIN, 13f));
        t.setRowHeight(30);
        t.setShowVerticalLines(false);
        t.setGridColor(Theme.LINE);
        t.setFillsViewportHeight(true);
        t.getTableHeader().setFont(Theme.font(Font.BOLD, 12f));
        t.getTableHeader().setReorderingAllowed(false);
        t.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable tb, Object v, boolean sel, boolean foc, int r, int c) {
                super.getTableCellRendererComponent(tb, v, false, false, r, c);
                setBackground(r % 2 == 0 ? Color.WHITE : Theme.PAPER);
                setForeground("MISMATCH".equals(v) ? Theme.RED : Theme.INK);
                setHorizontalAlignment(c >= 3 ? RIGHT : LEFT);
                setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
                return this;
            }
        });
        JScrollPane tablePane = new JScrollPane(t);
        tablePane.setBorder(BorderFactory.createLineBorder(Theme.LINE));

        log.setEditable(false);
        log.setFont(new Font("Consolas", Font.PLAIN, 13));
        log.setBackground(Theme.CLOTH);
        log.setForeground(Theme.CREAM);
        log.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        JScrollPane logPane = new JScrollPane(log);
        logPane.setBorder(BorderFactory.createLineBorder(Theme.CLOTH));

        JTextArea method = new JTextArea(methodText());
        method.setEditable(false);
        method.setLineWrap(true);
        method.setWrapStyleWord(true);
        method.setFont(Theme.font(Font.PLAIN, 13.5f));
        method.setForeground(Theme.INK);
        method.setBackground(Color.WHITE);
        method.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        JScrollPane methodPane = new JScrollPane(method);
        methodPane.setBorder(BorderFactory.createLineBorder(Theme.LINE));

        center.setOpaque(false);
        center.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        for (JComponent c : new JComponent[]{dash, tablePane, logPane, methodPane}) c.setOpaque(c != dash ? c.isOpaque() : false);
        center.add(dash, VIEWS[0]);
        center.add(grid(2, 2, bars[1], time, speed[1], eff), VIEWS[1]);
        center.add(tablePane, VIEWS[2]);
        center.add(methodPane, VIEWS[3]);
        center.add(logPane, VIEWS[4]);

        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.add(navBar, BorderLayout.NORTH);
        p.add(center, BorderLayout.CENTER);
        return p;
    }

    private static JPanel grid(int rows, int cols, JComponent... items) {
        JPanel p = new JPanel(new GridLayout(rows, cols, 12, 12));
        p.setOpaque(false);
        for (JComponent c : items) p.add(c);
        return p;
    }

    private JComponent footer() {
        JPanel p = new JPanel(new BorderLayout(14, 0));
        p.setBackground(Theme.PAPER);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.LINE),
                BorderFactory.createEmptyBorder(9, 18, 9, 18)));
        progress.setPreferredSize(new Dimension(300, 10));
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        bar.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 0));
        bar.add(progress);
        p.add(status, BorderLayout.CENTER);
        p.add(bar, BorderLayout.EAST);
        return p;
    }

    private String methodText() {
        StringBuilder s = new StringBuilder("THIS MACHINE\n");
        SystemInfo.collect().forEach((k, v) -> s.append(String.format("   %-22s %s%n", k + ":", v)));
        s.append("""

            WHAT EACH PART MEASURES
               Part A   All files are processed one after another, without threads. This is the baseline.
               Part B   One thread is created for every file. Speedup = time of Part A / time of Part B.
               Part C   The same two runs, but the work is SHA-256 hashing, which loads the CPU instead of the disk.
               Part D   A fixed pool of N threads. Every file is cut into 8 MB blocks and each block is one job,
                        so even 64 threads all have work. N is changed to find the best value.

            HOW THE COMPARISON IS KEPT FAIR
               1. Every experiment uses the same files on the same machine.
               2. A warm-up pass reads all files first. After it, every timed run reads from the operating-system
                  file cache, so no experiment pays for the disk while another does not.
               3. Each configuration is repeated (10 times by default). The mean, standard deviation, minimum and
                  maximum are reported.
               4. Time is measured with System.nanoTime and includes creating and joining the threads.
               5. Every run is checked: the line, word and character totals must equal the reference totals.
               6. Close other programs before measuring.

            THE NAME
               Tatreez is Palestinian embroidery: many threads work together to form one pattern.
            """);
        return s.toString();
    }

    // ---------------------------------------------------------------- actions

    public void show(String view) {
        cards.show(center, view);
        nav.forEach((k, b) -> b.setForeground(k.equals(view) ? Theme.RED : Theme.MUTED));
    }

    private void chooseFolder() {
        JFileChooser fc = new JFileChooser(bench == null ? Path.of(".").toFile() : bench.data.folder.toFile());
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fc.setDialogTitle("Choose the folder that holds the text files");
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) open(fc.getSelectedFile().toPath());
    }

    private void open(Path dir) {
        try {
            Dataset d = Dataset.open(dir);
            bench = new Benchmark(d, this);
            String name = dir.toAbsolutePath().normalize().toString();
            folderLabel.setText(name.length() > 34 ? "..." + name.substring(name.length() - 32) : name);
            folderLabel.setToolTipText(name);
            folderInfo.setText(String.format(Locale.US, "%d files, %.1f MB", d.files.size(), d.bytes / 1048576.0));
            log("Dataset folder: " + name);
            if (d.files.isEmpty()) log("No text files found in this folder.");
        } catch (Exception e) {
            bench = null;
            folderLabel.setText("No dataset");
            folderInfo.setText("Choose a folder with text files");
            log("Cannot open the dataset folder: " + e.getMessage());
        }
        refresh();
    }

    private int[] threadCounts() {
        TreeSet<Integer> set = new TreeSet<>();
        for (String s : threads.getText().split("[,;\\s]+")) {
            if (s.isBlank()) continue;
            int n = Integer.parseInt(s.trim());
            if (n < 1 || n > 512) throw new NumberFormatException();
            set.add(n);
        }
        if (set.isEmpty()) throw new NumberFormatException();
        return set.stream().mapToInt(Integer::intValue).toArray();
    }

    private void start(String parts) {
        if (running) return;
        if (bench == null || bench.data.files.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Choose a dataset folder that contains text files first.", "Tatreez", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int[] counts;
        try { counts = threadCounts(); }
        catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Thread counts must be whole numbers from 1 to 512, separated by commas.", "Tatreez", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int n = (Integer) reps.getValue();
        setRunning(true);
        Thread t = new Thread(() -> {
            runBlocking(parts, n, counts);
            if (parts.length() == 4) SwingUtilities.invokeLater(() -> {      // a full run saves itself
                Path dir = exportResults(false);
                if (dir != null) {
                    status.setText("Finished. Results saved in " + dir);
                    JOptionPane.showMessageDialog(this, "All experiments finished.\nResults were saved in:\n" + dir.toAbsolutePath(),
                            "Tatreez - Done", JOptionPane.INFORMATION_MESSAGE);
                }
            });
        }, "benchmark");
        t.setDaemon(true);
        t.start();
    }

    /** Runs the parts on the calling thread (which must not be the event thread). */
    public void runBlocking(String parts, int n, int[] counts) {
        SwingUtilities.invokeLater(() -> setRunning(true));
        try { bench.run(parts, n, counts); }
        catch (Exception e) { log("ERROR: " + e); }
        finally { SwingUtilities.invokeLater(() -> setRunning(false)); }
    }

    private void setRunning(boolean on) {
        running = on;
        for (JButton b : runButtons) b.setEnabled(!on);
        reps.setEnabled(!on);
        threads.setEnabled(!on);
        export.setEnabled(!on);
        stop.setEnabled(on);
        if (!on) refresh();
    }

    public Path exportResults(boolean dialog) {
        if (bench == null || bench.all().isEmpty()) {
            if (dialog) JOptionPane.showMessageDialog(this, "There are no results yet. Run an experiment first.", "Tatreez", JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        try {
            Path dir = Exporter.export(bench, Path.of("results"));
            ImageIO.write(bars[1].toImage(1200, 640), "png", dir.resolve("chart_parts_ABC.png").toFile());
            ImageIO.write(time.toImage(1200, 640), "png", dir.resolve("chart_D_time.png").toFile());
            ImageIO.write(speed[1].toImage(1200, 640), "png", dir.resolve("chart_D_speedup.png").toFile());
            ImageIO.write(eff.toImage(1200, 640), "png", dir.resolve("chart_D_efficiency.png").toFile());
            Files.writeString(dir.resolve("log.txt"), log.getText());
            log("Exported to " + dir.toAbsolutePath());
            if (dialog) JOptionPane.showMessageDialog(this, "Saved tables and charts to:\n" + dir.toAbsolutePath(), "Tatreez", JOptionPane.INFORMATION_MESSAGE);
            return dir;
        } catch (Exception e) {
            log("Export failed: " + e);
            if (dialog) JOptionPane.showMessageDialog(this, "Export failed: " + e.getMessage(), "Tatreez", JOptionPane.ERROR_MESSAGE);
            return null;
        }
    }

    /** Shows the results of an earlier export instead of measuring again. */
    public void loadResults(Path exportDir) {
        try { bench.load(exportDir); } catch (Exception e) { log("Cannot load results: " + e); }
    }

    public void snapshot(Path file) throws Exception {
        BufferedImage img = new BufferedImage(getContentPane().getWidth(), getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(() -> { Graphics g = img.getGraphics(); getContentPane().paint(g); g.dispose(); });
        ImageIO.write(img, "png", file.toFile());
    }

    // ---------------------------------------------------------------- Benchmark.Listener (called off the event thread)

    @Override public void log(String line) {
        SwingUtilities.invokeLater(() -> { log.append(line + "\n"); log.setCaretPosition(log.getDocument().getLength()); });
    }

    @Override public void progress(int done, int total, String what) {
        SwingUtilities.invokeLater(() -> { progress.set(total == 0 ? 0 : (double) done / total); status.setText(what); });
    }

    @Override public void changed() { SwingUtilities.invokeLater(this::refresh); }

    // ---------------------------------------------------------------- showing the results

    private void refresh() {
        table.setRowCount(0);
        if (bench == null) return;
        Dataset d = bench.data;
        sData.set(String.format(Locale.US, "%.0f MB", d.bytes / 1048576.0), d.totals == null ? d.files.size() + " files"
                : String.format(Locale.US, "%.1fM lines, %.0fM words", d.totals.lines() / 1e6, d.totals.words() / 1e6));

        Measurement a = bench.find(Task.COUNT, Strategy.SEQUENTIAL, 1), b = bench.find(Task.COUNT, Strategy.THREAD_PER_FILE, 0),
                cs = bench.find(Task.SHA256, Strategy.SEQUENTIAL, 1), ct = bench.find(Task.SHA256, Strategy.THREAD_PER_FILE, 0);
        sA.set(a == null ? "-" : fmt(a.mean()) + " s", a == null ? "not run yet" : String.format(Locale.US, "std %.3f s over %d runs", a.std(), a.seconds().length));
        sB.set(b == null ? "-" : String.format(Locale.US, "%.2fx", bench.speedup(b)), b == null ? "not run yet" : fmt(b.mean()) + " s with " + b.threads() + " threads");
        sC.set(ct == null ? "-" : String.format(Locale.US, "%.2fx", bench.speedup(ct)), ct == null || cs == null ? "not run yet" : fmt(cs.mean()) + " s to " + fmt(ct.mean()) + " s");
        Measurement bestSha = bench.best(Task.SHA256), bestCount = bench.best(Task.COUNT);
        sD.set(bestSha == null ? "-" : bestSha.threads() + " threads", bestSha == null ? "not run yet"
                : String.format(Locale.US, "SHA %.2fx, count %d", bench.speedup(bestSha), bestCount.threads()));

        List<Chart.Series> barSeries = List.of(
                new Chart.Series("Sequential", Theme.CLOTH, new double[]{mean(a), mean(cs)}, new double[]{std(a), std(cs)}),
                new Chart.Series("One thread per file", Theme.RED, new double[]{mean(b), mean(ct)}, new double[]{std(b), std(ct)}));
        for (Chart c : bars) c.set(new String[]{"Count (I/O-bound)", "SHA-256 (CPU-bound)"}, barSeries);

        TreeSet<Integer> ns = new TreeSet<>();
        for (Task t : Task.values()) for (Measurement m : bench.pool(t)) ns.add(m.threads());
        String[] x = ns.stream().map(String::valueOf).toArray(String[]::new);
        List<Chart.Series> tS = new ArrayList<>(), sS = new ArrayList<>(), eS = new ArrayList<>();
        for (Task t : Task.values()) {
            double[] tv = new double[x.length], te = new double[x.length], sv = new double[x.length], ev = new double[x.length];
            int i = 0;
            for (int n : ns) {
                Measurement m = bench.find(t, Strategy.POOL, n);
                tv[i] = mean(m); te[i] = std(m);
                sv[i] = m == null ? Double.NaN : bench.speedup(m);
                ev[i] = m == null ? Double.NaN : bench.efficiency(m);
                i++;
            }
            Color c = t == Task.COUNT ? Theme.OLIVE : Theme.RED;
            String name = t == Task.COUNT ? "Count (I/O-bound)" : "SHA-256 (CPU-bound)";
            tS.add(new Chart.Series(name, c, tv, te));
            sS.add(new Chart.Series(name, c, sv, null));
            eS.add(new Chart.Series(name, c, ev, null));
        }
        time.set(x, tS);
        eff.set(x, eS);
        for (Chart c : speed) c.set(x, sS);

        for (Measurement m : bench.all())
            table.addRow(new Object[]{m.part(), m.task() == Task.COUNT ? "Count" : "SHA-256",
                    m.strategy() == Strategy.SEQUENTIAL ? "Sequential" : m.strategy() == Strategy.POOL ? "Thread pool" : "Thread per file", m.threads(), m.seconds().length, f3(m.mean()), f3(m.std()),
                    f3(m.min()), f3(m.max()), String.format(Locale.US, "%.2fx", bench.speedup(m)),
                    String.format(Locale.US, "%.0f%%", bench.efficiency(m)), m.verified() ? "OK" : "MISMATCH"});
    }

    private static double mean(Measurement m) { return m == null ? Double.NaN : m.mean(); }
    private static double std(Measurement m) { return m == null ? 0 : m.std(); }
    private static String fmt(double v) { return String.format(Locale.US, v >= 10 ? "%.1f" : "%.2f", v); }
    private static String f3(double v) { return String.format(Locale.US, "%.3f", v); }

    // ---------------------------------------------------------------- custom-painted parts

    private static final class Header extends JPanel {
        Header() { setPreferredSize(new Dimension(10, 78)); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g);
            g2.setColor(Theme.CLOTH);
            g2.fillRect(0, 0, getWidth(), getHeight());
            Theme.paintMotif(g2, 20, 12, 5);
            g2.setColor(Color.WHITE);
            g2.setFont(Theme.font(Font.BOLD, 26f));
            g2.drawString("Tatreez", 92, 38);
            g2.setColor(new Color(0xD9, 0xCF, 0xC0));
            g2.setFont(Theme.font(Font.PLAIN, 13f));
            g2.drawString("Multithreaded file processing benchmark.  Many threads, one pattern.", 93, 59);
            int band = Math.min(432, getWidth() - 620);
            if (band > 36) Theme.paintBand(g2, getWidth() - band - 16, 22, band, 3);
            g2.setColor(Theme.RED);
            g2.fillRect(0, getHeight() - 4, getWidth(), 4);
        }
    }

    private static final class Progress extends JComponent {
        private double value;
        void set(double v) { value = Math.max(0, Math.min(1, v)); repaint(); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g);
            g2.setColor(Theme.LINE);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.setColor(Theme.RED);
            int w = (int) (getWidth() * value);
            if (w > 0) g2.fillRoundRect(0, 0, Math.max(w, getHeight()), getHeight(), getHeight(), getHeight());
        }
    }
}
