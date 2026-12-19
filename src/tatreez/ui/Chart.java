package tatreez.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A small line/bar chart drawn with Java2D, so the program needs no external library. */
public final class Chart extends Theme.Card {
    public enum Kind { LINE, BAR }
    public enum Mark { NONE, LOWEST, HIGHEST }
    public record Series(String name, Color color, double[] y, double[] err) {}

    private final String title, xLabel, yLabel;
    private final Kind kind;
    private final Mark mark;
    private String[] x = {};
    private List<Series> series = new ArrayList<>();

    public Chart(String title, String xLabel, String yLabel, Kind kind, Mark mark) {
        this.title = title; this.xLabel = xLabel; this.yLabel = yLabel; this.kind = kind; this.mark = mark;
    }

    public void set(String[] x, List<Series> series) { this.x = x; this.series = series; repaint(); }

    public BufferedImage toImage(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        draw(Theme.smooth(g), w, h);
        g.dispose();
        return img;
    }

    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        draw(Theme.smooth(g.create()), getWidth(), getHeight());
    }

    private void draw(Graphics2D g, int w, int h) {
        g.setFont(Theme.font(Font.BOLD, 14f));
        g.setColor(Theme.INK);
        g.drawString(title, 18, 26);

        boolean any = false;
        double top = 0;
        for (Series s : series)
            for (int i = 0; i < s.y().length; i++)
                if (!Double.isNaN(s.y()[i])) { any = true; top = Math.max(top, s.y()[i] + (s.err() == null ? 0 : s.err()[i])); }
        if (!any) {
            g.setFont(Theme.font(Font.PLAIN, 13f));
            g.setColor(Theme.MUTED);
            String msg = "No data yet. Run the experiment to see this chart.";
            g.drawString(msg, (w - g.getFontMetrics().stringWidth(msg)) / 2, h / 2);
            return;
        }

        // legend, on its own line under the title
        g.setFont(Theme.font(Font.PLAIN, 12f));
        FontMetrics fm = g.getFontMetrics();
        int lx = 18;
        for (Series s : series) {
            g.setColor(s.color());
            g.fillRoundRect(lx, 37, 11, 11, 4, 4);
            g.setColor(Theme.MUTED);
            g.drawString(s.name(), lx + 16, 47);
            lx += 16 + fm.stringWidth(s.name()) + 18;
        }

        int left = 62, right = 22, topPad = 72, bottom = 50;
        int pw = w - left - right, ph = h - topPad - bottom;
        double step = niceStep(top * 1.12 / 5);
        double yMax = step * Math.ceil(top * 1.12 / step);

        g.setStroke(new BasicStroke(1f));
        for (double v = 0; v <= yMax + step / 2; v += step) {
            int y = topPad + ph - (int) Math.round(v / yMax * ph);
            g.setColor(Theme.LINE);
            g.drawLine(left, y, left + pw, y);
            g.setColor(Theme.MUTED);
            String t = step >= 1 ? String.format(Locale.US, "%.0f", v) : String.format(Locale.US, "%.1f", v);
            g.drawString(t, left - 8 - fm.stringWidth(t), y + 4);
        }
        g.setColor(Theme.MUTED);
        g.drawString(xLabel, left + (pw - fm.stringWidth(xLabel)) / 2, h - 12);
        Graphics2D gr = (Graphics2D) g.create();
        gr.rotate(-Math.PI / 2);
        gr.drawString(yLabel, -(topPad + (ph + fm.stringWidth(yLabel)) / 2), 16);
        gr.dispose();

        double slot = (double) pw / x.length;
        g.setColor(Theme.INK);
        for (int i = 0; i < x.length; i++) {
            int cx = left + (int) (slot * (i + 0.5));
            g.drawString(x[i], cx - fm.stringWidth(x[i]) / 2, topPad + ph + 18);
        }

        for (int si = 0; si < series.size(); si++) {
            Series s = series.get(si);
            int best = -1;
            for (int i = 0; i < s.y().length; i++) {
                if (Double.isNaN(s.y()[i]) || mark == Mark.NONE) continue;
                if (best < 0 || (mark == Mark.LOWEST ? s.y()[i] < s.y()[best] : s.y()[i] > s.y()[best])) best = i;
            }
            if (kind == Kind.BAR) {
                double bw = Math.min(64, slot * 0.72 / series.size());
                for (int i = 0; i < s.y().length; i++) {
                    if (Double.isNaN(s.y()[i])) continue;
                    double cx = left + slot * (i + 0.5) + (si - (series.size() - 1) / 2.0) * (bw + 4);
                    int bh = (int) Math.round(s.y()[i] / yMax * ph);
                    g.setColor(s.color());
                    g.fillRoundRect((int) (cx - bw / 2), topPad + ph - bh, (int) bw, bh, 6, 6);
                    g.fillRect((int) (cx - bw / 2), topPad + ph - Math.min(bh, 4), (int) bw, Math.min(bh, 4));
                    errorBar(g, s, i, cx, topPad, ph, yMax);
                    valueLabel(g, s.y()[i], cx, topPad + ph - bh - (s.err() == null ? 0 : (int) (s.err()[i] / yMax * ph)) - 6, Theme.INK);
                }
            } else {
                Path2D path = new Path2D.Double();
                boolean started = false;
                for (int i = 0; i < s.y().length; i++) {
                    if (Double.isNaN(s.y()[i])) continue;
                    double cx = left + slot * (i + 0.5), cy = topPad + ph - s.y()[i] / yMax * ph;
                    if (started) path.lineTo(cx, cy); else { path.moveTo(cx, cy); started = true; }
                }
                g.setColor(s.color());
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(path);
                for (int i = 0; i < s.y().length; i++) {
                    if (Double.isNaN(s.y()[i])) continue;
                    double cx = left + slot * (i + 0.5), cy = topPad + ph - s.y()[i] / yMax * ph;
                    g.setStroke(new BasicStroke(1.2f));
                    errorBar(g, s, i, cx, topPad, ph, yMax);
                    g.setColor(Color.WHITE);
                    g.fill(new Ellipse2D.Double(cx - 4.5, cy - 4.5, 9, 9));
                    g.setColor(s.color());
                    g.setStroke(new BasicStroke(2.2f));
                    g.draw(new Ellipse2D.Double(cx - 4.5, cy - 4.5, 9, 9));
                    if (i == best) {
                        g.setColor(Theme.GOLD);
                        g.setStroke(new BasicStroke(2f));
                        g.draw(new Ellipse2D.Double(cx - 9, cy - 9, 18, 18));
                        valueLabel(g, s.y()[i], cx, (int) cy - 14, s.color());
                    }
                }
            }
        }
        g.dispose();
    }

    private static void errorBar(Graphics2D g, Series s, int i, double cx, int topPad, int ph, double yMax) {
        if (s.err() == null || s.err()[i] <= 0) return;
        double hi = topPad + ph - (s.y()[i] + s.err()[i]) / yMax * ph, lo = topPad + ph - Math.max(0, s.y()[i] - s.err()[i]) / yMax * ph;
        g.setColor(Theme.INK);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Line2D.Double(cx, hi, cx, lo));
        g.draw(new Line2D.Double(cx - 4, hi, cx + 4, hi));
        g.draw(new Line2D.Double(cx - 4, lo, cx + 4, lo));
    }

    private static void valueLabel(Graphics2D g, double v, double cx, int y, Color c) {
        g.setFont(Theme.font(Font.BOLD, 12f));
        String t = String.format(Locale.US, "%.2f", v);
        g.setColor(c);
        g.drawString(t, (int) cx - g.getFontMetrics().stringWidth(t) / 2, Math.max(66, y));
        g.setFont(Theme.font(Font.PLAIN, 12f));
    }

    private static double niceStep(double raw) {
        double p = Math.pow(10, Math.floor(Math.log10(raw))), f = raw / p;
        return (f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10) * p;
    }
}
