package br.com.seudominio.pharmarescue.strategy;

import br.com.seudominio.perishrescue.business.strategy.SurplusContext;
import br.com.seudominio.perishrescue.business.strategy.SurplusDecision;
import br.com.seudominio.perishrescue.business.strategy.SurplusDestinationStrategy;
import br.com.seudominio.perishrescue.core.percentage.Percentage;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * PharmaRescue's surplus destination: while there are still weeks left, show
 * the medicine with priority instead of cutting the price; in the last weeks,
 * raise the discount step by step up to a cap, then keep it prioritized.
 *
 * <p>Unlike the other instances, a medicine is never sent to donation here:
 * donating medicines has its own legal requirements, outside this platform.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public class PriorityFirstStrategy implements SurplusDestinationStrategy {

    private final BigDecimal step;
    private final BigDecimal maxDiscount;
    private final long discountWeeks;

    public PriorityFirstStrategy(double step, double maxDiscount, long discountWeeks) {
        this.step = Percentage.of(step).value();
        this.maxDiscount = Percentage.of(maxDiscount).value();
        this.discountWeeks = discountWeeks;
    }

    @Override
    public SurplusDecision decide(SurplusContext context) {
        if (!context.window().isWithin(discountWeeks)) {
            return SurplusDecision.prioritize();
        }
        BigDecimal current = context.currentDiscount() == null ? BigDecimal.ZERO : context.currentDiscount().value();
        if (current.compareTo(maxDiscount) >= 0) {
            return SurplusDecision.prioritize();
        }
        BigDecimal next = current.add(step).min(maxDiscount).setScale(2, RoundingMode.HALF_UP);
        return SurplusDecision.additionalDiscount(Percentage.of(next));
    }
}
