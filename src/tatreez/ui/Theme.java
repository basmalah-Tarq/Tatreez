package tatreez.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Colours, fonts and small widgets. The palette comes from Palestinian tatreez: red thread on dark cloth. */
public final class Theme {
    private Theme() {}

    public static final Color RED = new Color(0xA6, 0x1E, 0x2B), RED_DARK = new Color(0x7C, 0x14, 0x20),
            CLOTH = new Color(0x1F, 0x1B, 0x1C), CREAM = new Color(0xF7, 0xF1, 0xE5), PAPER = new Color(0xFF, 0xFD, 0xF8),
            OLIVE = new Color(0x6B, 0x7A, 0x3A), GOLD = new Color(0xC8, 0x9B, 0x3C), INK = new Color(0x2A, 0x25, 0x26),
            MUTED = new Color(0x7A, 0x70, 0x6B), LINE = new Color(0xE4, 0xDA, 0xCB);

    public static Font font(int style, float size) { return new Font("Segoe UI", style, 12).deriveFont(size); }

    public static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g2;
    }

    public static JLabel label(String text, int style, float size, Color color) {
        JLabel l = new JLabel(text) {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
        };
        l.setAlignmentX(0f);
        l.setFont(font(style, size));
        l.setForeground(color);
        return l;
    }

    // ---- the tatreez motif: a cross-stitch diamond, one character per stitch ----
    private static final String[] MOTIF = {
        ".....X.....", "....X.X....", "...X.X.X...", "..X.XOX.X..", ".X.XO.OX.X.", "X.XO.G.OX.X",
        ".X.XO.OX.X.", "..X.XOX.X..", "...X.X.X...", "....X.X....", ".....X....." };

    /** Paints the motif repeated along a horizontal band. */
    public static void paintBand(Graphics2D g, int x, int y, int width, int stitch) {
        int w = MOTIF.length * stitch + stitch;
        for (int at = x; at < x + width; at += w) paintMotif(g, at, y, stitch);
    }

    public static void paintMotif(Graphics2D g, int x, int y, int stitch) {
        for (int r = 0; r < MOTIF.length; r++)
            for (int c = 0; c < MOTIF[r].length(); c++) {
                char ch = MOTIF[r].charAt(c);
                if (ch == '.') continue;
                g.setColor(ch == 'X' ? RED : ch == 'O' ? OLIVE : GOLD);
                g.fillRect(x + c * stitch, y + r * stitch, stitch, stitch);
            }
    }

    public static BufferedImage icon(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(CLOTH);
        g.fillRect(0, 0, size, size);
        int stitch = Math.max(1, size / 13);
        int off = (size - 11 * stitch) / 2;
        paintMotif(g, off, off, stitch);
        g.dispose();
        return img;
    }

    /** A flat rounded button. */
    public static JButton button(String text, Color fill, Color textColor) {
        JButton b = new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = smooth(g.create());
                Color c = fill;
                if (!isEnabled()) c = new Color(0xD8, 0xD0, 0xC4);
                else if (getModel().isPressed()) c = c.darker();
                else if (getModel().isRollover()) c = blend(c, Color.WHITE, 0.12f);
                g2.setColor(c);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        b.setFont(font(Font.BOLD, 13f));
        b.setForeground(textColor);
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));
        return b;
    }

    public static Color blend(Color a, Color b, float t) {
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t), (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    /** A white rounded panel with a thin border. */
    public static class Card extends JPanel {
        public Card() { setOpaque(false); setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16)); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g.create());
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
            g2.setColor(LINE);
            g2.setStroke(new BasicStroke(1f));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
            g2.dispose();
        }
    }

    /** A card showing one headline number. */
    public static final class Stat extends Card {
        private final JLabel value = label("-", Font.BOLD, 24f, INK), note = label(" ", Font.PLAIN, 12f, MUTED);
        public Stat(String title, Color accent) {
            setLayout(new javax.swing.BoxLayout(this, javax.swing.BoxLayout.Y_AXIS));
            add(label(title.toUpperCase(), Font.BOLD, 11f, accent));
            add(javax.swing.Box.createVerticalStrut(6));
            add(value);
            add(javax.swing.Box.createVerticalStrut(2));
            add(note);
            setPreferredSize(new Dimension(180, 96));
        }
        public void set(String v, String n) { value.setText(v); note.setText(n); }
    }
}
