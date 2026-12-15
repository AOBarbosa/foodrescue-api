package br.com.seudominio.florescue.rescue;

import br.com.seudominio.florescue.config.FloRescueProperties;
import br.com.seudominio.perishrescue.business.rescue.RescueRule;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * FloRescue's rescue rules (hot spot 3). The framework's
 * {@code ReservationService} checks every {@link RescueRule} bean and reports
 * all violations together.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
public class FloRescueRulesConfiguration {

    @Bean
    public RescueRule bunchSize(FloRescueProperties properties) {
        return new BunchSizeRule(properties.getRescue().getStemsPerBunch());
    }

    @Bean
    public RescueRule pickupBeforeClosing(FloRescueProperties properties) {
        return new PickupBeforeClosingRule(Duration.ofMinutes(properties.getRescue().getPickupMarginMinutes()));
    }

    @Bean
    public RescueRule businessHours() {
        return new BusinessHoursRule();
    }
}
