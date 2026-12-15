package br.com.seudominio.florescue.domain;

import br.com.seudominio.perishrescue.domain.entities.Offerer;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class FlowerItemTest {

    private static final LocalDate HARVEST = LocalDate.of(2026, 12, 10);

    private static FlowerItem roseLasting(int vaseLifeDays) {
        Offerer offerer = Offerer.builder().businessHours(LocalTime.of(8, 0), LocalTime.of(18, 0)).build();
        FlowerItem item = FlowerItem.builder().offerer(offerer).build();
        item.setFlowerType(FlowerType.CUT_FLOWER);
        item.setHarvestDate(HARVEST);
        item.setVaseLifeDays(vaseLifeDays);
        return item;
    }

    @Test
    void lifeStartsOnTheHarvestDay() {
        assertThat(roseLasting(5).lifecycleStart()).isEqualTo(HARVEST.atStartOfDay());
    }

    @Test
    void deadlineIsClosingTimeOnTheLastDayOfTheVaseLife() {
        FlowerItem rose = roseLasting(5);

        assertThat(rose.criticalDeadline(LocalDateTime.of(2026, 12, 11, 9, 0)))
                .isEqualTo(LocalDateTime.of(2026, 12, 15, 18, 0));
    }

    @Test
    void anEarlierExpirationDateShortensTheDeadline() {
        FlowerItem rose = roseLasting(5);
        rose.setExpirationDate(LocalDate.of(2026, 12, 12));

        assertThat(rose.criticalDeadline(LocalDateTime.of(2026, 12, 11, 9, 0)))
                .isEqualTo(LocalDate.of(2026, 12, 12).atTime(LocalTime.MAX));
    }

    @Test
    void aLaterExpirationDateDoesNotExtendTheVaseLife() {
        FlowerItem rose = roseLasting(5);
        rose.setExpirationDate(LocalDate.of(2026, 12, 30));

        assertThat(rose.criticalDeadline(LocalDateTime.of(2026, 12, 11, 9, 0)))
                .isEqualTo(LocalDateTime.of(2026, 12, 15, 18, 0));
    }

    @Test
    void onlyCutFlowersAreCutFlowers() {
        FlowerItem plant = roseLasting(30);
        plant.setFlowerType(FlowerType.POTTED_PLANT);

        assertThat(roseLasting(5).isCutFlower()).isTrue();
        assertThat(plant.isCutFlower()).isFalse();
    }
}
