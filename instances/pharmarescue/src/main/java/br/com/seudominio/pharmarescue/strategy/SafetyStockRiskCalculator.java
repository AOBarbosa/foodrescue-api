package br.com.seudominio.pharmarescue.strategy;

import br.com.seudominio.perishrescue.business.risk.RiskCalculator;
import br.com.seudominio.perishrescue.core.percentage.Percentage;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * PharmaRescue's waste risk: only the units left over <b>above a safety
 * stock</b> count as surplus. A pharmacy keeps a few units of each medicine
 * on purpose, so a customer with a prescription is never turned away; those
 * units are not waste even if they are not sold in the window.
 *
 * <p>Food and flowers count every leftover unit as lost.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public class SafetyStockRiskCalculator implements RiskCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final int safetyStock;

    public SafetyStockRiskCalculator(int safetyStock) {
        if (safetyStock < 0) {
            throw new IllegalArgumentException("safetyStock must be zero or positive");
        }
        this.safetyStock = safetyStock;
    }

    @Override
    public int expectedSurplus(int stockQuantity, int predictedQuantity) {
        return Math.max(stockQuantity - predictedQuantity - safetyStock, 0);
    }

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
