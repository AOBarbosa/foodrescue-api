package br.com.seudominio.foodrescue.strategy;

import br.com.seudominio.perishrescue.business.strategy.DiscountContext;
import br.com.seudominio.perishrescue.business.strategy.DiscountRecommendationStrategy;
import br.com.seudominio.perishrescue.core.percentage.Percentage;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * FoodRescue's {@link DiscountRecommendationStrategy}: the suggestion is a fraction
 * of the waste risk, raised by a fixed bonus when time is running out, and
 * capped by a configured maximum.
 *
 * <pre>
 * sugest&atilde;o = risco &times; fator [+ b&ocirc;nus de urg&ecirc;ncia], limitado ao m&aacute;ximo
 * </pre>
 *
 * <p>The three inputs the use case must weigh are covered as follows: the
 * <em>risk</em> drives the base discount, the <em>remaining time</em> (of the forecast
 * window, in the instance's unit, or until expiration) drives the urgency bonus, and the <em>stock</em>
 * enters as a gate &mdash; a resource with no expected surplus gets no discount
 * at all, regardless of its risk.</p>
 *
 * @author Hugo Jose
 * @since 1.0.0
 */
public class RiskWeightedDiscountStrategy implements DiscountRecommendationStrategy {

    private static final int SCALE = 2;

    private final BigDecimal riskFactor;
    private final BigDecimal urgencyBonus;
    private final long urgentRemaining;
    private final BigDecimal maxDiscount;

    /**
     * Constructor.
     *
     * @param riskFactor   fraction of the risk that becomes discount (e.g. {@code 0.6} turns 80% risk into 48%)
     * @param urgencyBonus percentage points added when the resource is running out of time
     * @param urgentRemaining how much time left, in the forecast window's unit (hours for FoodRescue),
     *                        makes the resource urgent
     * @param maxDiscount  ceiling for any suggestion, so the formula can never give the resource away
     */
    public RiskWeightedDiscountStrategy(
            double riskFactor,
            double urgencyBonus,
            long urgentRemaining,
            double maxDiscount) {
        this.riskFactor = BigDecimal.valueOf(riskFactor);
        this.urgencyBonus = BigDecimal.valueOf(urgencyBonus);
        this.urgentRemaining = urgentRemaining;
        this.maxDiscount = Percentage.of(maxDiscount).value();
    }

    @Override
    public Percentage suggest(DiscountContext context) {
        if (context.expectedSurplus() <= 0) {
            return Percentage.of(BigDecimal.ZERO);
        }

        BigDecimal suggested = context.riskPercentage().value().multiply(riskFactor);
        if (isUrgent(context)) {
            suggested = suggested.add(urgencyBonus);
        }

        return Percentage.of(suggested.min(maxDiscount).setScale(SCALE, RoundingMode.HALF_UP));
    }

    /**
     * Returns the ceiling applied to every suggestion.
     *
     * @return the maximum discount percentage
     */
    public Percentage getMaxDiscount() {
        return Percentage.of(maxDiscount);
    }

    private boolean isUrgent(DiscountContext context) {
        return context.window().isWithin(urgentRemaining)
                || (context.daysUntilExpiration() != null && context.daysUntilExpiration() <= 1);
    }
}
