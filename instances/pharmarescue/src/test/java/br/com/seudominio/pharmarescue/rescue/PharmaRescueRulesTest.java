package br.com.seudominio.pharmarescue.rescue;

import br.com.seudominio.perishrescue.business.rescue.RescueContext;
import br.com.seudominio.perishrescue.core.validation.ValidationError;
import br.com.seudominio.perishrescue.domain.entities.Beneficiary;
import br.com.seudominio.perishrescue.domain.entities.Offer;
import br.com.seudominio.perishrescue.domain.entities.Offerer;
import br.com.seudominio.pharmarescue.domain.MedicineItem;
import br.com.seudominio.pharmarescue.domain.Stripe;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PharmaRescueRulesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);

    private final Beneficiary beneficiary = new Beneficiary();

    private static Offer offerOf(Stripe stripe, String activeIngredient) {
        Offerer offerer = Offerer.builder().businessHours(LocalTime.of(8, 0), LocalTime.of(22, 0)).build();
        MedicineItem item = MedicineItem.builder().offerer(offerer).build();
        item.setStripe(stripe);
        item.setActiveIngredient(activeIngredient);
        Offer offer = Offer.builder().resource(item).build();
        offer.setId(900L);
        return offer;
    }

    private RescueContext context(Stripe stripe, Map<String, Object> attributes) {
        return new RescueContext(offerOf(stripe, "amoxicilina"), beneficiary, 1, NOW, attributes,
                (id, from, to) -> 0);
    }

    private static String code(java.util.Optional<ValidationError> error) {
        return error.map(ValidationError::code).orElse(null);
    }

    @Test
    void aRedStripeMedicineNeedsThePrescriptionNumber() {
        PrescriptionRequiredRule rule = new PrescriptionRequiredRule();
        Map<String, Object> blank = new HashMap<>();
        blank.put(PrescriptionRequiredRule.PRESCRIPTION_ATTRIBUTE, "  ");

        assertThat(code(rule.check(context(Stripe.RED, Map.of())))).isEqualTo("PRESCRIPTION_REQUIRED");
        assertThat(code(rule.check(context(Stripe.RED, blank)))).isEqualTo("PRESCRIPTION_REQUIRED");
        assertThat(rule.check(context(Stripe.RED,
                Map.of(PrescriptionRequiredRule.PRESCRIPTION_ATTRIBUTE, "RX-2026-0042")))).isEmpty();
    }

    @Test
    void overTheCounterMedicinesNeedNoPrescription() {
        assertThat(new PrescriptionRequiredRule().check(context(Stripe.FREE, Map.of()))).isEmpty();
    }

    @Test
    void onlyOneOpenReservationPerActiveIngredient() {
        String[] asked = new String[1];
        OnePerActiveIngredientRule oneHeld = new OnePerActiveIngredientRule((id, ingredient) -> {
            asked[0] = ingredient;
            return 1;
        });
        OnePerActiveIngredientRule noneHeld = new OnePerActiveIngredientRule((id, ingredient) -> 0);

        assertThat(code(oneHeld.check(context(Stripe.FREE, Map.of()))))
                .isEqualTo("ACTIVE_INGREDIENT_ALREADY_RESERVED");
        assertThat(asked[0]).isEqualTo("amoxicilina");
        assertThat(noneHeld.check(context(Stripe.FREE, Map.of()))).isEmpty();
    }
}
