package civitas.ui;

import civitas.engine.Simulation;
import civitas.model.Scenario;
import civitas.service.SaveService;
import civitas.service.SaveService.SaveInfo;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static civitas.ui.Theme.*;

final class SaveDialog extends JDialog {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private final SaveService saves;
    private final Consumer<Simulation> open;
    private final JTextField search = new JTextField(16);
    private final JComboBox<String> country = new JComboBox<>();
    private final JLabel status = label("", 14, MUTED);
    private final JButton load = button("读取存档", true);
    private final JButton rename = button("重命名", false);
    private final JButton delete = button("删除", false);
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"存档名称", "国家", "进度", "最后修改"}, 0) {
        @Override public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private List<SaveInfo> all = List.of();
    private List<SaveInfo> visible = List.of();

    SaveDialog(JFrame owner, SaveService saves, Consumer<Simulation> open) {
        super(owner, "存档管理  /  MySQL", true);
        this.saves = saves;
        this.open = open;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JPanel page = panel(new BorderLayout(0, 16), BG);
        page.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        JPanel filters = panel(new FlowLayout(FlowLayout.LEFT, 10, 4), BG);
        filters.add(label("存档名称", 15, TEXT));
        filters.add(search);
        filters.add(label("国家", 15, TEXT));
        country.addItem("全部国家");
        for (Scenario scenario : Scenario.values()) {
            country.addItem(scenario.name);
        }
        filters.add(country);
        JButton refresh = button("刷新", false);
        refresh.addActionListener(e -> reload());
        filters.add(refresh);
        page.add(filters, BorderLayout.NORTH);
        country.addActionListener(e -> filter());
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { filter(); }
        });
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        table.setRowHeight(38);
        table.setBackground(PANEL);
        table.setForeground(TEXT);
        table.setSelectionBackground(new Color(0x285050));
        table.setSelectionForeground(ACCENT);
        table.setShowGrid(false);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        int[] widths = {300, 120, 110, 190};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.getSelectionModel().addListSelectionListener(e -> selectionChanged());
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(null);
        page.add(scroll);
        JPanel footer = panel(new BorderLayout(0, 12), BG);
        footer.add(status, BorderLayout.NORTH);
        JPanel buttons = panel(new FlowLayout(FlowLayout.RIGHT, 8, 0), BG);
        JButton close = button("关闭", false);
        close.addActionListener(e -> dispose());
        load.addActionListener(e -> readSelected());
        rename.addActionListener(e -> renameSelected());
        delete.addActionListener(e -> deleteSelected());
        buttons.add(close);
        buttons.add(delete);
        buttons.add(rename);
        buttons.add(load);
        footer.add(buttons);
        page.add(footer, BorderLayout.SOUTH);
        setContentPane(page);
        setSize(820, 510);
        setLocationRelativeTo(owner);
        reload();
    }

    private void reload() {
        try {
            all = saves.list();
            filter();
        } catch (IOException ex) {
            error(ex);
        }
    }

    private void filter() {
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        table.clearSelection();
        model.setRowCount(0);
        visible = all.stream()
                .filter(s -> s.name().toLowerCase(Locale.ROOT).contains(query))
                .filter(s -> country.getSelectedIndex() == 0
                        || s.scenario() != null && s.scenario().name.equals(country.getSelectedItem()))
                .toList();
        for (SaveInfo info : visible) {
            String progress = info.completedQuarters() == Simulation.TERM ? "任期结束"
                    : "第 " + (info.completedQuarters() + 1) + " 季度";
            model.addRow(new Object[]{info.name(), info.scenario() == null ? "—" : info.scenario().name,
                    info.error() == null ? progress : "读取失败", DATE.format(info.modified())});
        }
        selectionChanged();
    }

    private SaveInfo selected() {
        int row = table.getSelectedRow();
        return row < 0 ? null : visible.get(row);
    }

    private void selectionChanged() {
        SaveInfo info = selected();
        boolean valid = info != null && info.error() == null;
        load.setEnabled(valid);
        rename.setEnabled(valid);
        delete.setEnabled(info != null);
        status.setText(info == null ? (visible.isEmpty() ? "没有匹配的存档" : "共 " + visible.size() + " 个存档")
                : valid ? info.name() : info.error());
    }

    private void readSelected() {
        try {
            Simulation game = saves.load(selected().id());
            dispose();
            open.accept(game);
        } catch (IOException ex) {
            error(ex);
        }
    }

    private void renameSelected() {
        SaveInfo info = selected();
        String name = JOptionPane.showInputDialog(this, "新名称（1 至 40 个字符）", info.name());
        if (name == null) {
            return;
        }
        try {
            saves.rename(info.id(), name);
            search.setText("");
            reload();
            for (int i = 0; i < visible.size(); i++) {
                if (visible.get(i).id().equals(info.id())) {
                    table.setRowSelectionInterval(i, i);
                    break;
                }
            }
        } catch (IOException ex) {
            error(ex);
        }
    }

    private void deleteSelected() {
        SaveInfo info = selected();
        int answer = JOptionPane.showConfirmDialog(this,
                "确定删除数据库中的存档「" + info.name() + "」？\n编号 " + info.id(),
                "删除存档", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.YES_OPTION) {
            try {
                saves.delete(info.id());
                reload();
            } catch (IOException ex) {
                error(ex);
            }
        }
    }

    private void error(IOException ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(), "存档操作失败", JOptionPane.ERROR_MESSAGE);
    }
}
