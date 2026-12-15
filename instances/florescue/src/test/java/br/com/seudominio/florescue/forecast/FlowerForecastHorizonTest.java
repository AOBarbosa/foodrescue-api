package br.com.seudominio.florescue.forecast;

import br.com.seudominio.florescue.domain.FlowerItem;
import br.com.seudominio.florescue.domain.FlowerType;
import br.com.seudominio.perishrescue.business.forecast.ForecastWindow;
import br.com.seudominio.perishrescue.domain.entities.Offerer;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class FlowerForecastHorizonTest {

    private final FlowerForecastHorizon horizon = new FlowerForecastHorizon();

    private static FlowerItem roseHarvestedOn(LocalDate harvest, int vaseLifeDays) {
        Offerer offerer = Offerer.builder().businessHours(LocalTime.of(8, 0), LocalTime.of(18, 0)).build();
        FlowerItem item = FlowerItem.builder().offerer(offerer).build();
        item.setFlowerType(FlowerType.CUT_FLOWER);
        item.setHarvestDate(harvest);
        item.setVaseLifeDays(vaseLifeDays);
        return item;
    }

    @Test
    void forecastsDayByDayUntilTheEndOfTheVaseLife() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 11, 10, 0);
        ForecastWindow window = horizon.windowFor(roseHarvestedOn(LocalDate.of(2026, 12, 10), 5), now);

        assertThat(window.from()).isEqualTo(now);
        assertThat(window.until()).isEqualTo(LocalDateTime.of(2026, 12, 15, 18, 0));
        assertThat(window.granularity()).isEqualTo(ChronoUnit.DAYS);
        assertThat(window.remainingUnits()).isEqualTo(4);
        assertThat(window.isSameDay()).isFalse();
    }

    @Test
    void theWindowIsOverOnceTheVaseLifeHasEnded() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 20, 10, 0);

        assertThat(horizon.windowFor(roseHarvestedOn(LocalDate.of(2026, 12, 10), 5), now).isOver()).isTrue();
    }
}
