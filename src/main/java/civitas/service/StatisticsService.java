package civitas.service;

import civitas.model.Snapshot;
import java.util.List;

import static civitas.model.Metric.*;

public final class StatisticsService {
    public record Evaluation(double finance, double economy, double services, double society) {
        public double total() {
            return (finance + economy + services + society) / 4;
        }
    }

    public Evaluation evaluate(List<Snapshot> history) {
        Snapshot first = history.getFirst();
        Snapshot end = history.getLast();
        double finance = 50 + .25 * (end.value(TREASURY) - first.value(TREASURY))
                - .25 * (end.value(DEBT) - first.value(DEBT));
        double economy = (end.value(ECONOMY) + 100 - 5 * end.value(UNEMPLOYMENT)) / 2;
        double services = (end.value(EDUCATION) + end.value(HEALTH)
                + end.value(INFRASTRUCTURE) + end.value(ENVIRONMENT)) / 4;
        double society = (end.value(STABILITY) + end.value(SUPPORT) + 100 - end.value(INEQUALITY)) / 3;
        return new Evaluation(Math.clamp(finance, 0, 100), Math.clamp(economy, 0, 100),
                Math.clamp(services, 0, 100), Math.clamp(society, 0, 100));
    }
}
