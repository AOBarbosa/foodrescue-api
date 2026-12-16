package br.com.seudominio.pharmarescue.rescue;

import br.com.seudominio.perishrescue.business.rescue.RescueRule;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * PharmaRescue's rescue rules (hot spot 3). The framework's
 * {@code ReservationService} checks every {@link RescueRule} bean and reports
 * all violations together.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
public class PharmaRescueRulesConfiguration {

    @Bean
    public RescueRule prescriptionRequired() {
        return new PrescriptionRequiredRule();
    }

    @Bean
    public RescueRule onePerActiveIngredient(OpenReservationsByIngredient openReservations) {
        return new OnePerActiveIngredientRule(openReservations);
    }
}
