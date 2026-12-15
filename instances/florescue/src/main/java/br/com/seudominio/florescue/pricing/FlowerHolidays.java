package br.com.seudominio.florescue.pricing;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/**
 * The Brazilian dates when flower demand peaks. On the day after each of them,
 * shops are left with stock bought for the peak.
 *
 * <ul>
 *   <li>Dia Internacional da Mulher: March 8</li>
 *   <li>Dia das Mães: second Sunday of May</li>
 *   <li>Dia dos Namorados: June 12</li>
 *   <li>Finados: November 2</li>
 * </ul>
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public final class FlowerHolidays {

    private static final List<MonthDay> FIXED_DATES = List.of(
            MonthDay.of(3, 8),
            MonthDay.of(6, 12),
            MonthDay.of(11, 2));

    private FlowerHolidays() {
    }

    /**
     * Whether {@code date} is a flower holiday.
     *
     * @param date the date to check
     * @return {@code true} on one of the peak dates
     */
    public static boolean isHoliday(LocalDate date) {
        return FIXED_DATES.contains(MonthDay.from(date)) || date.equals(mothersDay(date.getYear()));
    }

    /**
     * Whether {@code date} is the day after a flower holiday.
     *
     * @param date the date to check
     * @return {@code true} on the day after one of the peak dates
     */
    public static boolean isDayAfterHoliday(LocalDate date) {
        return isHoliday(date.minusDays(1));
    }

    /**
     * Dia das Mães in Brazil: the second Sunday of May.
     *
     * @param year the year
     * @return that year's Mother's Day
     */
    public static LocalDate mothersDay(int year) {
        return LocalDate.of(year, 5, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.SUNDAY));
    }
}
