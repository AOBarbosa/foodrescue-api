package br.com.seudominio.florescue.pricing;

import br.com.seudominio.perishrescue.business.pricing.PricingContext;
import br.com.seudominio.perishrescue.business.pricing.PricingPolicy;
import br.com.seudominio.perishrescue.core.percentage.Percentage;
import br.com.seudominio.perishrescue.domain.entities.PerishableResource;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * FloRescue's pricing (hot spot 2): a flower loses value as its vase life
 * runs out, counted from the day it was cut.
 *
 * <p>Two discounts are computed separately and the larger one wins:</p>
 * <ul>
 *   <li><b>vase life used</b>: 20% once half of the vase life has gone,
 *       40% at three quarters and 60% at 90%. Using the share of the life,
 *       instead of fixed days, works for a rose that lasts 5 days and for a
 *       potted plant that lasts 30;</li>
 *   <li><b>after a holiday</b>: 50% on the day after a {@link FlowerHolidays
 *       flower holiday}, when shops are left with the stock bought for the peak.</li>
 * </ul>
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@Component
public class FlowerPricingPolicy implements PricingPolicy {

    static final Percentage NO_DISCOUNT = Percentage.of(0);
    static final Percentage HALF_LIFE_DISCOUNT = Percentage.of(20);
    static final Percentage THREE_QUARTERS_LIFE_DISCOUNT = Percentage.of(40);
    static final Percentage END_OF_LIFE_DISCOUNT = Percentage.of(60);
    static final Percentage AFTER_HOLIDAY_DISCOUNT = Percentage.of(50);

    @Override
    public Percentage discountFor(PricingContext context) {
        Percentage byLife = vaseLifeDiscount(context.resource(), context.now());
        Percentage byHoliday = holidayDiscount(context.now());
        return byLife.value().compareTo(byHoliday.value()) >= 0 ? byLife : byHoliday;
    }

    private Percentage vaseLifeDiscount(PerishableResource resource, LocalDateTime now) {
        double used = shareOfLifeUsed(resource, now);
        if (used >= 0.9) {
            return END_OF_LIFE_DISCOUNT;
        }
        if (used >= 0.75) {
            return THREE_QUARTERS_LIFE_DISCOUNT;
        }
        if (used >= 0.5) {
            return HALF_LIFE_DISCOUNT;
        }
        return NO_DISCOUNT;
    }

    private Percentage holidayDiscount(LocalDateTime now) {
        return FlowerHolidays.isDayAfterHoliday(now.toLocalDate()) ? AFTER_HOLIDAY_DISCOUNT : NO_DISCOUNT;
    }

    /**
     * The share of the flower's life already gone, from its harvest to its
     * critical deadline: 0 at the harvest, 1 at the deadline or after it.
     */
    static double shareOfLifeUsed(PerishableResource resource, LocalDateTime now) {
        LocalDateTime start = resource.lifecycleStart();
        LocalDateTime deadline = resource.criticalDeadline(now);
        long total = Duration.between(start, deadline).toMinutes();
        if (total <= 0) {
            return 1.0;
        }
        long elapsed = Duration.between(start, now).toMinutes();
        return Math.max(0.0, Math.min(1.0, (double) elapsed / total));
    }
}
