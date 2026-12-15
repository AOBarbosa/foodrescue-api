package br.com.seudominio.foodrescue.pricing;

import br.com.seudominio.foodrescue.domain.FoodItem;
import br.com.seudominio.perishrescue.business.pricing.PricingContext;
import br.com.seudominio.perishrescue.business.pricing.PricingPolicy;
import br.com.seudominio.perishrescue.core.percentage.Percentage;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * FoodRescue's implementation of <b>hot spot 2</b> (pricing and liquidation):
 *
 * <ul>
 *   <li>surprise bags always get a fixed 75% off;</li>
 *   <li>other items get a regressive discount by the time left until the
 *       item's critical deadline (the offerer's closing time, or the
 *       expiration if earlier): 30% off from 4 hours before, 70% off from
 *       1 hour before.</li>
 * </ul>
 *
 * <p>The framework ships no pricing policy: every instance must provide its
 * own {@link PricingPolicy} bean.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Component
public class FoodItemPricingPolicy implements PricingPolicy {

    static final Percentage SURPRISE_BAG_DISCOUNT = Percentage.of(75);
    static final Percentage LAST_HOUR_DISCOUNT = Percentage.of(70);
    static final Percentage LAST_HOURS_DISCOUNT = Percentage.of(30);
    static final Percentage NO_DISCOUNT = Percentage.of(0);

    static final Duration LAST_HOUR = Duration.ofHours(1);
    static final Duration LAST_HOURS = Duration.ofHours(4);

    @Override
    public Percentage discountFor(PricingContext context) {
        if (Hibernate.unproxy(context.resource()) instanceof FoodItem item && item.isSurpriseBag()) {
            return SURPRISE_BAG_DISCOUNT;
        }
        Duration remaining = Duration.between(context.now(), context.resource().criticalDeadline(context.now()));
        if (remaining.compareTo(LAST_HOUR) <= 0) {
            return LAST_HOUR_DISCOUNT;
        }
        if (remaining.compareTo(LAST_HOURS) <= 0) {
            return LAST_HOURS_DISCOUNT;
        }
        return NO_DISCOUNT;
    }
}
