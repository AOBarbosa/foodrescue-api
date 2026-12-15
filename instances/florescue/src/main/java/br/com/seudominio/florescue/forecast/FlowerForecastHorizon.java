package br.com.seudominio.florescue.forecast;

import br.com.seudominio.perishrescue.business.forecast.ForecastHorizon;
import br.com.seudominio.perishrescue.business.forecast.ForecastWindow;
import br.com.seudominio.perishrescue.domain.entities.PerishableResource;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * FloRescue's forecast horizon (hot spot 4): demand is forecast day by day
 * from now until the end of the flower's vase life, its critical deadline.
 * A food item, by contrast, is forecast hour by hour until the shop closes.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@Component
public class FlowerForecastHorizon implements ForecastHorizon {

    static final ChronoUnit GRANULARITY = ChronoUnit.DAYS;

    @Override
    public ForecastWindow windowFor(PerishableResource resource, LocalDateTime now) {
        return new ForecastWindow(now, resource.criticalDeadline(now), GRANULARITY);
    }
}
