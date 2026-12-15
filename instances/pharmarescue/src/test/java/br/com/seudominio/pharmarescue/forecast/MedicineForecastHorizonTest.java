package br.com.seudominio.pharmarescue.forecast;

import br.com.seudominio.perishrescue.business.forecast.ForecastWindow;
import br.com.seudominio.perishrescue.domain.entities.Offerer;
import br.com.seudominio.pharmarescue.domain.MedicineItem;
import br.com.seudominio.pharmarescue.domain.Stripe;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class MedicineForecastHorizonTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

    private final MedicineForecastHorizon horizon = new MedicineForecastHorizon();

    private static MedicineItem expiringIn(YearMonth expiry) {
        Offerer offerer = Offerer.builder().businessHours(LocalTime.of(8, 0), LocalTime.of(22, 0)).build();
        MedicineItem item = MedicineItem.builder().offerer(offerer).build();
        item.setStripe(Stripe.FREE);
        item.setBatchExpiry(expiry);
        return item;
    }

    @Test
    void forecastsTheNextFourWeeksEvenWhenTheDeadlineIsMonthsAway() {
        ForecastWindow window = horizon.windowFor(expiringIn(YearMonth.of(2027, 12)), NOW);

        assertThat(window.from()).isEqualTo(NOW);
        assertThat(window.until()).isEqualTo(NOW.plusWeeks(4));
        assertThat(window.granularity()).isEqualTo(ChronoUnit.WEEKS);
        assertThat(window.remainingUnits()).isEqualTo(4);
    }

    @Test
    void endsAtTheDeadlineWhenItComesFirst() {
        MedicineItem item = expiringIn(YearMonth.of(2027, 1));   // deadline January 1, 2027

        ForecastWindow window = horizon.windowFor(item, NOW);

        assertThat(window.until()).isEqualTo(item.criticalDeadline(NOW));
        assertThat(window.remainingUnits()).isEqualTo(2);
    }
}
