package civitas.model;

import java.math.BigDecimal;
import java.util.Map;
import java.util.List;

import static civitas.model.Metric.*;

public record Snapshot(int quarter, BigDecimal treasury, BigDecimal debt,
                       Map<Metric, Double> indicators, Map<GroupId, Double> groups,
                       Budget budget, List<String> decisions) {
    public Snapshot {
        indicators = Map.copyOf(indicators);
        groups = Map.copyOf(groups);
        decisions = List.copyOf(decisions);
    }

    public double value(Metric metric) {
        return switch (metric) {
            case TREASURY -> treasury.doubleValue();
            case DEBT -> debt.doubleValue();
            default -> indicators.get(metric);
        };
    }
}
