package civitas.model;

public enum Metric {
    TREASURY("财政储备", "亿"), DEBT("国家债务", "亿"), POPULATION("人口", "万"),
    ECONOMY("经济发展", ""), UNEMPLOYMENT("失业率", "%"), STABILITY("社会稳定", ""),
    SUPPORT("公众支持", ""), EDUCATION("教育", ""), HEALTH("医疗", ""),
    ENVIRONMENT("环境", ""), INFRASTRUCTURE("基础设施", ""), INEQUALITY("收入差距", ""),
    TAX_RATE("综合税率", "%");

    public final String label;
    public final String unit;

    Metric(String label, String unit) {
        this.label = label;
        this.unit = unit;
    }
}
