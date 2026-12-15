package br.com.seudominio.pharmarescue.rescue;

import br.com.seudominio.perishrescue.business.rescue.RescueContext;
import br.com.seudominio.perishrescue.business.rescue.RescueRule;
import br.com.seudominio.perishrescue.core.validation.ValidationError;
import br.com.seudominio.pharmarescue.domain.MedicineItem;

import org.hibernate.Hibernate;

import java.util.Optional;

/**
 * A red-stripe medicine is only rescued with a prescription (hot spot 3): the
 * beneficiary sends its number in the reservation's {@code attributes}, under
 * {@value #PRESCRIPTION_ATTRIBUTE}. The pharmacy checks the paper prescription
 * at the pickup. Over-the-counter medicines are not affected.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public class PrescriptionRequiredRule implements RescueRule {

    /** The reservation attribute that carries the prescription number. */
    public static final String PRESCRIPTION_ATTRIBUTE = "prescriptionNumber";

    @Override
    public Optional<ValidationError> check(RescueContext context) {
        boolean needsPrescription = Hibernate.unproxy(context.offer().getResource()) instanceof MedicineItem item
                && item.requiresPrescription();
        Object prescription = context.attributes().get(PRESCRIPTION_ATTRIBUTE);
        if (!needsPrescription || (prescription != null && !prescription.toString().isBlank())) {
            return Optional.empty();
        }
        return Optional.of(new ValidationError(
                "this medicine needs a prescription: send its number in attributes."
                        + PRESCRIPTION_ATTRIBUTE,
                "attributes." + PRESCRIPTION_ATTRIBUTE, prescription, "PRESCRIPTION_REQUIRED"));
    }
}
