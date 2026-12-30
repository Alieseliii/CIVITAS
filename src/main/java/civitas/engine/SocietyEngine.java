package civitas.engine;

import civitas.model.GroupId;
import civitas.model.Metric;
import civitas.model.Snapshot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;

import static civitas.model.Metric.*;

final class SocietyEngine {
    static double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    static double score(double value) {
        return round(Math.clamp(value, 0, 100));
    }

    Snapshot update(Snapshot previous, Snapshot state, FiscalEngine.Result fiscal) {
        var next = new EnumMap<>(state.indicators());
        double economy = state.value(ECONOMY);
        double unemployment = state.value(UNEMPLOYMENT);
        double education = state.value(EDUCATION);
        double environment = state.value(ENVIRONMENT);
        double growth = .30 + .02 * (state.value(INFRASTRUCTURE) - 55)
                + .015 * (education - 58) + .01 * (state.value(STABILITY) - 65)
                - .08 * (state.value(TAX_RATE) - 20) - .002 * fiscal.debt().doubleValue();
        next.put(ECONOMY, score(economy + growth));
        next.put(UNEMPLOYMENT, score(unemployment + .04 * (55 - economy)
                + .02 * (58 - education) - .10));
        double populationGrowth = .001 + .00005 * (state.value(HEALTH) - 60)
                - .00005 * (unemployment - 8);
        next.put(POPULATION, round(Math.max(1, state.value(POPULATION) * (1 + populationGrowth))));
        next.put(ENVIRONMENT, score(environment - .10 - .02 * (economy - 55)));
        next.put(HEALTH, score(state.value(HEALTH) + .02 * (environment - 62)
                - .01 * (unemployment - 8)));
        next.put(INFRASTRUCTURE, score(state.value(INFRASTRUCTURE) - .15));
        next.put(EDUCATION, score(education - .05));
        next.put(INEQUALITY, score(state.value(INEQUALITY) + .04 * (unemployment - 8)
                - .02 * (education - 58)));

        var groups = new EnumMap<GroupId, Double>(GroupId.class);
        double influenceSupport = 0;
        double totalInfluence = 0;
        for (GroupId group : GroupId.values()) {
            Metric concern = group.concern;
            double change = round(next.get(concern) - previous.value(concern));
            if (concern == UNEMPLOYMENT) {
                change = -change;
            }
            double support = score(state.groups().get(group) + .5 * change
                    - .03 * (next.get(INEQUALITY) - 35));
            groups.put(group, support);
            double influence = group.weight * group.influence;
            totalInfluence += influence;
            influenceSupport += influence * support;
        }
        next.put(SUPPORT, publicSupport(groups));
        double stability = state.value(STABILITY) + .08 * (influenceSupport / totalInfluence - 60)
                - .20 * (next.get(UNEMPLOYMENT) - 8) - .05 * (next.get(INEQUALITY) - 35);
        next.put(STABILITY, score(stability));
        return new Snapshot(previous.quarter() + 1, fiscal.treasury(), fiscal.debt(),
                next, groups, fiscal.budget(), state.decisions());
    }

    static double publicSupport(java.util.Map<GroupId, Double> groups) {
        BigDecimal total = BigDecimal.ZERO;
        for (GroupId group : GroupId.values()) {
            total = total.add(BigDecimal.valueOf(group.weight)
                    .multiply(BigDecimal.valueOf(groups.get(group))));
        }
        return total.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
