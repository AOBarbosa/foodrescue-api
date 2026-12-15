package br.com.seudominio.florescue.strategy;

import br.com.seudominio.perishrescue.business.forecast.ForecastWindow;
import br.com.seudominio.perishrescue.business.strategy.DiscountContext;
import br.com.seudominio.perishrescue.business.strategy.SurplusAction;
import br.com.seudominio.perishrescue.business.strategy.SurplusContext;
import br.com.seudominio.perishrescue.business.strategy.SurplusDecision;
import br.com.seudominio.perishrescue.core.percentage.Percentage;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class FloRescueStrategiesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

    private static ForecastWindow windowOf(long hours) {
        return new ForecastWindow(NOW, NOW.plusHours(hours), ChronoUnit.DAYS);
    }

    // --- risk ---

    @Test
    void riskIsTheShareOfTheStockExpectedToBeLeftOver() {
        SurplusShareRiskCalculator risk = new SurplusShareRiskCalculator();

        assertThat(risk.calculate(20, 5).value()).isEqualByComparingTo("75");
        assertThat(risk.calculate(20, 20).value()).isEqualByComparingTo("0");
        assertThat(risk.calculate(20, 0).value()).isEqualByComparingTo("100");
        assertThat(risk.calculate(0, 0).value()).isEqualByComparingTo("0");
    }

    // --- discount suggestion ---

    private final VaseLifeDiscountStrategy discount = new VaseLifeDiscountStrategy(0.6, 15, 60);

    private static DiscountContext discountContext(double risk, int surplus, long hoursLeft) {
        return new DiscountContext(Percentage.of(risk), 20, surplus, windowOf(hoursLeft), null);
    }

    @Test
    void suggestsAShareOfTheRisk() {
        assertThat(discount.suggest(discountContext(50, 10, 72)).value()).isEqualByComparingTo("30");
    }

    @Test
    void addsABonusOnTheFlowersLastDay() {
        assertThat(discount.suggest(discountContext(50, 10, 20)).value()).isEqualByComparingTo("45");
    }

    @Test
    void neverSuggestsMoreThanTheMaximumNorADiscountWithoutSurplus() {
        assertThat(discount.suggest(discountContext(100, 20, 20)).value()).isEqualByComparingTo("60");
        assertThat(discount.suggest(discountContext(50, 0, 20)).value()).isEqualByComparingTo("0");
    }

    // --- surplus destination ---

    private final DonateFirstStrategy surplus = new DonateFirstStrategy(10, 40);

    private static SurplusContext surplusContext(double currentDiscount) {
        return new SurplusContext(Percentage.of(80), 20, 16, windowOf(20), Percentage.of(currentDiscount), null);
    }

    @Test
    void deepensTheDiscountStepByStepUpToTheDonationThreshold() {
        SurplusDecision first = surplus.decide(surplusContext(20));
        SurplusDecision capped = surplus.decide(surplusContext(35));

        assertThat(first.action()).isEqualTo(SurplusAction.ADDITIONAL_DISCOUNT);
        assertThat(first.percentage().value()).isEqualByComparingTo("30");
        assertThat(capped.percentage().value()).isEqualByComparingTo("40");
    }

    @Test
    void donatesWhatIsLeftInsteadOfHighlightingIt() {
        assertThat(surplus.decide(surplusContext(40)).action()).isEqualTo(SurplusAction.DONATE);
        assertThat(surplus.decide(surplusContext(55)).action()).isEqualTo(SurplusAction.DONATE);
    }
}
