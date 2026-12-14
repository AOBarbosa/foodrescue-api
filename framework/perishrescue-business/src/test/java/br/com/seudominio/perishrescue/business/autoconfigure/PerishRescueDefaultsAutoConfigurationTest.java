package br.com.seudominio.perishrescue.business.autoconfigure;

import br.com.seudominio.perishrescue.business.event.DomainEventPublisher;
import br.com.seudominio.perishrescue.business.event.InProcessDomainEventPublisher;
import br.com.seudominio.perishrescue.business.forecast.DemandForecastStrategy;
import br.com.seudominio.perishrescue.business.forecast.ForecastHorizon;
import br.com.seudominio.perishrescue.business.pricing.PricingPolicy;
import br.com.seudominio.perishrescue.business.risk.RiskCalculator;
import br.com.seudominio.perishrescue.business.strategy.DiscountRecommendationStrategy;
import br.com.seudominio.perishrescue.business.strategy.SurplusDestinationStrategy;
import br.com.seudominio.perishrescue.core.time.SystemTimeProvider;
import br.com.seudominio.perishrescue.core.time.TimeProvider;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The kernel ships defaults only for its infrastructure (clock, event
 * publisher); the hot spots have none, so each instance must implement them.
 */
class PerishRescueDefaultsAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PerishRescueDefaultsAutoConfiguration.class));

    @Test
    void registersTheInfrastructureDefaults() {
        runner.run(context -> {
            assertThat(context).getBean(TimeProvider.class).isInstanceOf(SystemTimeProvider.class);
            assertThat(context).getBean(DomainEventPublisher.class).isInstanceOf(InProcessDomainEventPublisher.class);
        });
    }

    @Test
    void registersNoHotSpotImplementation() {
        runner.run(context -> assertThat(context)
                .doesNotHaveBean(PricingPolicy.class)
                .doesNotHaveBean(ForecastHorizon.class)
                .doesNotHaveBean(DemandForecastStrategy.class)
                .doesNotHaveBean(RiskCalculator.class)
                .doesNotHaveBean(DiscountRecommendationStrategy.class)
                .doesNotHaveBean(SurplusDestinationStrategy.class));
    }

    @Test
    void backsOffWhenTheInstanceProvidesItsOwnInfrastructure() {
        TimeProvider fixedClock = () -> LocalDateTime.of(2026, 12, 1, 10, 0);

        runner.withBean(TimeProvider.class, () -> fixedClock)
                .run(context -> assertThat(context).getBean(TimeProvider.class).isSameAs(fixedClock));
    }

    @Test
    void bindsTheKernelSettings() {
        runner.withPropertyValues(
                        "perishrescue.pricing.max-discount=80",
                        "perishrescue.offerer.categories=BAKERY,MARKET")
                .run(context -> {
                    PerishRescueProperties properties = context.getBean(PerishRescueProperties.class);
                    assertThat(properties.getPricing().getMaxDiscount()).isEqualTo(80);
                    assertThat(properties.getOfferer().getCategories()).containsExactly("BAKERY", "MARKET");
                });
    }
}
