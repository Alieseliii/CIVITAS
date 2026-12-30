package civitas.engine;

import civitas.model.Snapshot;
import civitas.model.Scenario;
import civitas.model.EventTrigger;
import java.util.List;
import java.util.Map;
import civitas.model.Catalog.*;

public interface Simulation {
    int TERM = 16;

    List<Snapshot> history();
    Snapshot current();
    long seed();
    Scenario scenario();
    int catalogVersion();
    List<Action> actions();
    record Action(String id, String optionId) {}
    List<Policy> policies();
    Map<Policy, Integer> adopted();
    String availability(Policy policy);
    Event event();
    EventTrigger trigger(int quarter);
    java.math.BigDecimal decisionCost();
    java.math.BigDecimal expectedUpkeep();
    void adopt(String id);
    void choose(String eventId, String optionId);
    Snapshot endQuarter();
}
