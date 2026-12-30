package civitas.ui;

import civitas.model.EventTrigger;
import javax.swing.*;
import java.awt.*;

import static civitas.ui.Theme.*;

final class TriggerDialog extends JDialog {
    TriggerDialog(Window owner, EventTrigger trigger) {
        super(owner, "触发依据", ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JPanel page = panel(new BorderLayout(0, 16), BG);
        page.setBorder(BorderFactory.createEmptyBorder(22, 24, 20, 24));
        JPanel top = panel(new GridLayout(0, 1, 0, 8), BG);
        String type = switch (trigger.kind()) {
            case CHAIN -> "连锁事件";
            case TIMED -> "定时事件";
            case WEIGHTED -> "加权抽取";
        };
        top.add(label("第 " + trigger.quarter() + " 季度    /    " + type, 15, ACCENT));
        top.add(label(trigger.title(), 24, TEXT));
        top.add(label(trigger.reason(), 14, MUTED));
        if (trigger.kind() == EventTrigger.Kind.WEIGHTED) {
            top.add(label("总权重 " + trigger.totalWeight() + "    抽签数 " + trigger.draw()
                    + "    概率 = 单项权重 ÷ 总权重", 15, TEXT));
            page.add(candidates(trigger));
        }
        page.add(top, BorderLayout.NORTH);
        JButton close = button("关闭", false);
        close.addActionListener(event -> dispose());
        page.add(close, BorderLayout.SOUTH);
        setContentPane(page);
        getRootPane().setDefaultButton(close);
        pack();
        setLocationRelativeTo(owner);
    }

    private JScrollPane candidates(EventTrigger trigger) {
        JPanel list = panel(new GridLayout(0, 1, 0, 2), BG);
        int selectedRow = 0;
        for (var item : trigger.candidates()) {
            boolean selected = item.contains(trigger.draw());
            if (selected) {
                selectedRow = list.getComponentCount();
            }
            String title = selected ? "✓ " + item.title() : item.title();
            list.add(row(selected, title, item.condition(), Integer.toString(item.weight()),
                    number(100.0 * item.weight() / trigger.totalWeight()) + "%",
                    item.first() + "–" + item.last()));
        }
        JScrollPane scroll = new JScrollPane(list);
        scroll.setColumnHeaderView(row(false, "候选项", "入选条件", "权重", "概率", "抽签区间"));
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(32);
        scroll.setPreferredSize(new Dimension(810, Math.min(360, list.getPreferredSize().height + 35)));
        int index = selectedRow;
        SwingUtilities.invokeLater(() -> list.scrollRectToVisible(list.getComponent(index).getBounds()));
        return scroll;
    }

    private JPanel row(boolean selected, String... columns) {
        JPanel row = panel(new GridBagLayout(), selected ? new Color(0x1F4145) : PANEL);
        int[] widths = {188, 310, 70, 95, 105};
        for (int i = 0; i < columns.length; i++) {
            JLabel cell = label(columns[i], 14, selected ? ACCENT : i == 1 ? MUTED : TEXT);
            cell.setPreferredSize(new Dimension(widths[i], 35));
            cell.setHorizontalAlignment(i < 2 ? SwingConstants.LEFT : SwingConstants.RIGHT);
            row.add(cell);
        }
        return row;
    }
}
