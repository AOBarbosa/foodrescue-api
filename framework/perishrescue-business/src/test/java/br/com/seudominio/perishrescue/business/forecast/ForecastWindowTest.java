package br.com.seudominio.perishrescue.business.forecast;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hot spot 4: the window a forecast horizon produces.
 */
class ForecastWindowTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 18, 15, 0);

    @Test
    void aWindowKnowsHowMuchTimeIsLeftInItsOwnUnit() {
        ForecastWindow untilClosing = new ForecastWindow(NOW, NOW.toLocalDate().atTime(18, 0), ChronoUnit.HOURS);

        assertThat(untilClosing.remainingUnits()).isEqualTo(3);
        assertThat(untilClosing.isWithin(3)).isTrue();
        assertThat(untilClosing.isWithin(2)).isFalse();
        assertThat(untilClosing.isSameDay()).isTrue();
        assertThat(untilClosing.isOver()).isFalse();
        assertThat(new ForecastWindow(NOW, NOW.minusMinutes(1), ChronoUnit.HOURS).isOver()).isTrue();
    }

    @Test
    void aWindowInWeeksMeasuresWholeWeeks() {
        ForecastWindow untilExpiry = new ForecastWindow(NOW, NOW.plusDays(20), ChronoUnit.WEEKS);

        assertThat(untilExpiry.remainingUnits()).isEqualTo(2);
        assertThat(untilExpiry.lengthOf(3)).isEqualTo(Duration.ofDays(21));
        assertThat(untilExpiry.isWithin(3)).isTrue();
        assertThat(untilExpiry.isWithin(2)).isFalse();
    }
}
