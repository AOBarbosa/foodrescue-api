package br.com.seudominio.florescue.strategy;

import br.com.seudominio.perishrescue.business.risk.RiskCalculator;
import br.com.seudominio.perishrescue.core.percentage.Percentage;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * FloRescue's waste risk: the share of the stock expected to be left over
 * when the vase life ends. A wilted flower cannot be sold at any price, so
 * every unit left over counts as lost.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public class SurplusShareRiskCalculator implements RiskCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    @Override
    public Percentage calculate(int stockQuantity, int predictedQuantity) {
        int surplus = expectedSurplus(stockQuantity, predictedQuantity);
        if (surplus == 0 || stockQuantity <= 0) {
            return Percentage.of(BigDecimal.ZERO);
        }
        BigDecimal share = BigDecimal.valueOf(surplus)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(stockQuantity), 2, RoundingMode.HALF_UP);
        return Percentage.of(share);
    }
}
