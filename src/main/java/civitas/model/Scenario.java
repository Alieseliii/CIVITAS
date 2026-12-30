package civitas.model;

import java.util.Map;
import static civitas.model.GroupId.*;
import static civitas.model.Metric.*;

public enum Scenario {
    BAY("岚湾共和国", "港口工业、内陆农业与大学城并重，财政收支相对平衡。",
            120, 80, Map.of(), Map.of()),
    HIGHLAND("青岭联邦", "山区交通薄弱，失业率偏高。农业人口期待改善医疗和运输。",
            95, 55, Map.of(POPULATION, 840.0, ECONOMY, 46.0, UNEMPLOYMENT, 12.0,
                    INFRASTRUCTURE, 39.0, HEALTH, 47.0, EDUCATION, 50.0, ENVIRONMENT, 83.0),
            Map.of(WORKERS, 52.0, FARMERS, 55.0, RETIREES, 50.0)),
    ESTUARY("临汐联盟", "工业港区繁荣，高债务与污染限制了下一轮扩建。",
            150, 210, Map.of(POPULATION, 1350.0, ECONOMY, 75.0, UNEMPLOYMENT, 5.0,
                    INFRASTRUCTURE, 78.0, ENVIRONMENT, 36.0, INEQUALITY, 49.0, STABILITY, 53.0),
            Map.of(OWNERS, 74.0, WORKERS, 57.0, FARMERS, 40.0, EXPERTS, 52.0));

    public final String name;
    public final String description;
    public final int treasury;
    public final int debt;
    public final Map<Metric, Double> indicators;
    public final Map<GroupId, Double> groups;

    Scenario(String name, String description, int treasury, int debt,
             Map<Metric, Double> indicators, Map<GroupId, Double> groups) {
        this.name = name;
        this.description = description;
        this.treasury = treasury;
        this.debt = debt;
        var initial = new java.util.EnumMap<Metric, Double>(Metric.class);
        initial.put(POPULATION, 1000.0);
        initial.put(ECONOMY, 55.0);
        initial.put(UNEMPLOYMENT, 8.0);
        initial.put(STABILITY, 65.0);
        initial.put(EDUCATION, 58.0);
        initial.put(HEALTH, 60.0);
        initial.put(ENVIRONMENT, 62.0);
        initial.put(INFRASTRUCTURE, 55.0);
        initial.put(INEQUALITY, 35.0);
        initial.put(TAX_RATE, 20.0);
        initial.putAll(indicators);
        this.indicators = Map.copyOf(initial);
        this.groups = groups;
    }

    @Override
    public String toString() {
        return name;
    }
}
