package civitas.model;

import static civitas.model.Metric.*;

public enum GroupId {
    WORKERS("劳动者", .35, 1.2, UNEMPLOYMENT),
    OWNERS("企业主", .10, 1.5, ECONOMY),
    EXPERTS("知识群体", .15, 1.1, EDUCATION),
    CIVIL("公务体系", .10, 1.3, STABILITY),
    FARMERS("农业人口", .15, .9, ENVIRONMENT),
    RETIREES("退休人口", .15, .8, HEALTH);

    public final String label;
    public final double weight;
    public final double influence;
    public final Metric concern;

    GroupId(String label, double weight, double influence, Metric concern) {
        this.label = label;
        this.weight = weight;
        this.influence = influence;
        this.concern = concern;
    }
}
