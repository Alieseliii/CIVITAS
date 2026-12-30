package civitas.ui;

import civitas.engine.Simulation;
import civitas.engine.SimulationEngine;
import civitas.model.*;

import javax.swing.*;
import java.awt.*;
import java.util.EnumMap;
import java.nio.file.Path;
import java.io.IOException;
import civitas.service.SaveService;
import civitas.service.StatisticsService;

import static civitas.ui.Theme.*;

public final class MainFrame extends JFrame {
    private final CardLayout screens = new CardLayout();
    private final JPanel root = new JPanel(screens);
    private final JLabel title = label("", 23, TEXT);
    private final JLabel status = label("", 15, MUTED);
    private final JButton advance = button("结束季度", true);
    private final JButton policies = button("政策管理", false);
    private final JButton details = button("决策记录", false);
    private final JLabel decisions = label("", 15, TEXT);
    private final JTextField schedule = new JTextField();
    private final JLabel pending = label("", 20, AMBER);
    private final JLabel eventHeading = label("", 14, MUTED);
    private final JButton trigger = button("触发依据", false);
    private final JLabel budgetHeading = label("", 17, TEXT);
    private final Path saveDirectory = Path.of("saves");
    private SaveService saves;
    private final JSlider timeline = new JSlider(0, 0, 0);
    private final JComboBox<Metric> metricChoice = new JComboBox<>(Metric.values());
    private final TrendPanel trend = new TrendPanel();
    private final EnumMap<Metric, JLabel> values = new EnumMap<>(Metric.class);
    private final EnumMap<Metric, JLabel> changes = new EnumMap<>(Metric.class);
    private final EnumMap<GroupId, JProgressBar> support = new EnumMap<>(GroupId.class);
    private final EnumMap<GroupId, JLabel> supportValues = new EnumMap<>(GroupId.class);
    private final JLabel[] budgetValues = new JLabel[8];
    private Simulation simulation;

    public MainFrame() {
        super("CIVITAS");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(root);
        root.add(menu(), "menu");
        root.add(dashboard(), "dashboard");
        setMinimumSize(new Dimension(1024, 680));
        setSize(1240, 800);
        setLocationRelativeTo(null);
    }

