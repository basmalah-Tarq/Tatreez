package tatreez.core;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** The machine the experiments ran on. Recorded with every export so results can be reproduced. */
public final class SystemInfo {
    private SystemInfo() {}

    public static Map<String, String> collect() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("CPU", cpuName());
        m.put("Logical processors", String.valueOf(Runtime.getRuntime().availableProcessors()));
        m.put("RAM", ram());
        m.put("Operating system", System.getProperty("os.name") + " " + System.getProperty("os.version") + " (" + System.getProperty("os.arch") + ")");
        m.put("Java", System.getProperty("java.vendor") + " " + System.getProperty("java.version"));
        m.put("JVM max heap", String.format(Locale.US, "%.0f MB", Runtime.getRuntime().maxMemory() / 1048576.0));
        return m;
    }

    private static String ram() {
        try {
            var os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
            return String.format(Locale.US, "%.1f GB", os.getTotalMemorySize() / 1073741824.0);
        } catch (Throwable t) { return "unknown"; }
    }

    private static String cpuName() {
        if (System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win")) {
            try {
                Process p = new ProcessBuilder("reg", "query", "HKLM\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0", "/v", "ProcessorNameString")
                        .redirectErrorStream(true).start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    for (String line; (line = r.readLine()) != null; ) {
                        int i = line.indexOf("REG_SZ");
                        if (i >= 0) return line.substring(i + 6).trim();
                    }
                }
            } catch (Exception ignored) { }
        }
        String env = System.getenv("PROCESSOR_IDENTIFIER");
        return env != null ? env : System.getProperty("os.arch");
    }
}
