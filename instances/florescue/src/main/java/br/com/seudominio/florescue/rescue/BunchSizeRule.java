package br.com.seudominio.florescue.rescue;

import br.com.seudominio.florescue.domain.FlowerItem;
import br.com.seudominio.perishrescue.business.rescue.RescueContext;
import br.com.seudominio.perishrescue.business.rescue.RescueRule;
import br.com.seudominio.perishrescue.core.validation.ValidationError;

import org.hibernate.Hibernate;

import java.util.Optional;

/**
 * Cut flowers are rescued in whole bunches: the quantity reserved must be a
 * multiple of the bunch size (hot spot 3). Potted plants and arrangements are
 * single units and are not affected.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public class BunchSizeRule implements RescueRule {

    private final int stemsPerBunch;

    public BunchSizeRule(int stemsPerBunch) {
        if (stemsPerBunch <= 0) {
            throw new IllegalArgumentException("stemsPerBunch must be positive");
        }
        this.stemsPerBunch = stemsPerBunch;
    }

    @Override
    public Optional<ValidationError> check(RescueContext context) {
        boolean cutFlower = Hibernate.unproxy(context.offer().getResource()) instanceof FlowerItem item
                && item.isCutFlower();
        if (!cutFlower || context.quantity() % stemsPerBunch == 0) {
            return Optional.empty();
        }
        return Optional.of(new ValidationError(
                String.format("cut flowers are rescued in bunches of %d stems", stemsPerBunch),
                "quantity", context.quantity(), "BUNCH_SIZE_REQUIRED"));
    }
}
