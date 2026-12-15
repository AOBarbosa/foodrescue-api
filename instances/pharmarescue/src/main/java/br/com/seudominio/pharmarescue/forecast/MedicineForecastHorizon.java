package br.com.seudominio.pharmarescue.forecast;

import br.com.seudominio.perishrescue.business.forecast.ForecastHorizon;
import br.com.seudominio.perishrescue.business.forecast.ForecastWindow;
import br.com.seudominio.perishrescue.domain.entities.PerishableResource;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * PharmaRescue's forecast horizon (hot spot 4): a fixed rolling window of the
 * next {@value #WINDOW_WEEKS} weeks, in weeks, ending earlier only when the
 * medicine's deadline comes first.
 *
 * <p>Food and flowers forecast until their deadline, which is hours or days
 * away. A medicine's deadline is months away, and a forecast that far ahead
 * says little; the pharmacy restocks monthly, so it plans a month at a time.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Component
public class MedicineForecastHorizon implements ForecastHorizon {

    static final ChronoUnit GRANULARITY = ChronoUnit.WEEKS;
    static final long WINDOW_WEEKS = 4;

    @Override
    public ForecastWindow windowFor(PerishableResource resource, LocalDateTime now) {
        LocalDateTime deadline = resource.criticalDeadline(now);
        LocalDateTime endOfWindow = now.plusWeeks(WINDOW_WEEKS);
        return new ForecastWindow(now, deadline.isBefore(endOfWindow) ? deadline : endOfWindow, GRANULARITY);
    }
}
