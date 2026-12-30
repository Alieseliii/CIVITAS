package civitas.engine;

import civitas.model.GroupId;
import civitas.model.EventTrigger;
import civitas.model.Snapshot;
import civitas.model.Scenario;
import civitas.model.Catalog.*;
import civitas.service.CatalogLoader;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static civitas.model.Metric.*;
import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.valueOf;

public final class SimulationEngine implements Simulation {
    private final FiscalEngine fiscal = new FiscalEngine();
    private final SocietyEngine society = new SocietyEngine();
    private final List<Snapshot> history = new ArrayList<>();
    private final List<Action> actions = new ArrayList<>();
    private final List<EventTrigger> triggers = new ArrayList<>();
    private final PolicyEngine policyEngine = new PolicyEngine();
    private final EventEngine eventEngine;
    private final List<Policy> policies;
    private final Set<String> seen = new HashSet<>();
    private final long seed;
    private final Scenario scenario;
    private final int catalogVersion;
    private Snapshot current;
    private Event event;
    private EventEngine.FollowUp followUp;
    private BigDecimal decisionCost = ZERO;

    public SimulationEngine() {
        this(6);
    }

    public SimulationEngine(long seed) {
        this(seed, Scenario.BAY);
    }

    public SimulationEngine(long seed, Scenario scenario) {
        this(seed, scenario, CatalogLoader.CURRENT_VERSION);
    }

    public SimulationEngine(long seed, Scenario scenario, int catalogVersion) {
        this.seed = seed;
        this.scenario = java.util.Objects.requireNonNull(scenario);
        this.catalogVersion = catalogVersion;
        var catalog = CatalogLoader.load(catalogVersion);
        policies = List.copyOf(catalog.policies());
        eventEngine = new EventEngine(catalog);
        var groups = new EnumMap<GroupId, Double>(GroupId.class);
        for (GroupId group : GroupId.values()) {
            groups.put(group, 60.0);
        }
        groups.putAll(scenario.groups);
        var initial = new EnumMap<>(scenario.indicators);
        initial.put(SUPPORT, SocietyEngine.publicSupport(groups));
        current = new Snapshot(0, valueOf(scenario.treasury), valueOf(scenario.debt),
                initial, groups, null, List.of());
        history.add(current);
        selectEvent();
    }

    @Override
    public long seed() {
        return seed;
    }

    @Override
    public Scenario scenario() {
        return scenario;
    }

    @Override
    public int catalogVersion() {
        return catalogVersion;
    }

    @Override
    public List<Action> actions() {
        return List.copyOf(actions);
    }

    @Override
    public Snapshot current() {
        return current;
    }

    @Override
    public Event event() {
        return event;
    }

    @Override
    public EventTrigger trigger(int quarter) {
        return triggers.get(quarter - 1);
    }

    @Override
    public BigDecimal decisionCost() {
        return decisionCost;
    }

    @Override
    public BigDecimal expectedUpkeep() {
        return policyEngine.upkeep(current.quarter() + 1);
    }

    @Override
    public List<Policy> policies() {
        return policies;
    }

    @Override
    public Map<Policy, Integer> adopted() {
        return policyEngine.adopted();
    }

    @Override
    public String availability(Policy policy) {
        return current.quarter() == TERM ? "任期已结束" : policyEngine.availability(policy, current);
    }

    private void selectEvent() {
        Set<String> ids = new HashSet<>();
        for (Policy policy : adopted().keySet()) {
            ids.add(policy.id());
        }
        EventTrigger trigger = eventEngine.select(seed, current, seen, ids, followUp, scenario);
        triggers.add(trigger);
        event = trigger.event();
        followUp = null;
    }

    @Override
    public void adopt(String id) {
        Policy policy = policies.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
        String error = availability(policy);
        if (!error.isEmpty()) {
            throw new IllegalStateException(error);
        }
        current = apply(current, policy.cost(), policy.immediate(), policy.name());
        decisionCost = decisionCost.add(policy.cost());
        policyEngine.adopt(policy, current.quarter() + 1);
        actions.add(new Action(id, null));
    }

    @Override
    public void choose(String eventId, String optionId) {
        if (event == null || !event.id().equals(eventId)) {
            throw new IllegalStateException("事件已处理或不存在");
        }
        Option option = event.options().stream().filter(o -> o.id().equals(optionId))
                .findFirst().orElseThrow();
        if (current.treasury().compareTo(option.cost()) < 0) {
            throw new IllegalStateException("储备不足");
        }
        current = apply(current, option.cost(), option.effect(), event.title() + " · " + option.label());
        decisionCost = decisionCost.add(option.cost());
        seen.add(event.id());
        if (option.followUp() != null) {
            followUp = new EventEngine.FollowUp(option.followUp(), event.title(), option.label());
        }
        event = null;
        actions.add(new Action(eventId, optionId));
    }

    private Snapshot apply(Snapshot state, BigDecimal cost, Effect effect, String decision) {
        var indicators = new EnumMap<>(state.indicators());
        var groups = new EnumMap<>(state.groups());
        if (effect != null) {
            effect.metrics().forEach((metric, delta) -> {
                double value = indicators.get(metric) + delta;
                if (metric == TAX_RATE) {
                    value = Math.clamp(value, 5, 40);
                }
                indicators.put(metric, metric == POPULATION
                        ? SocietyEngine.round(Math.max(1, value)) : SocietyEngine.score(value));
            });
            effect.groups().forEach((group, delta) ->
                    groups.put(group, SocietyEngine.score(groups.get(group) + delta)));
            indicators.put(SUPPORT, SocietyEngine.publicSupport(groups));
        }
        var decisions = new ArrayList<>(state.decisions());
        if (decision != null) {
            decisions.add(decision);
        }
        return new Snapshot(state.quarter(), state.treasury().subtract(cost), state.debt(),
                indicators, groups, null, decisions);
    }

    @Override
    public List<Snapshot> history() {
        return List.copyOf(history);
    }

    @Override
    public Snapshot endQuarter() {
        Snapshot previous = history.getLast();
        if (previous.quarter() >= TERM) {
            throw new IllegalStateException("任期已结束");
        }
        if (event != null) {
            throw new IllegalStateException("请先处理当前事件");
        }
        int quarter = previous.quarter() + 1;
        Snapshot updated = current;
        for (var entry : adopted().entrySet()) {
            Policy policy = entry.getKey();
            if (!policy.activeIn(entry.getValue(), quarter)) {
                continue;
            }
            int elapsed = quarter - policy.firstQuarter(entry.getValue());
            if (elapsed == 0) {
                updated = apply(updated, ZERO, policy.onStart(), null);
            }
            updated = apply(updated, ZERO, policy.periodic(), policy.name() + " · 第 " + (elapsed + 1) + " 期");
        }
        var result = fiscal.settle(current, expectedUpkeep(), decisionCost);
        Snapshot next = society.update(previous, updated, result);
        history.add(next);
        actions.add(new Action("END", null));
        decisionCost = ZERO;
        current = next;
        if (quarter < TERM) {
            current = new Snapshot(quarter, next.treasury(), next.debt(),
                    next.indicators(), next.groups(), null, List.of());
            selectEvent();
        }
        return next;
    }
}