    private JPanel menu() {
        JPanel menu = panel(new GridBagLayout(), BG);
        JPanel column = panel(new GridLayout(0, 1, 0, 18), BG);
        column.add(label("C I V I T A S", 18, ACCENT));
        JPanel selector = panel(new BorderLayout(16, 0), BG);
        selector.add(label("初始国家", 16, MUTED), BorderLayout.WEST);
        JComboBox<Scenario> countries = new JComboBox<>(Scenario.values());
        countries.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 18));
        selector.add(countries);
        column.add(selector);
        JLabel background = label("", 17, TEXT);
        JLabel baseline = label("", 15, ACCENT);
        column.add(background);
        column.add(baseline);
        Runnable preview = () -> {
            Scenario country = (Scenario) countries.getSelectedItem();
            background.setText(country.description);
            baseline.setText("储备 " + country.treasury + " 亿    债务 " + country.debt
                    + " 亿    失业率 " + country.indicators.get(Metric.UNEMPLOYMENT)
                    + "%    环境 " + country.indicators.get(Metric.ENVIRONMENT));
        };
        countries.addActionListener(event -> preview.run());
        preview.run();
        column.add(label("任期四年   /   每季度结算一次   /   共 16 个季度", 16, MUTED));
        JTextField seed = new JTextField("6");
        seed.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
        JPanel seedRow = panel(new BorderLayout(16, 0), BG);
        seedRow.add(label("随机种子", 16, MUTED), BorderLayout.WEST);
        seedRow.add(seed);
        column.add(seedRow);
        JButton start = button("新建模拟", true);
        start.addActionListener(event -> {
            try {
                open(new SimulationEngine(Long.parseLong(seed.getText().trim()),
                        (Scenario) countries.getSelectedItem()));
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "请输入有效的整数种子");
            }
        });
        column.add(start);
        JButton load = button("存档管理", false);
        load.addActionListener(event -> load());
        column.add(load);
        menu.add(column);
        return menu;
    }

    private void open(Simulation game) {
        simulation = game;
        setTitle("CIVITAS  ·  " + game.scenario().name + "  ·  种子 " + game.seed());
        timeline.setMaximum(game.history().size() - 1);
        timeline.setValue(timeline.getMaximum());
        metricChoice.setSelectedItem(Metric.ECONOMY);
        render();
        screens.show(root, "dashboard");
    }

    private void load() {
        if (connectDatabase()) {
            new SaveDialog(this, saves, this::open).setVisible(true);
        }
    }

    private boolean connectDatabase() {
        if (saves != null) return true;
        JTextField host = new JTextField(System.getenv().getOrDefault("CIVITAS_MYSQL_HOST", "127.0.0.1"));
        JTextField port = new JTextField(System.getenv().getOrDefault("CIVITAS_MYSQL_PORT", "3306"));
        JTextField user = new JTextField(System.getenv().getOrDefault("CIVITAS_MYSQL_USER", "root"));
        JPasswordField password = new JPasswordField(20);
        String configured = System.getenv("CIVITAS_MYSQL_PASSWORD");
        if (configured != null) password.setText(configured);
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        fields.add(new JLabel("主机"));
        fields.add(host);
        fields.add(new JLabel("端口"));
        fields.add(port);
        fields.add(new JLabel("用户名"));
        fields.add(user);
        fields.add(new JLabel("密码"));
        fields.add(password);
        while (true) {
            if (configured == null && JOptionPane.showConfirmDialog(this, fields, "连接 MySQL 数据库 civitas",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
                return false;
            }
            try {
                var service = new SaveService(saveDirectory, host.getText().strip(), port.getText().strip(),
                        user.getText().strip(), new String(password.getPassword()), "civitas");
                service.list();
                saves = service;
                return true;
            } catch (IOException | IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "连接失败", JOptionPane.ERROR_MESSAGE);
                configured = null;
                password.setText("");
            }
        }
    }

    private void save() {
        if (!connectDatabase()) return;
        String suggested = simulation.scenario().name + " Q" + displayQuarter();
        String name = JOptionPane.showInputDialog(this, "存档名称（1 至 40 个字符）", suggested);
        if (name == null) {
            return;
        }
        try {
            saves.save(simulation, name);
            JOptionPane.showMessageDialog(this, "已保存「" + name.strip() + "」至 MySQL 数据库");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "保存失败  " + ex.getMessage());
        }
    }

    private JPanel dashboard() {
        JPanel page = panel(new BorderLayout(0, 16), BG);
        page.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        JPanel header = panel(new BorderLayout(18, 0), BG);
        header.add(label("CIVITAS", 22, ACCENT), BorderLayout.WEST);
        header.add(title, BorderLayout.CENTER);
        JButton menu = button("主菜单", false);
        menu.addActionListener(event -> {
            if (JOptionPane.showConfirmDialog(this, "返回主菜单将结束本次模拟，是否继续？",
                    "返回主菜单", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                screens.show(root, "menu");
            }
        });
        JPanel buttons = panel(new FlowLayout(FlowLayout.RIGHT, 8, 0), BG);
        policies.addActionListener(event -> decide(true));
        details.addActionListener(event -> showDetails());
        JButton save = button("保存", false);
        save.addActionListener(event -> save());
        buttons.add(policies);
        buttons.add(details);
        buttons.add(save);
        buttons.add(menu);
        header.add(buttons, BorderLayout.EAST);
        JPanel top = panel(new BorderLayout(0, 14), BG);
        top.add(header, BorderLayout.NORTH);
        top.add(highlights());
        page.add(top, BorderLayout.NORTH);

        JPanel content = panel(new GridLayout(1, 2, 16, 0), BG);
        JPanel left = panel(new BorderLayout(0, 14), BG);
        left.add(indicators(), BorderLayout.CENTER);
        JPanel finances = panel(new BorderLayout(0, 10), BG);
        finances.add(costs(), BorderLayout.NORTH);
        finances.add(budget());
        left.add(finances, BorderLayout.SOUTH);
        content.add(left);
        JPanel right = panel(new GridLayout(2, 1, 0, 14), BG);
        right.add(groups());
        right.add(chart());
        content.add(right);
        page.add(content, BorderLayout.CENTER);

        JPanel footer = panel(new BorderLayout(18, 0), BG);
        footer.add(status, BorderLayout.WEST);
        timeline.setBackground(BG);
        timeline.setMajorTickSpacing(1);
        timeline.setPaintTicks(true);
        timeline.setForeground(MUTED);
        timeline.addChangeListener(event -> render());
        footer.add(timeline, BorderLayout.CENTER);
        advance.addActionListener(event -> {
            if (timeline.getValue() < timeline.getMaximum()) {
                timeline.setValue(timeline.getMaximum());
                return;
            }
            if (simulation.event() != null) {
                decide(false);
                return;
            }
            if (timeline.getValue() == Simulation.TERM) {
                summary();
                return;
            }
            simulation.endQuarter();
            timeline.setMaximum(simulation.history().size() - 1);
            timeline.setValue(timeline.getMaximum());
            if (timeline.getValue() == Simulation.TERM) {
                summary();
            }
        });
        footer.add(advance, BorderLayout.EAST);
        page.add(footer, BorderLayout.SOUTH);
        return page;
    }

    private void decide(boolean policy) {
        new DecisionDialog(this, simulation, policy).setVisible(true);
        render();
    }

    private void showDetails() {
        int q = timeline.getValue();
        Snapshot state = q == timeline.getMaximum() ? simulation.current() : simulation.history().get(q);
        var records = state.decisions();
        String text = records.isEmpty() ? "暂无决策" : String.join("\n", records);
        if (q == timeline.getMaximum() && q < Simulation.TERM) {
            text += "\n\n已实施政策";
            for (var entry : simulation.adopted().entrySet()) {
                var policy = entry.getKey();
                int first = policy.firstQuarter(entry.getValue());
                text += "\n" + policy.name() + "  Q" + first;
                if (policy.duration() > 0) {
                    text += "～Q" + policy.lastQuarter(entry.getValue());
                }
            }
        }
        JOptionPane.showMessageDialog(this, text, "决策记录", JOptionPane.PLAIN_MESSAGE);
    }

    private void summary() {
        var result = new StatisticsService().evaluate(simulation.history());
        var first = simulation.history().getFirst();
        var last = simulation.history().getLast();
        String report = simulation.scenario().name + "    综合评分    " + number(result.total())
                + "\n\n财政    " + number(result.finance())
                + "\n就业与经济    " + number(result.economy())
                + "\n公共服务    " + number(result.services())
                + "\n社会凝聚    " + number(result.society())
                + "\n\n任期变化"
                + "\n财政储备    " + number(first.value(Metric.TREASURY)) + " → "
                + number(last.value(Metric.TREASURY)) + " 亿"
                + "\n失业率    " + number(first.value(Metric.UNEMPLOYMENT)) + "% → "
                + number(last.value(Metric.UNEMPLOYMENT)) + "%"
                + "\n公众支持    " + number(first.value(Metric.SUPPORT)) + " → "
                + number(last.value(Metric.SUPPORT))
                + "\n\n四年任期结束，可通过下方时间轴回看各季度。";
        JOptionPane.showMessageDialog(this, report, "任期总结", JOptionPane.PLAIN_MESSAGE);
    }

    private JPanel section(String heading) {
        JPanel section = panel(new BorderLayout(0, 12), PANEL);
        section.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        section.add(label(heading, 17, TEXT), BorderLayout.NORTH);
        return section;
    }

    private JPanel highlights() {
        JPanel grid = panel(new GridLayout(1, 4, 12, 0), BG);
        for (Metric metric : new Metric[]{Metric.TREASURY, Metric.UNEMPLOYMENT, Metric.SUPPORT}) {
            JPanel card = panel(new BorderLayout(0, 3), new Color(0x203545));
            card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
            JLabel amount = label("", 28, TEXT);
            amount.setFont(amount.getFont().deriveFont(Font.BOLD));
            JLabel change = label("", 13, MUTED);
            values.put(metric, amount);
            changes.put(metric, change);
            card.add(label(metric.label, 14, MUTED), BorderLayout.NORTH);
            card.add(amount);
            card.add(change, BorderLayout.SOUTH);
            grid.add(card);
        }
        JPanel events = panel(new BorderLayout(0, 3), new Color(0x263542));
        events.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        events.add(eventHeading, BorderLayout.NORTH);
        events.add(pending);
        trigger.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        trigger.setHorizontalAlignment(SwingConstants.LEFT);
        trigger.setForeground(ACCENT);
        trigger.setBackground(events.getBackground());
        trigger.addActionListener(e -> new TriggerDialog(this, simulation.trigger(displayQuarter())).setVisible(true));
        events.add(trigger, BorderLayout.SOUTH);
        grid.add(events);
        return grid;
    }

    private JPanel indicators() {
        JPanel grid = panel(new GridLayout(5, 2, 8, 6), BG);
        for (Metric metric : Metric.values()) {
            if (values.containsKey(metric)) {
                continue;
            }
            JPanel tile = panel(new BorderLayout(4, 0), PANEL);
            tile.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            JLabel value = label("", 18, TEXT);
            JLabel change = label("", 13, MUTED);
            change.setHorizontalAlignment(SwingConstants.RIGHT);
            change.setPreferredSize(new Dimension(69, 20));
            values.put(metric, value);
            changes.put(metric, change);
            tile.add(label(metric.label, 14, MUTED), BorderLayout.WEST);
            value.setHorizontalAlignment(SwingConstants.RIGHT);
            tile.add(value);
            tile.add(change, BorderLayout.EAST);
            grid.add(tile);
        }
        return grid;
    }

    private JPanel costs() {
        JPanel block = panel(new GridLayout(2, 1, 0, 5), new Color(0x19353C));
        block.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        block.add(decisions);
        schedule.setEditable(false);
        schedule.setBorder(null);
        schedule.setBackground(block.getBackground());
        schedule.setForeground(MUTED);
        schedule.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        block.add(schedule);
        return block;
    }

    private void renderCosts(boolean live, Snapshot state) {
        if (!live) {
            decisions.setText(state.quarter() == 0 ? "开局状态" : "第 " + state.quarter() + " 季度  /  已结算");
            schedule.setText(state.budget() == null ? "尚无收支记录" :
                    "决策费用 " + number(state.budget().decisionCost().doubleValue()) + " 亿    维护费 "
                            + number(state.budget().upkeep().doubleValue()) + " 亿");
            schedule.setToolTipText(null);
            schedule.setCaretPosition(0);
            return;
        }
        decisions.setText("本季已付 " + number(simulation.decisionCost().doubleValue())
                + " 亿    预计维护费 " + number(simulation.expectedUpkeep().doubleValue()) + " 亿");
        int quarter = displayQuarter();
        var periods = new java.util.ArrayList<String>();
        for (var entry : simulation.adopted().entrySet()) {
            var policy = entry.getKey();
            int first = policy.firstQuarter(entry.getValue());
            int last = policy.lastQuarter(entry.getValue());
            if (last < quarter) {
                continue;
            }
            String period = policy.duration() == 0 ? "已生效" : "Q" + first + "–Q" + last;
            if (quarter < first) {
                period += " 待生效";
            }
            periods.add(policy.name() + " " + period);
        }
        String text = periods.isEmpty() ? "暂无执行中或待生效的政策" : String.join("    ", periods);
        schedule.setText(text);
        schedule.setCaretPosition(0);
        schedule.setToolTipText(periods.isEmpty() ? null : "<html>" + String.join("<br>", periods) + "</html>");
    }

    private JPanel budget() {
        JPanel block = section("季度收支");
        block.add(budgetHeading, BorderLayout.NORTH);
        JPanel grid = panel(new GridLayout(2, 4, 8, 10), PANEL);
        String[] names = {"税收", "总支出", "新增借款", "偿还本金", "公共服务", "失业救助", "利息", "政策与决策"};
        for (int i = 0; i < names.length; i++) {
            JPanel cell = panel(new GridLayout(2, 1), PANEL);
            cell.add(label(names[i], 13, MUTED));
            budgetValues[i] = label("", 17, TEXT);
            cell.add(budgetValues[i]);
            grid.add(cell);
        }
        block.add(grid);
        return block;
    }

    private JPanel groups() {
        JPanel block = section("社会群体   /   支持度");
        JPanel header = panel(new BorderLayout(), PANEL);
        header.add(label("社会群体   /   支持度", 17, TEXT), BorderLayout.WEST);
        JButton info = button("群体详情", false);
        info.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
        info.addActionListener(event -> showGroups());
        header.add(info, BorderLayout.EAST);
        block.add(header, BorderLayout.NORTH);
        JPanel rows = panel(new GridLayout(6, 1, 0, 8), PANEL);
        for (GroupId group : GroupId.values()) {
            JPanel row = panel(new BorderLayout(12, 0), PANEL);
            JLabel name = label(group.label, 14, TEXT);
            name.setPreferredSize(new Dimension(76, 20));
            row.add(name, BorderLayout.WEST);
            JProgressBar bar = new JProgressBar(0, 10000);
            bar.setUI(new javax.swing.plaf.basic.BasicProgressBarUI());
            bar.setBorderPainted(false);
            bar.setForeground(ACCENT);
            bar.setBackground(new Color(0x324657));
            support.put(group, bar);
            row.add(bar);
            JLabel value = label("", 15, TEXT);
            supportValues.put(group, value);
            value.setPreferredSize(new Dimension(54, 20));
            row.add(value, BorderLayout.EAST);
            rows.add(row);
        }
        block.add(rows);
        return block;
    }

    private void showGroups() {
        int q = timeline.getValue();
        var history = simulation.history();
        Snapshot state = q == timeline.getMaximum() ? simulation.current() : history.get(q);
        JPanel grid = panel(new GridLayout(0, 6, 14, 12), PANEL);
        grid.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        for (String heading : new String[]{"群体", "人口占比", "影响力", "主要诉求", "支持度", "较开局"}) {
            grid.add(label(heading, 14, MUTED));
        }
        for (GroupId group : GroupId.values()) {
            double value = state.groups().get(group);
            double change = value - history.getFirst().groups().get(group);
            grid.add(label(group.label, 14, TEXT));
            grid.add(label(Math.round(group.weight * 100) + "%", 14, TEXT));
            grid.add(label(Double.toString(group.influence), 14, TEXT));
            grid.add(label(group.concern.label + (group.concern == Metric.UNEMPLOYMENT ? "下降" : "提升"),
                    14, TEXT));
            grid.add(label(number(value), 14, TEXT));
            grid.add(label((change > 0 ? "+" : "") + number(change), 14, change < 0 ? AMBER : ACCENT));
        }
        JOptionPane.showMessageDialog(this, grid, "社会群体", JOptionPane.PLAIN_MESSAGE);
    }

    private JPanel chart() {
        JPanel block = section("指标趋势");
        JPanel controls = panel(new BorderLayout(), PANEL);
        controls.add(label("指标趋势", 17, TEXT), BorderLayout.WEST);
        metricChoice.setRenderer((list, metric, index, selected, focused) ->
                label(metric.label, 14, selected ? ACCENT : TEXT));
        metricChoice.setBackground(PANEL);
        metricChoice.addActionListener(event -> render());
        controls.add(metricChoice, BorderLayout.EAST);
        block.add(controls, BorderLayout.NORTH);
        block.add(trend);
        return block;
    }

    private int displayQuarter() {
        int q = timeline.getValue();
        return q == timeline.getMaximum() && q < Simulation.TERM ? q + 1 : q;
    }

    private void render() {
        if (simulation == null) {
            return;
        }
        var history = simulation.history();
        int q = timeline.getValue();
        boolean latest = q == history.size() - 1;
        boolean finished = q == Simulation.TERM;
        Snapshot current = latest ? simulation.current() : history.get(q);
        boolean hasEvent = latest && simulation.event() != null;
        title.setText(simulation.scenario().name + "   /   " + (latest && !finished ? "第 " + (q + 1) + " 季度"
                : q == 0 ? "初始状态" : "第 " + q + " 季度结算"));
        status.setText(!latest ? "历史回看  ·  Q" + q : finished ? "任期结束" :
                "待结算   第 " + (q / 4 + 1) + " 年 · 第 " + (q % 4 + 1) + " 季度");
        advance.setText(!latest ? "返回当前季度" : finished ? "任期总结" : hasEvent ? "处理事件" : "结束季度");
        policies.setEnabled(latest && !finished);
        boolean live = latest && !finished;
        renderCosts(live, current);
        int quarter = displayQuarter();
        trigger.setEnabled(quarter > 0);
        pending.setText(quarter == 0 ? "开局状态" : simulation.trigger(quarter).title());
        pending.setForeground(hasEvent ? AMBER : TEXT);
        eventHeading.setText(hasEvent ? "待处理事件" : live ? "本季事件" : "历史事件");
        pending.setToolTipText(quarter > 0 && simulation.trigger(quarter).event() != null
                ? simulation.trigger(quarter).event().description() : null);
        for (Metric metric : Metric.values()) {
            double value = current.value(metric);
            values.get(metric).setText(number(value) + metric.unit);
            JLabel change = changes.get(metric);
            boolean inProgress = latest && !finished && !current.decisions().isEmpty();
            double delta = inProgress ? value - history.get(q).value(metric)
                    : q == 0 ? 0 : value - history.get(q - 1).value(metric);
            change.setText(q == 0 && !inProgress ? "基线" : Math.abs(delta) < .005 ? "持平" :
                    (delta > 0 ? "↑  " : "↓  ") + number(Math.abs(delta)));
            boolean lowerIsBetter = metric == Metric.DEBT || metric == Metric.UNEMPLOYMENT
                    || metric == Metric.INEQUALITY;
            boolean improved = lowerIsBetter ? delta < 0 : delta > 0;
            change.setForeground(Math.abs(delta) < .005 || metric == Metric.TAX_RATE
                    ? MUTED : improved ? ACCENT : AMBER);
        }
        for (GroupId group : GroupId.values()) {
            JProgressBar bar = support.get(group);
            double value = current.groups().get(group);
            bar.setValue((int) Math.round(value * 100));
            supportValues.get(group).setText(number(value));
        }
        budgetHeading.setText(q == 0 ? "季度收支   /   尚未结算"
                : (live ? "上季收支" : "季度收支") + "   /   第 " + q + " 季度   /   亿湾元");
        renderBudget(history.get(q).budget());
        trend.update(history, (Metric) metricChoice.getSelectedItem(), q);
    }

    private void renderBudget(Budget budget) {
        if (budget == null) {
            for (JLabel value : budgetValues) {
                value.setText("—");
            }
            return;
        }
        var amounts = new java.math.BigDecimal[]{budget.revenue(), budget.spending(),
                budget.borrowed(), budget.repaid(), budget.service(), budget.relief(),
                budget.interest(), budget.upkeep().add(budget.decisionCost())};
        for (int i = 0; i < amounts.length; i++) {
            budgetValues[i].setText(number(amounts[i].doubleValue()));
        }
    }
}
