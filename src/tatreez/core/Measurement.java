package tatreez.core;

import tatreez.core.Model.Strategy;
import tatreez.core.Model.Task;

/** The repeated timings of one configuration (for example: Part D, SHA-256, 8 threads). */
public record Measurement(String part, Task task, Strategy strategy, int threads, int blocks,
                          double[] seconds, boolean verified) {

    public double mean() {
        double s = 0;
        for (double v : seconds) s += v;
        return s / seconds.length;
    }

    /** Sample standard deviation. */
    public double std() {
        if (seconds.length < 2) return 0;
        double m = mean(), s = 0;
        for (double v : seconds) s += (v - m) * (v - m);
        return Math.sqrt(s / (seconds.length - 1));
    }

    public double min() { double m = seconds[0]; for (double v : seconds) m = Math.min(m, v); return m; }
    public double max() { double m = seconds[0]; for (double v : seconds) m = Math.max(m, v); return m; }

    /** Half-width of the 95% confidence interval of the mean (Student's t). */
    public double ci95() {
        int n = seconds.length;
        if (n < 2) return 0;
        double[] t = {12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228, 2.201, 2.179, 2.160,
                      2.145, 2.131, 2.120, 2.110, 2.101, 2.093, 2.086, 2.080, 2.074, 2.069, 2.064, 2.060, 2.056,
                      2.052, 2.048, 2.045};
        double tv = n - 2 < t.length ? t[n - 2] : 1.96;
        return tv * std() / Math.sqrt(n);
    }

    /** Coefficient of variation in percent: how much the runs differ from each other. */
    public double cv() { return mean() == 0 ? 0 : 100 * std() / mean(); }

    public String label() {
        return switch (strategy) {
            case SEQUENTIAL -> "Sequential";
            case THREAD_PER_FILE -> "Thread per file (" + threads + ")";
            case POOL -> "Pool of " + threads;
        };
    }
}
