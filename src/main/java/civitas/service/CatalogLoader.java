package civitas.service;

import civitas.model.Catalog;
import civitas.model.Metric;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.HashSet;
import java.util.Objects;

public final class CatalogLoader {
    public static final int CURRENT_VERSION = 2;
    private CatalogLoader() {}

    public static Catalog load(int version) {
        String file = switch (version) {
            case 1 -> "/catalog-v1.json";
            case CURRENT_VERSION -> "/catalog.json";
            default -> throw new IllegalArgumentException("未知配置版本 " + version);
        };
        try (var stream = CatalogLoader.class.getResourceAsStream(file)) {
            Catalog catalog = new ObjectMapper().readValue(Objects.requireNonNull(stream), Catalog.class);
            var ids = new HashSet<String>();
            for (var policy : catalog.policies()) {
                if (!ids.add(policy.id()) || policy.cost().signum() < 0 || policy.upkeep().signum() < 0
                        || policy.delay() < 0 || policy.duration() < 0
                        || policy.duration() == 0 && (policy.delay() != 0 || policy.upkeep().signum() != 0)) {
                    throw new IllegalArgumentException("政策配置错误 " + policy.id());
                }
                check(policy.immediate());
                check(policy.periodic());
                check(policy.onStart());
            }
            var policyIds = java.util.Set.copyOf(ids);
            for (var policy : catalog.policies()) {
                if (policy.excludes() != null && !policyIds.contains(policy.excludes())) {
                    throw new IllegalArgumentException("未知互斥政策 " + policy.excludes());
                }
            }
            for (var event : catalog.events()) {
                if (event.requiresPolicy() != null && !policyIds.contains(event.requiresPolicy())
                        || event.unlessPolicy() != null && !policyIds.contains(event.unlessPolicy())) {
                    throw new IllegalArgumentException("事件引用未知政策 " + event.id());
                }
                if (!ids.add(event.id()) || event.options().size() < 2 || event.weight() < 0
                        || event.options().stream().noneMatch(o -> o.cost().signum() == 0)) {
                    throw new IllegalArgumentException("事件配置错误 " + event.id());
                }
                var options = new HashSet<String>();
                for (var option : event.options()) {
                    if (!options.add(option.id()) || option.cost().signum() < 0
                            || option.followUp() != null && catalog.events().stream()
                                    .noneMatch(e -> e.id().equals(option.followUp()))) {
                        throw new IllegalArgumentException("选项配置错误 " + event.id());
                    }
                    check(option.effect());
                }
            }
            return catalog;
        } catch (IOException ex) {
            throw new IllegalStateException("无法读取 " + file, ex);
        }
    }

    private static void check(Catalog.Effect effect) {
        if (effect == null) {
            return;
        }
        for (Metric metric : effect.metrics().keySet()) {
            if (metric == Metric.DEBT || metric == Metric.TREASURY || metric == Metric.SUPPORT) {
                throw new IllegalArgumentException("不可直接修改 " + metric);
            }
        }
    }
}
