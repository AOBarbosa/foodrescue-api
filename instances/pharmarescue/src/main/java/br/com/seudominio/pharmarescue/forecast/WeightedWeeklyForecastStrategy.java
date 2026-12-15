package br.com.seudominio.pharmarescue.forecast;

import br.com.seudominio.perishrescue.business.forecast.DemandForecastStrategy;
import br.com.seudominio.perishrescue.business.forecast.ForecastContext;
import br.com.seudominio.perishrescue.business.forecast.ForecastResult;
import br.com.seudominio.perishrescue.domain.entities.Sale;
import br.com.seudominio.perishrescue.domain.enums.ForecastConfidence;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * PharmaRescue's demand forecast: a weighted average of the weekly sales, in
 * which recent weeks count more, multiplied by the weeks left in the window.
 *
 * <p>Sales are grouped in weeks counted back from today (week 1 is the last
 * seven whole days). With {@code n} weeks observed, week 1 weighs {@code n},
 * week 2 weighs {@code n - 1} and so on, so a rising or falling demand (a
 * flu season, a medicine going out of fashion) shows up quickly. Food and
 * flowers use a plain average. The forecast never exceeds the stock.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public class WeightedWeeklyForecastStrategy implements DemandForecastStrategy {

    public static final String SOURCE = "pharmacy-weighted-weekly";

    static final int MEDIUM_CONFIDENCE_MIN_WEEKS = 2;
    static final int HIGH_CONFIDENCE_MIN_WEEKS = 4;

    private static final double MINUTES_PER_WEEK = 7.0 * 24.0 * 60.0;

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

        int weeks = pastSales.stream().mapToInt(sale -> weekBack(sale, today)).max().orElse(1);
        int[] unitsPerWeek = new int[weeks + 1];
        pastSales.forEach(sale -> unitsPerWeek[weekBack(sale, today)] += sale.getQuantity());

        double weightedSum = 0;
        double weights = 0;
        for (int week = 1; week <= weeks; week++) {
            int weight = weeks - week + 1;
            weightedSum += weight * unitsPerWeek[week];
            weights += weight;
        }
        double perWeek = weightedSum / weights;
        double weeksLeft = context.window().remaining().toMinutes() / MINUTES_PER_WEEK;
        int predicted = (int) Math.round(perWeek * weeksLeft);
        int capped = Math.min(predicted, Math.max(context.currentStock(), 0));

        return new ForecastResult(capped, confidenceFor(weeks), pastSales.size(), SOURCE, null);
    }

    /** 1 for a sale in the last seven days before today, 2 for the seven before, and so on. */
    private static int weekBack(Sale sale, LocalDate today) {
        long daysBack = ChronoUnit.DAYS.between(sale.getSoldAt().toLocalDate(), today);
        return (int) ((daysBack - 1) / 7) + 1;
    }

    private static ForecastConfidence confidenceFor(int weeks) {
        if (weeks >= HIGH_CONFIDENCE_MIN_WEEKS) {
            return ForecastConfidence.HIGH;
        }
        if (weeks >= MEDIUM_CONFIDENCE_MIN_WEEKS) {
            return ForecastConfidence.MEDIUM;
        }
        return ForecastConfidence.LOW;
    }
}
