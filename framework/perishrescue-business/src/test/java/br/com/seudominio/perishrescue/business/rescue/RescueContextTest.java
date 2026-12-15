package br.com.seudominio.perishrescue.business.rescue;

import br.com.seudominio.perishrescue.domain.entities.Beneficiary;
import br.com.seudominio.perishrescue.domain.entities.Offer;
import br.com.seudominio.perishrescue.domain.entities.Offerer;
import br.com.seudominio.perishrescue.domain.testsupport.TestResource;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RescueContextTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 18, 15, 0);

    private final Beneficiary beneficiary = beneficiary();
    private final Offer offer = offerOfOffererOpenFrom(LocalTime.of(7, 0), LocalTime.of(20, 0));

    private static Beneficiary beneficiary() {
        Beneficiary b = new Beneficiary();
        b.setId(50L);
        return b;
    }

    private static Offer offerOfOffererOpenFrom(LocalTime opening, LocalTime closing) {
        Offerer offerer = Offerer.builder().businessHours(opening, closing).build();
        Offer offer = Offer.builder().resource(TestResource.builder().offerer(offerer).build()).build();
        offer.setId(700L);
        return offer;
    }

    @Test
    void attributesWithANullValueAreDroppedInsteadOfFailing() {
        Map<String, Object> sent = new java.util.HashMap<>();
        sent.put("transport", null);
        sent.put("bucket", "WATER");

        RescueContext context = new RescueContext(offer, beneficiary, 1, NOW, sent, (id, from, to) -> 0);

        assertThat(context.attributes()).containsOnlyKeys("bucket");
        assertThat(new RescueContext(offer, beneficiary, 1, NOW, null, (id, from, to) -> 0).attributes()).isEmpty();
    }
}
