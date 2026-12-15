package br.com.seudominio.perishrescue.business.autoconfigure;

import br.com.seudominio.perishrescue.business.event.DomainEventPublisher;
import br.com.seudominio.perishrescue.business.event.InProcessDomainEventPublisher;
import br.com.seudominio.perishrescue.core.time.SystemTimeProvider;
import br.com.seudominio.perishrescue.core.time.TimeProvider;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

/**
 * Default <em>infrastructure</em> of the framework (clock, event publisher),
 * used when the instance declares none of its own, and binding of the
 * kernel's settings ({@link PerishRescueProperties}, {@code perishrescue.*}).
 *
 * <p>The hot spots have <b>no</b> default here on purpose: pricing
 * ({@code PricingPolicy}), rescue rules ({@code RescueRule}), forecast
 * ({@code ForecastHorizon}, {@code DemandForecastStrategy}) and the waste-risk
 * flow ({@code RiskCalculator}, {@code DiscountRecommendationStrategy},
 * {@code SurplusDestinationStrategy}) must be implemented by each instance;
 * without them the application does not start.</p>
 *
 * <p>Registered as a Spring Boot auto-configuration (see
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports})
 * rather than component-scanned, so it is processed <em>after</em> the
 * instance's beans and {@link ConditionalOnMissingBean} reliably backs off
 * when the instance provides its own implementation.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@AutoConfiguration
@EnableConfigurationProperties(PerishRescueProperties.class)
public class PerishRescueDefaultsAutoConfiguration {

    /**
     * Default domain event publisher: Spring's in-process events.
     *
     * @param applicationEventPublisher Spring's event publisher
     * @return the default domain event publisher
     */
    @Bean
    @ConditionalOnMissingBean(DomainEventPublisher.class)
    public DomainEventPublisher inProcessDomainEventPublisher(ApplicationEventPublisher applicationEventPublisher) {
        return new InProcessDomainEventPublisher(applicationEventPublisher);
    }

    /**
     * Default clock: the system's.
     *
     * @return the default time provider
     */
    @Bean
    @ConditionalOnMissingBean(TimeProvider.class)
    public TimeProvider systemTimeProvider() {
        return new SystemTimeProvider();
    }
}
