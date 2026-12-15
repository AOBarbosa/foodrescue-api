package br.com.seudominio.florescue.strategy;

import br.com.seudominio.perishrescue.business.strategy.SurplusContext;
import br.com.seudominio.perishrescue.business.strategy.SurplusDecision;
import br.com.seudominio.perishrescue.business.strategy.SurplusDestinationStrategy;
import br.com.seudominio.perishrescue.core.percentage.Percentage;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * FloRescue's surplus destination: raise the discount step by step up to a
 * limit, then send what is left to donation (hospitals, care homes).
 *
 * <p>Unlike FoodRescue, there is no priority-exposure phase: a flower close
 * to wilting does not sell better for being highlighted, but it can still
 * brighten a hospital room.</p>
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public class DonateFirstStrategy implements SurplusDestinationStrategy {

    private final BigDecimal step;
    private final BigDecimal donateFrom;

    public DonateFirstStrategy(double step, double donateFrom) {
        this.step = Percentage.of(step).value();
        this.donateFrom = Percentage.of(donateFrom).value();
    }

    @Override
    public SurplusDecision decide(SurplusContext context) {
        BigDecimal current = context.currentDiscount() == null ? BigDecimal.ZERO : context.currentDiscount().value();
        if (current.compareTo(donateFrom) >= 0) {
            return SurplusDecision.donate();
        }
        BigDecimal next = current.add(step).min(donateFrom).setScale(2, RoundingMode.HALF_UP);
        return SurplusDecision.additionalDiscount(Percentage.of(next));
    }
}
