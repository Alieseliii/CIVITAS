package civitas.engine;

import civitas.model.Catalog.Event;
import civitas.model.Catalog;
import civitas.model.EventTrigger;
import civitas.model.EventTrigger.Candidate;
import civitas.model.EventTrigger.Kind;
import civitas.model.Snapshot;
import civitas.model.Scenario;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.Map;
import java.util.StringJoiner;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Random;
import java.util.Set;

final class EventEngine {
    private static final int EMPTY_WEIGHT = 10;
    record FollowUp(String id, String title, String option) {}

    private final List<Event> events;
    private final Map<String, String> policyNames;

    EventEngine(Catalog catalog) {
        events = catalog.events().stream().sorted(Comparator.comparing(Event::id)).toList();
        policyNames = catalog.policies().stream()
                .collect(Collectors.toMap(Catalog.Policy::id, Catalog.Policy::name));
    }

    EventTrigger select(long seed, Snapshot state, Set<String> seen, Set<String> adopted,
                        FollowUp followUp, Scenario scenario) {
        int quarter = state.quarter() + 1;
        if (followUp != null) {
            Event event = events.stream().filter(e -> e.id().equals(followUp.id())).findFirst().orElseThrow();
            String reason = "第 " + (quarter - 1) + " 季度的「" + followUp.title()
                    + "」选择了「" + followUp.option() + "」，触发本季后续事件。";
            return new EventTrigger(quarter, Kind.CHAIN, event, reason, List.of(), 0, 0);
        }
        var eligible = events.stream()
                .filter(e -> !seen.contains(e.id()))
                .filter(e -> e.fromQuarter() <= quarter)
                .filter(e -> e.scenario() == null || e.scenario() == scenario)
                .filter(e -> e.requiresPolicy() == null || adopted.contains(e.requiresPolicy()))
                .filter(e -> e.unlessPolicy() == null || !adopted.contains(e.unlessPolicy()))
                .filter(e -> e.condition() == null || e.condition().matches(state))
                .toList();
        for (Event event : eligible) {
            if (event.quarter() > 0 && event.quarter() <= quarter) {
                String reason = "计划在第 " + event.quarter() + " 季度触发。"
                        + (event.quarter() < quarter ? "此前有优先事件，本季补发。" : "")
                        + (event.scenario() == null ? "" : "适用国家为" + scenario.name + "。");
                return new EventTrigger(quarter, Kind.TIMED, event, reason, List.of(), 0, 0);
            }
        }
        var candidates = new ArrayList<Candidate>();
        int total = EMPTY_WEIGHT + eligible.stream().mapToInt(Event::weight).sum();
        int draw = new Random(seed + quarter).nextInt(total) + 1;
        int upper = 0;
        Event selected = null;
        for (Event event : eligible) {
            if (event.weight() > 0) {
                var candidate = new Candidate(event.title(), condition(event, state),
                        event.weight(), upper + 1, upper + event.weight());
                candidates.add(candidate);
                upper = candidate.last();
                if (candidate.contains(draw)) {
                    selected = event;
                }
            }
        }
        candidates.add(new Candidate("无事件", "保留空档", EMPTY_WEIGHT, upper + 1, total));
        return new EventTrigger(quarter, Kind.WEIGHTED, selected,
                "按事件编号排列候选项，抽签数落入哪个区间，就选中对应结果。",
                candidates, draw, total);
    }

    private String condition(Event event, Snapshot state) {
        StringJoiner conditions = new StringJoiner("，");
        if (event.condition() != null) {
            var condition = event.condition();
            conditions.add(condition.description() + "（当时 " + state.value(condition.metric()) + "）");
        }
        if (event.requiresPolicy() != null) {
            conditions.add("已实施" + policyNames.get(event.requiresPolicy()));
        }
        if (event.unlessPolicy() != null) {
            conditions.add("未实施" + policyNames.get(event.unlessPolicy()));
        }
        if (event.scenario() != null) {
            conditions.add(event.scenario().name);
        }
        if (event.fromQuarter() > 0) {
            conditions.add("Q" + event.fromQuarter() + " 起");
        }
        return conditions.length() == 0 ? "常规事件" : conditions.toString();
    }
}
