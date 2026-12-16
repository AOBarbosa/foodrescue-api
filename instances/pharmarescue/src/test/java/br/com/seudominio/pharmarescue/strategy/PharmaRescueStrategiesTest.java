package br.com.seudominio.pharmarescue.strategy;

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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PharmaRescueStrategiesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

    private static ForecastWindow windowOf(long weeks) {
        return new ForecastWindow(NOW, NOW.plusWeeks(weeks), ChronoUnit.WEEKS);
    }

    // --- risk ---

    private final SafetyStockRiskCalculator risk = new SafetyStockRiskCalculator(5);

    @Test
    void theSafetyStockIsNeverCountedAsSurplus() {
        assertThat(risk.expectedSurplus(40, 10)).isEqualTo(25);
        assertThat(risk.calculate(40, 10).value()).isEqualByComparingTo("62.5");
        assertThat(risk.expectedSurplus(14, 10)).isZero();
        assertThat(risk.calculate(14, 10).value()).isEqualByComparingTo("0");
        assertThat(risk.calculate(0, 0).value()).isEqualByComparingTo("0");
    }

    @Test
    void theSafetyStockCannotBeNegative() {
        assertThatThrownBy(() -> new SafetyStockRiskCalculator(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    // --- discount suggestion ---

    private final RiskBandDiscountStrategy discount = new RiskBandDiscountStrategy();

    private static DiscountContext discountContext(double risk, int surplus) {
        return new DiscountContext(Percentage.of(risk), 40, surplus, windowOf(4), null);
    }

    @Test
    void suggestsTheDiscountOfTheRiskBand() {
        assertThat(discount.suggest(discountContext(20, 5)).value()).isEqualByComparingTo("10");
        assertThat(discount.suggest(discountContext(39.99, 5)).value()).isEqualByComparingTo("10");
        assertThat(discount.suggest(discountContext(40, 5)).value()).isEqualByComparingTo("20");
        assertThat(discount.suggest(discountContext(70, 5)).value()).isEqualByComparingTo("35");
        assertThat(discount.suggest(discountContext(100, 5)).value()).isEqualByComparingTo("35");
    }

    @Test
    void noSurplusMeansNoDiscount() {
        assertThat(discount.suggest(discountContext(80, 0)).value()).isEqualByComparingTo("0");
    }

    // --- surplus destination ---

    private final PriorityFirstStrategy surplus = new PriorityFirstStrategy(5, 50, 2);

    private static SurplusContext surplusContext(double currentDiscount, long weeksLeft) {
        return new SurplusContext(Percentage.of(80), 40, 30, windowOf(weeksLeft),
                Percentage.of(currentDiscount), null);
    }

    @Test
    void prioritizesWhileThereAreStillWeeksLeft() {
        assertThat(surplus.decide(surplusContext(10, 3)).action()).isEqualTo(SurplusAction.PRIORITIZE);
    }

    @Test
    void deepensTheDiscountStepByStepInTheLastWeeks() {
        SurplusDecision decision = surplus.decide(surplusContext(10, 2));

        assertThat(decision.action()).isEqualTo(SurplusAction.ADDITIONAL_DISCOUNT);
        assertThat(decision.percentage().value()).isEqualByComparingTo("15");
        assertThat(surplus.decide(surplusContext(48, 1)).percentage().value()).isEqualByComparingTo("50");
    }

    @Test
    void neverDonatesAMedicine() {
        assertThat(surplus.decide(surplusContext(50, 1)).action()).isEqualTo(SurplusAction.PRIORITIZE);
    }
}
