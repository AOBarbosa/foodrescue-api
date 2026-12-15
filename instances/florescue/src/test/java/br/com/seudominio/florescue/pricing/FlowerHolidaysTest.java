package br.com.seudominio.florescue.pricing;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class FlowerHolidaysTest {

    @Test
    void mothersDayIsTheSecondSundayOfMay() {
        assertThat(FlowerHolidays.mothersDay(2026)).isEqualTo(LocalDate.of(2026, 5, 10));
        assertThat(FlowerHolidays.mothersDay(2027)).isEqualTo(LocalDate.of(2027, 5, 9));
    }

    @Test
    void recognisesTheFixedFlowerHolidays() {
        assertThat(FlowerHolidays.isHoliday(LocalDate.of(2026, 3, 8))).isTrue();
        assertThat(FlowerHolidays.isHoliday(LocalDate.of(2026, 6, 12))).isTrue();
        assertThat(FlowerHolidays.isHoliday(LocalDate.of(2026, 11, 2))).isTrue();
        assertThat(FlowerHolidays.isHoliday(LocalDate.of(2026, 12, 14))).isFalse();
    }

    @Test
    void theDayAfterAHolidayIsTheDayWithLeftoverStock() {
        assertThat(FlowerHolidays.isDayAfterHoliday(LocalDate.of(2026, 5, 11))).isTrue();
        assertThat(FlowerHolidays.isDayAfterHoliday(LocalDate.of(2026, 6, 13))).isTrue();
        assertThat(FlowerHolidays.isDayAfterHoliday(LocalDate.of(2026, 6, 12))).isFalse();
    }
}
