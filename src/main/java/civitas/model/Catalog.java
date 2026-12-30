package civitas.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record Catalog(List<Policy> policies, List<Event> events) {
    public record Condition(Metric metric, Double min, Double max) {
        public boolean matches(Snapshot state) {
            double value = state.value(metric);
            return (min == null || value >= min) && (max == null || value <= max);
        }

        public String description() {
            return metric.label + (min == null ? "" : " ≥ " + min)
                    + (max == null ? "" : " ≤ " + max);
        }
    }

    public record Effect(Map<Metric, Double> metrics, Map<GroupId, Double> groups) {
        public Effect {
            metrics = metrics == null ? Map.of() : Map.copyOf(metrics);
            groups = groups == null ? Map.of() : Map.copyOf(groups);
        }
    }

    public record Policy(String id, String name, String description, BigDecimal cost,
                         int delay, int duration, BigDecimal upkeep, Condition condition,
                         Effect immediate, Effect onStart, Effect periodic, String excludes,
                         String domain) {
        public int firstQuarter(int adoptedQuarter) {
            return adoptedQuarter + delay;
        }

        public int lastQuarter(int adoptedQuarter) {
            return firstQuarter(adoptedQuarter) + Math.max(1, duration) - 1;
        }

        public boolean activeIn(int adoptedQuarter, int quarter) {
            return duration > 0 && quarter >= firstQuarter(adoptedQuarter)
                    && quarter <= lastQuarter(adoptedQuarter);
        }
    }

    public record Event(String id, String title, String description, int quarter, int weight,
                        Condition condition, String unlessPolicy, List<Option> options,
                        int fromQuarter, String requiresPolicy, Scenario scenario) {
        public Event {
            options = List.copyOf(options);
        }
    }

    public record Option(String id, String label, BigDecimal cost, Effect effect, String followUp) {}
}
