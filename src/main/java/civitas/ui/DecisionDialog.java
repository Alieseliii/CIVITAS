package civitas.ui;

import civitas.engine.Simulation;
import civitas.model.Catalog.*;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.FlowLayout;
import java.util.StringJoiner;

import static civitas.ui.Theme.*;

final class DecisionDialog extends JDialog {
    private final Simulation simulation;
    private final JPanel rows = panel(new GridLayout(0, 1, 0, 10), BG);
    private final JScrollPane scroll = new JScrollPane(rows);

    DecisionDialog(JFrame parent, Simulation simulation, boolean policies) {
        super(parent, policies ? "政策管理" : "社会事件", true);
        this.simulation = simulation;
        rows.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        JPanel page = panel(new BorderLayout(), BG);
        page.add(scroll);
        if (policies) {
            page.add(filters(), BorderLayout.NORTH);
            showPolicies("全部");
        } else {
            eventRows(simulation.event());
        }
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        setContentPane(page);
        setSize(880, policies ? 650 : 380);
        setLocationRelativeTo(parent);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    }

    private JPanel filters() {
        JPanel header = panel(new BorderLayout(), BG);
        header.setBorder(BorderFactory.createEmptyBorder(14, 18, 0, 18));
        JPanel controls = panel(new FlowLayout(FlowLayout.LEFT, 10, 0), BG);
        JComboBox<String> domain = new JComboBox<>();
        domain.addItem("全部");
        simulation.policies().stream().map(Policy::domain).filter(java.util.Objects::nonNull)
                .distinct().forEach(domain::addItem);
        domain.addActionListener(event -> showPolicies((String) domain.getSelectedItem()));
        controls.add(label("政策领域", 15, MUTED));
        controls.add(domain);
        header.add(controls, BorderLayout.WEST);
        header.add(label("可用储备  " + number(simulation.current().value(civitas.model.Metric.TREASURY))
                + " 亿", 15, ACCENT), BorderLayout.EAST);
        return header;
    }

    private void showPolicies(String domain) {
        rows.removeAll();
        for (Policy policy : simulation.policies()) {
            if (domain.equals("全部") || domain.equals(policy.domain())) {
                policyRow(policy);
            }
        }
        rows.revalidate();
        rows.repaint();
        scroll.getVerticalScrollBar().setValue(0);
    }

    private String describe(Effect effect) {
        if (effect == null) {
            return "";
        }
        StringJoiner text = new StringJoiner("   ");
        effect.metrics().forEach((metric, delta) ->
                text.add(metric.label + (delta > 0 ? "+" : "") + delta));
        effect.groups().forEach((group, delta) ->
                text.add(group.label + "支持 " + (delta > 0 ? "+" : "") + delta));
        return text.toString();
    }

    private void policyRow(Policy policy) {
        String reason = simulation.availability(policy);
        String timing = "通过费 " + policy.cost() + " 亿";
        if (policy.duration() > 0) {
            int adopted = simulation.adopted().getOrDefault(policy, simulation.current().quarter() + 1);
            timing += "   Q" + policy.firstQuarter(adopted) + "～Q" + policy.lastQuarter(adopted)
                    + "   每季 " + policy.upkeep() + " 亿   总计 "
                    + policy.cost().add(policy.upkeep().multiply(java.math.BigDecimal.valueOf(policy.duration())))
                    + " 亿";
        } else {
            timing += "   即时生效";
        }
        String details = policy.immediate() == null ? "" : "即时 " + describe(policy.immediate()) + "   ";
        if (policy.onStart() != null) {
            details += "首次 " + describe(policy.onStart()) + "   ";
        }
        if (policy.periodic() != null) {
            details += "每季 " + describe(policy.periodic());
        }
        if (policy.condition() != null) {
            timing += "   条件 " + policy.condition().description();
        }
        if (policy.excludes() != null) {
            String other = simulation.policies().stream().filter(p -> p.id().equals(policy.excludes()))
                    .map(Policy::name).findFirst().orElseThrow();
            timing += "   互斥 " + other;
        }
        String category = policy.domain() == null ? "" : policy.domain() + "  /  ";
        addRow(category + policy.name() + "    " + policy.description(), timing, details, "实施", reason,
                () -> simulation.adopt(policy.id()));
    }

    private void eventRows(Event event) {
        JPanel header = panel(new BorderLayout(0, 8), BG);
        header.add(label(event.title(), 22, TEXT), BorderLayout.WEST);
        JButton trigger = button("触发依据", false);
        trigger.addActionListener(e -> new TriggerDialog(this,
                simulation.trigger(simulation.current().quarter() + 1)).setVisible(true));
        header.add(trigger, BorderLayout.EAST);
        header.add(label(event.description(), 15, MUTED), BorderLayout.SOUTH);
        rows.add(header);
        for (Option option : event.options()) {
            String reason = simulation.current().treasury().compareTo(option.cost()) < 0 ? "储备不足" : "";
            String note = option.followUp() == null ? "" : simulation.current().quarter() + 1 == Simulation.TERM
                    ? "后续事件将在本届任期结束后发生" : "该方案将在下季触发后续事件";
            addRow(option.label() + "    " + option.cost() + " 亿", describe(option.effect()), note,
                    "选择", reason, () -> simulation.choose(event.id(), option.id()));
        }
    }

    private void addRow(String title, String info, String detail, String action, String reason, Runnable submit) {
        JPanel row = panel(new BorderLayout(8, 0), PANEL);
        row.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        JPanel content = panel(new GridLayout(3, 1, 0, 4), PANEL);
        content.add(label(title, 15, TEXT));
        content.add(label(info, 13, MUTED));
        content.add(label(detail, 13, ACCENT));
        row.add(content);
        JButton confirm = button(reason.isEmpty() ? action : reason, reason.isEmpty());
        confirm.setEnabled(reason.isEmpty());
        confirm.addActionListener(event -> {
            submit.run();
            dispose();
        });
        row.add(confirm, BorderLayout.EAST);
        rows.add(row);
    }
}
