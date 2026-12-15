package br.com.seudominio.florescue.rescue;

import br.com.seudominio.florescue.domain.FlowerItem;
import br.com.seudominio.perishrescue.business.rescue.RescueContext;
import br.com.seudominio.perishrescue.business.rescue.RescueRule;
import br.com.seudominio.perishrescue.core.validation.ValidationError;
import br.com.seudominio.perishrescue.domain.entities.Offerer;

import org.hibernate.Hibernate;

import java.time.Duration;
import java.time.LocalTime;
import java.util.Optional;

/**
 * Cut flowers must be picked up on the day they are reserved, so they can only
 * be reserved while there is still time to collect them before the shop
 * closes (hot spot 3). Potted plants and arrangements are not affected.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public class PickupBeforeClosingRule implements RescueRule {

    private final Duration margin;

    public PickupBeforeClosingRule(Duration margin) {
        if (margin == null || margin.isNegative()) {
            throw new IllegalArgumentException("margin must be zero or positive");
        }
        this.margin = margin;
    }

    @Override
    public Optional<ValidationError> check(RescueContext context) {
        boolean cutFlower = Hibernate.unproxy(context.offer().getResource()) instanceof FlowerItem item
                && item.isCutFlower();
        if (!cutFlower) {
            return Optional.empty();
        }
        Offerer offerer = context.offer().getResource().getOfferer();
        LocalTime closing = offerer.getClosingTime();
        LocalTime now = context.now().toLocalTime();
        boolean timeLeft = now.isBefore(closing) && !Duration.between(now, closing).minus(margin).isNegative();
        if (timeLeft) {
            return Optional.empty();
        }
        return Optional.of(new ValidationError(
                String.format("cut flowers must be reserved at least %d minutes before closing (%s)",
                        margin.toMinutes(), closing),
                "offerId", context.offer().getId(), "TOO_CLOSE_TO_CLOSING"));
    }
}
