package br.com.seudominio.foodrescue.forecast;

import br.com.seudominio.foodrescue.domain.FoodItem;
import br.com.seudominio.perishrescue.business.forecast.ForecastWindow;
import br.com.seudominio.perishrescue.domain.entities.Offerer;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class FoodItemForecastHorizonTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 18, 15, 0);

    private final FoodItemForecastHorizon horizon = new FoodItemForecastHorizon();

    private FoodItem itemOfOffererClosingAt(LocalTime closingTime) {
        Offerer offerer = Offerer.builder()
                .name("Padaria")
                .businessHours(LocalTime.of(7, 0), closingTime)
                .build();
        return FoodItem.builder().offerer(offerer).name("Pao").build();
    }

    @Test
    void forecastsHourByHourUntilTheOffererClosesToday() {
        ForecastWindow window = horizon.windowFor(itemOfOffererClosingAt(LocalTime.of(18, 0)), NOW);

        assertThat(window.from()).isEqualTo(NOW);
        assertThat(window.until()).isEqualTo(LocalDateTime.of(2026, 11, 18, 18, 0));
        assertThat(window.granularity()).isEqualTo(ChronoUnit.HOURS);
        assertThat(window.remainingUnits()).isEqualTo(3);
        assertThat(window.isSameDay()).isTrue();
    }

    @Test
    void ignoresAnExpirationDateLaterThanToday() {
        FoodItem item = itemOfOffererClosingAt(LocalTime.of(20, 0));
        item.setExpirationDate(LocalDate.of(2026, 11, 25));

        assertThat(horizon.windowFor(item, NOW).until()).isEqualTo(LocalDateTime.of(2026, 11, 18, 20, 0));
    }

    @Test
    void isAlreadyOverAfterClosingTime() {
        ForecastWindow window = horizon.windowFor(itemOfOffererClosingAt(LocalTime.of(14, 0)), NOW);

        assertThat(window.isOver()).isTrue();
    }
}
