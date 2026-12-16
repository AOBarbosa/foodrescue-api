package br.com.seudominio.pharmarescue.rescue;

import br.com.seudominio.perishrescue.business.rescue.RescueContext;
import br.com.seudominio.perishrescue.business.rescue.RescueRule;
import br.com.seudominio.perishrescue.core.validation.ValidationError;
import br.com.seudominio.pharmarescue.domain.MedicineItem;

import org.hibernate.Hibernate;

import java.util.Optional;

/**
 * A beneficiary holds at most one open reservation per active ingredient
 * (hot spot 3): whoever already reserved dipyrone waits for the pickup before
 * reserving dipyrone again, from this or any other pharmacy. This avoids
 * stockpiling a medicine that others also need.
 *
 * <p>Food and flower rules count units or look at the clock; this one looks
 * at what the medicine is, through an attribute only the instance knows.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public class OnePerActiveIngredientRule implements RescueRule {

    private final OpenReservationsByIngredient openReservations;

    public OnePerActiveIngredientRule(OpenReservationsByIngredient openReservations) {
        this.openReservations = openReservations;
    }

    @Override
    public Optional<ValidationError> check(RescueContext context) {
        if (!(Hibernate.unproxy(context.offer().getResource()) instanceof MedicineItem item)) {
            return Optional.empty();
        }
        String ingredient = item.getActiveIngredient();
        if (openReservations.count(context.beneficiary().getId(), ingredient) == 0) {
            return Optional.empty();
        }
        return Optional.of(new ValidationError(
                String.format("there is already an open reservation for %s: pick it up first", ingredient),
                "offerId", context.offer().getId(), "ACTIVE_INGREDIENT_ALREADY_RESERVED"));
    }
}
