package br.com.seudominio.florescue.rescue;

import br.com.seudominio.florescue.domain.FlowerItem;
import br.com.seudominio.florescue.domain.FlowerType;
import br.com.seudominio.perishrescue.business.rescue.RescueContext;
import br.com.seudominio.perishrescue.business.rescue.RescueRule;
import br.com.seudominio.perishrescue.core.validation.ValidationError;
import br.com.seudominio.perishrescue.domain.entities.Beneficiary;
import br.com.seudominio.perishrescue.domain.entities.Offer;
import br.com.seudominio.perishrescue.domain.entities.Offerer;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FloRescueRulesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);

    private final Beneficiary beneficiary = new Beneficiary();

    /** An offer of the given flower type, in a shop open from 8:00 to 18:00. */
    private static Offer offerOf(FlowerType type) {
        Offerer offerer = Offerer.builder().businessHours(LocalTime.of(8, 0), LocalTime.of(18, 0)).build();
        FlowerItem item = FlowerItem.builder().offerer(offerer).build();
        item.setFlowerType(type);
        Offer offer = Offer.builder().resource(item).build();
        offer.setId(900L);
        return offer;
    }

    private RescueContext context(FlowerType type, int quantity, LocalDateTime now) {
        return new RescueContext(offerOf(type), beneficiary, quantity, now, Map.of(), (id, from, to) -> 0);
    }

    private static String code(RescueRule rule, RescueContext context) {
        return rule.check(context).map(ValidationError::code).orElse(null);
    }

    @Test
    void cutFlowersAreRescuedInWholeBunches() {
        RescueRule bunch = new BunchSizeRule(5);

        assertThat(bunch.check(context(FlowerType.CUT_FLOWER, 5, NOW))).isEmpty();
        assertThat(bunch.check(context(FlowerType.CUT_FLOWER, 10, NOW))).isEmpty();
        assertThat(code(bunch, context(FlowerType.CUT_FLOWER, 3, NOW))).isEqualTo("BUNCH_SIZE_REQUIRED");
        assertThat(code(bunch, context(FlowerType.CUT_FLOWER, 7, NOW))).isEqualTo("BUNCH_SIZE_REQUIRED");
    }

    @Test
    void pottedPlantsAndArrangementsAreSingleUnits() {
        RescueRule bunch = new BunchSizeRule(5);

        assertThat(bunch.check(context(FlowerType.POTTED_PLANT, 1, NOW))).isEmpty();
        assertThat(bunch.check(context(FlowerType.ARRANGEMENT, 2, NOW))).isEmpty();
    }

    @Test
    void cutFlowersMustLeaveTimeToBePickedUpBeforeClosing() {
        RescueRule beforeClosing = new PickupBeforeClosingRule(Duration.ofMinutes(60));

        assertThat(beforeClosing.check(context(FlowerType.CUT_FLOWER, 5, NOW))).isEmpty();
        assertThat(beforeClosing.check(context(FlowerType.CUT_FLOWER, 5, NOW.withHour(17).withMinute(0)))).isEmpty();
        assertThat(code(beforeClosing, context(FlowerType.CUT_FLOWER, 5, NOW.withHour(17).withMinute(1))))
                .isEqualTo("TOO_CLOSE_TO_CLOSING");
        assertThat(code(beforeClosing, context(FlowerType.CUT_FLOWER, 5, NOW.withHour(19))))
                .isEqualTo("TOO_CLOSE_TO_CLOSING");
    }

    @Test
    void theClosingMarginOnlyAppliesToCutFlowers() {
        RescueRule beforeClosing = new PickupBeforeClosingRule(Duration.ofMinutes(60));

        assertThat(beforeClosing.check(context(FlowerType.POTTED_PLANT, 1, NOW.withHour(17).withMinute(30)))).isEmpty();
    }

    @Test
    void reservationsOnlyWhileTheShopIsOpen() {
        RescueRule hours = new BusinessHoursRule();

        assertThat(hours.check(context(FlowerType.POTTED_PLANT, 1, NOW))).isEmpty();
        assertThat(code(hours, context(FlowerType.POTTED_PLANT, 1, NOW.withHour(7))))
                .isEqualTo("OUTSIDE_BUSINESS_HOURS");
        assertThat(code(hours, context(FlowerType.POTTED_PLANT, 1, NOW.withHour(18))))
                .isEqualTo("OUTSIDE_BUSINESS_HOURS");
    }

    @Test
    void rulesRefuseInvalidParameters() {
        assertThatThrownBy(() -> new BunchSizeRule(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PickupBeforeClosingRule(Duration.ofMinutes(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
