package civitas.model;

import civitas.model.Catalog.Event;
import java.util.List;

/** 记录季度开始时的筛选结果，后续决策不会改变当时的候选范围。 */
public record EventTrigger(int quarter, Kind kind, Event event, String reason,
                           List<Candidate> candidates, int draw, int totalWeight) {
    public enum Kind { CHAIN, TIMED, WEIGHTED }

    public record Candidate(String title, String condition, int weight, int first, int last) {
        public boolean contains(int draw) {
            return first <= draw && draw <= last;
        }
    }

    public EventTrigger {
        candidates = List.copyOf(candidates);
    }

    public String title() {
        return event == null ? "无事件" : event.title();
    }
}
