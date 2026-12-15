package br.com.seudominio.florescue.forecast;

import br.com.seudominio.perishrescue.business.forecast.ForecastContext;
import br.com.seudominio.perishrescue.business.forecast.ForecastResult;
import br.com.seudominio.perishrescue.business.forecast.ForecastWindow;
import br.com.seudominio.perishrescue.domain.entities.Sale;
import br.com.seudominio.perishrescue.domain.enums.ForecastConfidence;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DailyAverageForecastStrategyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

    private final DailyAverageForecastStrategy strategy = new DailyAverageForecastStrategy();

    private static Sale sale(LocalDateTime soldAt, int quantity) {
        return Sale.builder().soldAt(soldAt).quantity(quantity).build();
    }

    /** {@code unitsPerDay} sold every day for the {@code days} days before today. */
    private static List<Sale> dailySales(int days, int unitsPerDay) {
        List<Sale> sales = new ArrayList<>();
        for (int day = days; day >= 1; day--) {
            sales.add(sale(NOW.minusDays(day), unitsPerDay));
        }
        return sales;
    }

    private static ForecastContext context(List<Sale> history, int stock, LocalDateTime until) {
        return ForecastContext.builder()
                .salesHistory(history)
                .currentStock(stock)
                .window(new ForecastWindow(NOW, until, ChronoUnit.DAYS))
                .build();
    }

    @Test
    void multipliesTheDailyAverageByTheDaysLeft() {
        ForecastResult result = strategy.forecast(context(dailySales(7, 4), 100, NOW.plusDays(3)));

        assertThat(result.predictedQuantity()).isEqualTo(12);
        assertThat(result.confidence()).isEqualTo(ForecastConfidence.MEDIUM);
        assertThat(result.source()).isEqualTo(DailyAverageForecastStrategy.SOURCE);
    }

    @Test
    void neverForecastsMoreThanTheStock() {
        ForecastResult result = strategy.forecast(context(dailySales(7, 4), 5, NOW.plusDays(3)));

        assertThat(result.predictedQuantity()).isEqualTo(5);
    }

    @Test
    void todaysSalesAreIgnoredBecauseTheDayIsNotOver() {
        List<Sale> history = new ArrayList<>(dailySales(7, 4));
        history.add(sale(NOW.minusHours(1), 50));

        assertThat(strategy.forecast(context(history, 100, NOW.plusDays(3))).predictedQuantity()).isEqualTo(12);
    }

    @Test
    void confidenceGrowsWithTheDaysOfHistory() {
        assertThat(strategy.forecast(context(dailySales(3, 2), 100, NOW.plusDays(1))).confidence())
                .isEqualTo(ForecastConfidence.LOW);
        assertThat(strategy.forecast(context(dailySales(28, 2), 100, NOW.plusDays(1))).confidence())
                .isEqualTo(ForecastConfidence.HIGH);
    }

    @Test
    void noHistoryOrAnEndedWindowForecastsZero() {
        assertThat(strategy.forecast(context(List.of(), 10, NOW.plusDays(3))).predictedQuantity()).isZero();
        assertThat(strategy.forecast(context(dailySales(7, 4), 10, NOW.minusDays(1))).predictedQuantity()).isZero();
    }
}
