package br.com.seudominio.foodrescue.forecast;

import br.com.seudominio.perishrescue.business.forecast.ForecastHorizon;
import br.com.seudominio.perishrescue.business.forecast.ForecastWindow;
import br.com.seudominio.perishrescue.domain.entities.PerishableResource;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * FoodRescue's implementation of <b>hot spot 4</b> (forecast horizon): the
 * demand of a food item is forecast for the rest of the offerer's business
 * day, hour by hour, from now until today's closing time.
 *
 * <p>Food is sold over the counter until the shop closes, so the demand that
 * matters is the one of today's remaining business hours, whatever the item's
 * expiration date. After closing time the window is already over and no new
 * forecast or surplus reassessment is made for the day.</p>
 *
 * <p>Being a {@code ForecastHorizon} bean, it replaces the framework's
 * default {@code DeadlineForecastHorizon}.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Component
public class FoodItemForecastHorizon implements ForecastHorizon {

    static final ChronoUnit GRANULARITY = ChronoUnit.HOURS;

    @Override
    public ForecastWindow windowFor(PerishableResource resource, LocalDateTime now) {
        LocalDateTime closing = now.toLocalDate().atTime(resource.getOfferer().getClosingTime());
        return new ForecastWindow(now, closing, GRANULARITY);
    }
}
