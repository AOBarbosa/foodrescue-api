package br.com.seudominio.florescue.strategy;

import br.com.seudominio.perishrescue.business.strategy.DiscountContext;
import br.com.seudominio.perishrescue.business.strategy.DiscountRecommendationStrategy;
import br.com.seudominio.perishrescue.core.percentage.Percentage;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

/**
 * FloRescue's discount suggestion: a share of the waste risk, plus a bonus
 * when the flower has a day or less of vase life left, capped at a maximum.
 * No surplus means no discount.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public class VaseLifeDiscountStrategy implements DiscountRecommendationStrategy {

    static final Duration LAST_DAY = Duration.ofDays(1);

    private final BigDecimal riskFactor;
    private final BigDecimal urgencyBonus;
    private final BigDecimal maxDiscount;

    public VaseLifeDiscountStrategy(double riskFactor, double urgencyBonus, double maxDiscount) {
        this.riskFactor = BigDecimal.valueOf(riskFactor);
        this.urgencyBonus = BigDecimal.valueOf(urgencyBonus);
        this.maxDiscount = Percentage.of(maxDiscount).value();
    }

    @Override
    public Percentage suggest(DiscountContext context) {
        if (context.expectedSurplus() <= 0) {
            return Percentage.of(BigDecimal.ZERO);
        }
        BigDecimal suggested = context.riskPercentage().value().multiply(riskFactor);
        if (isLastDay(context)) {
            suggested = suggested.add(urgencyBonus);
        }
        return Percentage.of(suggested.min(maxDiscount).setScale(2, RoundingMode.HALF_UP));
    }

    private boolean isLastDay(DiscountContext context) {
        return context.window().remaining().compareTo(LAST_DAY) <= 0
                || (context.daysUntilExpiration() != null && context.daysUntilExpiration() <= 1);
    }
}
