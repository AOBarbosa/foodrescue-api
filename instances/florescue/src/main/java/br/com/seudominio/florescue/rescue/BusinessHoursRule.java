package br.com.seudominio.florescue.rescue;

import br.com.seudominio.perishrescue.business.rescue.RescueContext;
import br.com.seudominio.perishrescue.business.rescue.RescueRule;
import br.com.seudominio.perishrescue.core.validation.ValidationError;
import br.com.seudominio.perishrescue.domain.entities.Offerer;

import java.time.LocalTime;
import java.util.Optional;

/**
 * Flowers can only be reserved while the shop is open (hot spot 3).
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public class BusinessHoursRule implements RescueRule {

    @Override
    public Optional<ValidationError> check(RescueContext context) {
        Offerer offerer = context.offer().getResource().getOfferer();
        LocalTime time = context.now().toLocalTime();
        boolean open = !time.isBefore(offerer.getOpeningTime()) && time.isBefore(offerer.getClosingTime());
        if (open) {
            return Optional.empty();
        }
        return Optional.of(new ValidationError(
                String.format("flowers can only be reserved during business hours (%s-%s)",
                        offerer.getOpeningTime(), offerer.getClosingTime()),
                "offerId", context.offer().getId(), "OUTSIDE_BUSINESS_HOURS"));
    }
}
