package civitas.engine;

import civitas.model.Catalog.Policy;
import civitas.model.Snapshot;
import java.util.LinkedHashMap;
import java.util.Map;

final class PolicyEngine {
    private final Map<Policy, Integer> adopted = new LinkedHashMap<>();

    String availability(Policy policy, Snapshot state) {
        int quarter = state.quarter() + 1;
        if (adopted.containsKey(policy)) {
            return "已实施";
        }
        if (adopted.values().stream().filter(q -> q == quarter).count() >= 2) {
            return "本季已实施两项政策";
        }
        if (policy.lastQuarter(quarter) > Simulation.TERM) {
            return "任期不足";
        }
        if (state.treasury().compareTo(policy.cost()) < 0) {
            return "储备不足";
        }
        if (policy.condition() != null && !policy.condition().matches(state)) {
            return policy.condition().description();
        }
        for (var entry : adopted.entrySet()) {
            Policy other = entry.getKey();
            int last = other.lastQuarter(entry.getValue());
            if (last >= quarter && (other.id().equals(policy.excludes()) || policy.id().equals(other.excludes()))) {
                return "与" + other.name() + "互斥";
            }
        }
        return "";
    }

    void adopt(Policy policy, int quarter) {
        adopted.put(policy, quarter);
    }

    java.math.BigDecimal upkeep(int quarter) {
        return adopted.entrySet().stream()
                .filter(entry -> entry.getKey().activeIn(entry.getValue(), quarter))
                .map(entry -> entry.getKey().upkeep())
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
    }

    Map<Policy, Integer> adopted() {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(adopted));
    }
}
