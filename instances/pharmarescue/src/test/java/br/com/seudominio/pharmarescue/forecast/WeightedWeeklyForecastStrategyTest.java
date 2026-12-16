package br.com.seudominio.pharmarescue.forecast;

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

class WeightedWeeklyForecastStrategyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

    private final WeightedWeeklyForecastStrategy strategy = new WeightedWeeklyForecastStrategy();

    /** One sale of {@code units[i]} units on the first day of week {@code i + 1} back from today. */
    private static List<Sale> weeklySales(int... units) {
        List<Sale> sales = new ArrayList<>();
        for (int week = 1; week <= units.length; week++) {
            sales.add(Sale.builder().soldAt(NOW.minusDays(7L * week - 6)).quantity(units[week - 1]).build());
        }
        return sales;
    }

    private static ForecastContext context(List<Sale> history, int stock, int weeksLeft) {
        return ForecastContext.builder()
                .salesHistory(history)
                .currentStock(stock)
                .window(new ForecastWindow(NOW, NOW.plusWeeks(weeksLeft), ChronoUnit.WEEKS))
                .build();
    }

    @Test
    void aSteadyDemandForecastsTheSameAsAPlainAverage() {
        ForecastResult result = strategy.forecast(context(weeklySales(10, 10, 10, 10), 100, 2));

        assertThat(result.predictedQuantity()).isEqualTo(20);
        assertThat(result.confidence()).isEqualTo(ForecastConfidence.HIGH);
        assertThat(result.source()).isEqualTo(WeightedWeeklyForecastStrategy.SOURCE);
    }

    @Test
    void recentWeeksWeighMoreSoARisingDemandShowsUp() {
        // last week 20, then 10, 10, 0: weights 4, 3, 2, 1 -> (80 + 30 + 20 + 0) / 10 = 13 a week
        ForecastResult result = strategy.forecast(context(weeklySales(20, 10, 10, 0), 100, 1));

        assertThat(result.predictedQuantity()).isEqualTo(13);
    }

    @Test
    void neverForecastsMoreThanTheStockAndTrustsShortHistoriesLess() {
        ForecastResult result = strategy.forecast(context(weeklySales(10, 10), 5, 4));

        assertThat(result.predictedQuantity()).isEqualTo(5);
        assertThat(result.confidence()).isEqualTo(ForecastConfidence.MEDIUM);
    }

    @Test
    void todaysSalesAndAnEmptyHistoryForecastNothing() {
        List<Sale> onlyToday = List.of(Sale.builder().soldAt(NOW.minusHours(1)).quantity(5).build());

        ForecastResult result = strategy.forecast(context(onlyToday, 100, 4));

        assertThat(result.predictedQuantity()).isZero();
        assertThat(result.confidence()).isEqualTo(ForecastConfidence.LOW);
    }
}
