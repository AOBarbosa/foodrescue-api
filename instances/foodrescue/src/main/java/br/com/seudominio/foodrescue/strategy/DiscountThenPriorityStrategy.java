package br.com.seudominio.foodrescue.strategy;

import br.com.seudominio.perishrescue.business.strategy.SurplusContext;
import br.com.seudominio.perishrescue.business.strategy.SurplusDecision;
import br.com.seudominio.perishrescue.business.strategy.SurplusDestinationStrategy;
import br.com.seudominio.perishrescue.core.percentage.Percentage;
import br.com.seudominio.perishrescue.domain.enums.RecommendationType;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * FoodRescue's {@link SurplusDestinationStrategy}: deepen the discount by a fixed
 * step while there is headroom under the maximum discount; once there is not,
 * make the resource available with priority; and, if
 * {@code foodrescue.surplus.donate-when-exhausted} is enabled, suggest a
 * donation when the priority exposure did not solve the surplus either.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public class DiscountThenPriorityStrategy implements SurplusDestinationStrategy {

    private final BigDecimal step;
    private final BigDecimal maxDiscount;
    private final boolean donateWhenExhausted;

    /**
     * Constructor.
     *
     * @param step        percentage points added to the current discount
     * @param maxDiscount ceiling for the total discount
     */
    public DiscountThenPriorityStrategy(double step, double maxDiscount) {
        this(step, maxDiscount, false);
    }

    /**
     * Constructor.
     *
     * @param step                percentage points added to the current discount
     * @param maxDiscount         ceiling for the total discount
     * @param donateWhenExhausted whether to suggest a donation after a priority exposure
     */
    public DiscountThenPriorityStrategy(
            double step,
            double maxDiscount,
            boolean donateWhenExhausted) {
        this.step = Percentage.of(step).value();
        this.maxDiscount = Percentage.of(maxDiscount).value();
        this.donateWhenExhausted = donateWhenExhausted;
    }

    @Override
    public SurplusDecision decide(SurplusContext context) {
        BigDecimal current = context.currentDiscount().value();
        BigDecimal headroom = maxDiscount.subtract(current);

        if (headroom.signum() <= 0) {
            boolean alreadyPrioritized = context.previousType() == RecommendationType.SURPLUS_DESTINATION;
            return donateWhenExhausted && alreadyPrioritized ? SurplusDecision.donate() : SurplusDecision.prioritize();
        }

        BigDecimal total = current.add(step).min(maxDiscount).setScale(2, RoundingMode.HALF_UP);
        return SurplusDecision.additionalDiscount(Percentage.of(total));
    }
}
