package civitas.ui;

import javax.swing.*;
import java.awt.*;

final class Theme {
    static final Color BG = new Color(0x101A25);
    static final Color PANEL = new Color(0x1B2A38);
    static final Color TEXT = new Color(0xE7F1FA);
    static final Color MUTED = new Color(0x9EB5C8);
    static final Color ACCENT = new Color(0x76E0C8);
    static final Color AMBER = new Color(0xF5C78F);

    static JLabel label(String text, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, size));
        label.setForeground(color);
        return label;
    }

    static JPanel panel(LayoutManager layout, Color color) {
        JPanel panel = new JPanel(layout);
        panel.setBackground(color);
        return panel;
    }

    static JButton button(String text, boolean primary) {
        JButton button = new JButton(text);
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        button.setBackground(primary ? ACCENT : PANEL);
        button.setForeground(primary ? BG : TEXT);
        button.setOpaque(true);
        button.setBorder(BorderFactory.createEmptyBorder(12, 22, 12, 22));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    static String number(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }
}
