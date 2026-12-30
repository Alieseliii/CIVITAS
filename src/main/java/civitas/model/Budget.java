package civitas.model;

import java.math.BigDecimal;

public record Budget(BigDecimal revenue, BigDecimal service, BigDecimal relief,
                     BigDecimal interest, BigDecimal upkeep, BigDecimal decisionCost,
                     BigDecimal borrowed, BigDecimal repaid) {
    public BigDecimal spending() {
        return service.add(relief).add(interest).add(upkeep).add(decisionCost);
    }
}
