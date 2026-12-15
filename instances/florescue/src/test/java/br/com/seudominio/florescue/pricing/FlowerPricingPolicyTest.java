package br.com.seudominio.florescue.pricing;

import br.com.seudominio.florescue.domain.FlowerItem;
import br.com.seudominio.florescue.domain.FlowerType;
import br.com.seudominio.perishrescue.business.pricing.PricingContext;
import br.com.seudominio.perishrescue.domain.entities.Offerer;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class FlowerPricingPolicyTest {

    private final FlowerPricingPolicy policy = new FlowerPricingPolicy();

    /** Harvested at midnight on {@code harvest}; the shop closes at midnight, so the life is exactly whole days. */
    private static FlowerItem flower(FlowerType type, LocalDate harvest, int vaseLifeDays) {
        Offerer offerer = Offerer.builder().businessHours(LocalTime.MIN, LocalTime.MIDNIGHT).build();
        FlowerItem item = FlowerItem.builder().offerer(offerer).build();
        item.setFlowerType(type);
        item.setHarvestDate(harvest);
        item.setVaseLifeDays(vaseLifeDays);
        return item;
    }

    private BigDecimal discountAt(FlowerItem item, LocalDateTime now) {
        return policy.discountFor(new PricingContext(item, null, now)).value();
    }

    @Test
    void cutFlowersLoseValueAsTheirVaseLifeRunsOut() {
        LocalDate harvest = LocalDate.of(2026, 12, 1);
        FlowerItem rose = flower(FlowerType.CUT_FLOWER, harvest, 10);

        assertThat(discountAt(rose, harvest.plusDays(4).atStartOfDay())).isEqualByComparingTo("0");   // 40% used
        assertThat(discountAt(rose, harvest.plusDays(5).atStartOfDay())).isEqualByComparingTo("20");  // 50% used
        assertThat(discountAt(rose, harvest.plusDays(8).atStartOfDay())).isEqualByComparingTo("40");  // 80% used
        assertThat(discountAt(rose, harvest.plusDays(9).atStartOfDay())).isEqualByComparingTo("60");  // 90% used
    }

    @Test
    void theScaleFollowsTheShareOfLifeSoLongLivedPlantsKeepTheirPriceLonger() {
        LocalDate harvest = LocalDate.of(2026, 11, 1);
        FlowerItem plant = flower(FlowerType.POTTED_PLANT, harvest, 30);

        // 5 days in: a 10-day rose would be half-life, a 30-day plant is barely started
        assertThat(discountAt(plant, harvest.plusDays(5).atStartOfDay())).isEqualByComparingTo("0");
        assertThat(discountAt(plant, harvest.plusDays(15).atStartOfDay())).isEqualByComparingTo("20");
    }

    @Test
    void aFlowerPastItsDeadlineGetsTheLargestLifeDiscount() {
        LocalDate harvest = LocalDate.of(2026, 12, 1);
        FlowerItem rose = flower(FlowerType.CUT_FLOWER, harvest, 3);

        assertThat(discountAt(rose, harvest.plusDays(4).atTime(10, 0))).isEqualByComparingTo("60");
    }

    @Test
    void theDayAfterAFlowerHolidayGetsAnExtraDiscount() {
        LocalDate dayAfterValentines = LocalDate.of(2026, 6, 13);
        FlowerItem freshRose = flower(FlowerType.CUT_FLOWER, dayAfterValentines, 10);

        assertThat(discountAt(freshRose, dayAfterValentines.atTime(9, 0))).isEqualByComparingTo("50");
        assertThat(discountAt(freshRose, dayAfterValentines.plusDays(1).atTime(9, 0))).isEqualByComparingTo("0");
    }

    @Test
    void theLargerOfTheTwoDiscountsWins() {
        LocalDate dayAfterValentines = LocalDate.of(2026, 6, 13);
        FlowerItem oldRose = flower(FlowerType.CUT_FLOWER, dayAfterValentines.minusDays(9), 10);

        // 90% of the life gone (60%) beats the after-holiday discount (50%)
        assertThat(discountAt(oldRose, dayAfterValentines.atStartOfDay())).isEqualByComparingTo("60");
    }
}
