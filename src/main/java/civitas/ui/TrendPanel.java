package civitas.ui;

import civitas.model.Metric;
import civitas.model.Snapshot;
import javax.swing.*;
import java.awt.*;
import java.util.List;

import static civitas.ui.Theme.*;

final class TrendPanel extends JPanel {
    private List<Snapshot> history = List.of();
    private Metric metric = Metric.ECONOMY;
    private int selected;

    TrendPanel() {
        setBackground(PANEL);
        setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
    }

    void update(List<Snapshot> history, Metric metric, int selected) {
        this.history = history;
        this.metric = metric;
        this.selected = selected;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (history.isEmpty()) {
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double min = history.stream().mapToDouble(s -> s.value(metric)).min().orElseThrow();
        double max = history.stream().mapToDouble(s -> s.value(metric)).max().orElseThrow();
        double margin = Math.max(.05, (max - min) * .1);
        min -= margin;
        max += margin;
        int left = 64;
        int right = getWidth() - 15;
        int top = 14;
        int bottom = getHeight() - 26;
        for (int i = 0; i <= 2; i++) {
            int y = top + (bottom - top) * i / 2;
            g.setColor(MUTED);
            g.drawString(number(max - (max - min) * i / 2), 0, y + 4);
            g.setColor(new Color(0x384D60));
            g.drawLine(left, y, right, y);
        }
        int lastX = left;
        int lastY = 0;
        int intervals = Math.max(1, history.size() - 1);
        g.setStroke(new BasicStroke(2f));
        for (Snapshot snapshot : history) {
            int q = snapshot.quarter();
            int x = left + (right - left) * q / intervals;
            int y = top + (int) Math.round((bottom - top) * (max - snapshot.value(metric)) / (max - min));
            g.setColor(ACCENT);
            if (q > 0) {
                g.drawLine(lastX, lastY, x, y);
            }
            int radius = q == selected ? 5 : 3;
            g.setColor(q == selected ? AMBER : ACCENT);
            g.fillOval(x - radius, y - radius, 2 * radius, 2 * radius);
            if (intervals <= 8 || q % 4 == 0) {
                g.setColor(MUTED);
                g.drawString("Q" + q, x - 9, bottom + 19);
            }
            lastX = x;
            lastY = y;
        }
        g.dispose();
    }
}
