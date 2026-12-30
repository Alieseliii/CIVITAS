package civitas.engine;

import civitas.model.Budget;
import civitas.model.Snapshot;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static civitas.model.Metric.*;
import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.valueOf;

final class FiscalEngine {
    record Result(BigDecimal treasury, BigDecimal debt, Budget budget) {}

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    Result settle(Snapshot state, BigDecimal upkeep, BigDecimal decisionCost) {
        BigDecimal population = valueOf(state.value(POPULATION));
        BigDecimal unemployment = valueOf(state.value(UNEMPLOYMENT));
        BigDecimal revenue = money(population.multiply(valueOf(.04))
                .multiply(valueOf(state.value(ECONOMY)).divide(valueOf(50)))
                .multiply(valueOf(state.value(TAX_RATE)).divide(valueOf(20)))
                .multiply(BigDecimal.ONE.subtract(unemployment.movePointLeft(2))));
        BigDecimal service = money(population.multiply(valueOf(.025)));
        BigDecimal relief = money(population.multiply(unemployment).multiply(valueOf(.001)));
        BigDecimal interest = money(state.debt().movePointLeft(2));
        BigDecimal balance = state.treasury().add(revenue).subtract(service)
                .subtract(relief).subtract(interest).subtract(upkeep);
        BigDecimal borrowed = balance.negate().max(ZERO);
        BigDecimal repaid = money(balance.subtract(valueOf(100)).max(ZERO)
                .multiply(valueOf(.25))).min(state.debt());
        Budget budget = new Budget(revenue, service, relief, interest, upkeep,
                decisionCost, borrowed, repaid);
        return new Result(balance.add(borrowed).subtract(repaid),
                state.debt().add(borrowed).subtract(repaid), budget);
    }
}
