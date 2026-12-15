package br.com.seudominio.florescue.forecast;

import br.com.seudominio.perishrescue.business.forecast.DemandForecastStrategy;
import br.com.seudominio.perishrescue.business.forecast.ForecastContext;
import br.com.seudominio.perishrescue.business.forecast.ForecastResult;
import br.com.seudominio.perishrescue.domain.entities.Sale;
import br.com.seudominio.perishrescue.domain.enums.ForecastConfidence;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * FloRescue's demand forecast: the average units sold per day, multiplied by
 * the days left in the forecast window (the rest of the vase life).
 *
 * <p>Flowers sell by the day, not by the hour, so there is no hourly slot as
 * in FoodRescue. Only whole past days count: today's sales are still
 * incomplete. The forecast never exceeds the current stock.</p>
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public class DailyAverageForecastStrategy implements DemandForecastStrategy {

    public static final String SOURCE = "florist-daily-average";

    static final int MEDIUM_CONFIDENCE_MIN_DAYS = 7;
    static final int HIGH_CONFIDENCE_MIN_DAYS = 28;

    private static final double MINUTES_PER_DAY = 24.0 * 60.0;

    @Override
    public ForecastResult forecast(ForecastContext context) {
        LocalDate today = context.now().toLocalDate();
        List<Sale> pastSales = context.salesHistory().stream()
                .filter(sale -> sale.getSoldAt().toLocalDate().isBefore(today))
                .toList();
        if (pastSales.isEmpty() || context.window().isOver()) {
            ForecastConfidence confidence = pastSales.isEmpty() ? ForecastConfidence.LOW : ForecastConfidence.HIGH;
            return new ForecastResult(0, confidence, pastSales.size(), SOURCE, null);
        }
        LocalDate firstDay = pastSales.stream()
                .map(sale -> sale.getSoldAt().toLocalDate())
                .min(Comparator.naturalOrder())
                .orElse(today);
        long observedDays = Math.max(firstDay.datesUntil(today).count(), 1);
        int unitsSold = pastSales.stream().mapToInt(Sale::getQuantity).sum();
        double perDay = (double) unitsSold / observedDays;
        double daysLeft = context.window().remaining().toMinutes() / MINUTES_PER_DAY;
        int predicted = (int) Math.round(perDay * daysLeft);
        int capped = Math.min(predicted, Math.max(context.currentStock(), 0));
        return new ForecastResult(capped, confidenceFor(observedDays), pastSales.size(), SOURCE, null);
    }

    private static ForecastConfidence confidenceFor(long observedDays) {
        if (observedDays >= HIGH_CONFIDENCE_MIN_DAYS) {
            return ForecastConfidence.HIGH;
        }
        if (observedDays >= MEDIUM_CONFIDENCE_MIN_DAYS) {
            return ForecastConfidence.MEDIUM;
        }
        return ForecastConfidence.LOW;
    }
}
