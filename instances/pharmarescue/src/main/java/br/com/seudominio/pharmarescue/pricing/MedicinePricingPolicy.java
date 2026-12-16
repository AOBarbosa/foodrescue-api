package br.com.seudominio.pharmarescue.pricing;

import br.com.seudominio.perishrescue.business.pricing.PricingContext;
import br.com.seudominio.perishrescue.business.pricing.PricingPolicy;
import br.com.seudominio.perishrescue.core.percentage.Percentage;
import br.com.seudominio.perishrescue.domain.entities.PerishableResource;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * PharmaRescue's pricing (hot spot 2): a continuous curve, not steps, plus a
 * clearance bonus for large batches.
 *
 * <ul>
 *   <li><b>time curve</b>: the discount grows linearly from 0% with
 *       {@value #CURVE_DAYS} days or more until the deadline to
 *       {@value #CURVE_MAX}% at the deadline. A medicine with 90 days left
 *       gets 10%, with 30 days left 30%;</li>
 *   <li><b>large batch</b>: {@value #LARGE_BATCH_BONUS} extra points while the
 *       stock holds {@value #LARGE_BATCH_UNITS} units or more, so the
 *       pharmacy clears a big batch before it piles up near the deadline.</li>
 * </ul>
 *
 * <p>Food and flowers jump between fixed steps and ignore how much is in
 * stock; this policy changes a little every day and reads the stock.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Component
public class MedicinePricingPolicy implements PricingPolicy {

    static final long CURVE_DAYS = 120;
    static final long CURVE_MAX = 40;
    static final long LARGE_BATCH_UNITS = 30;
    static final long LARGE_BATCH_BONUS = 10;

    private static final BigDecimal MINUTES_IN_CURVE = BigDecimal.valueOf(Duration.ofDays(CURVE_DAYS).toMinutes());

    @Override
    public Percentage discountFor(PricingContext context) {
        BigDecimal discount = timeCurve(context.resource(), context.now());
        if (context.resource().getStockQuantity() >= LARGE_BATCH_UNITS) {
            discount = discount.add(BigDecimal.valueOf(LARGE_BATCH_BONUS));
        }
        return Percentage.of(discount.setScale(2, RoundingMode.HALF_UP));
    }

    /** {@value #CURVE_MAX}% times the share of the curve already gone, from 0 to {@value #CURVE_MAX}. */
    static BigDecimal timeCurve(PerishableResource resource, LocalDateTime now) {
        long minutesLeft = Math.max(Duration.between(now, resource.criticalDeadline(now)).toMinutes(), 0);
        BigDecimal left = BigDecimal.valueOf(minutesLeft).min(MINUTES_IN_CURVE);
        BigDecimal gone = BigDecimal.ONE.subtract(left.divide(MINUTES_IN_CURVE, 6, RoundingMode.HALF_UP));
        return gone.multiply(BigDecimal.valueOf(CURVE_MAX));
    }
}
