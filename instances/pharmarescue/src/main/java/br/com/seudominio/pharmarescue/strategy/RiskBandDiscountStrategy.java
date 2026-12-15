package br.com.seudominio.pharmarescue.strategy;

import br.com.seudominio.perishrescue.business.strategy.DiscountContext;
import br.com.seudominio.perishrescue.business.strategy.DiscountRecommendationStrategy;
import br.com.seudominio.perishrescue.core.percentage.Percentage;

/**
 * PharmaRescue's discount suggestion: a fixed discount for each band of waste
 * risk, so the pharmacy sees the same few prices it can print on a shelf tag.
 *
 * <ul>
 *   <li>risk below 40%: {@value #LOW_DISCOUNT}%;</li>
 *   <li>risk from 40% to 70%: {@value #MEDIUM_DISCOUNT}%;</li>
 *   <li>risk of 70% or more: {@value #HIGH_DISCOUNT}%.</li>
 * </ul>
 *
 * <p>No surplus means no discount. Food and flowers turn the risk into a
 * proportional discount plus a time bonus.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public class RiskBandDiscountStrategy implements DiscountRecommendationStrategy {

    static final int MEDIUM_RISK_FROM = 40;
    static final int HIGH_RISK_FROM = 70;
    static final int LOW_DISCOUNT = 10;
    static final int MEDIUM_DISCOUNT = 20;
    static final int HIGH_DISCOUNT = 35;

    @Override
    public Percentage suggest(DiscountContext context) {
        if (context.expectedSurplus() <= 0) {
            return Percentage.of(0);
        }
        double risk = context.riskPercentage().value().doubleValue();
        if (risk >= HIGH_RISK_FROM) {
            return Percentage.of(HIGH_DISCOUNT);
        }
        if (risk >= MEDIUM_RISK_FROM) {
            return Percentage.of(MEDIUM_DISCOUNT);
        }
        return Percentage.of(LOW_DISCOUNT);
    }
}
