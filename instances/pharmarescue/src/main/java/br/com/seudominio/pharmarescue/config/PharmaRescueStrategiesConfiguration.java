package br.com.seudominio.pharmarescue.config;

import br.com.seudominio.perishrescue.business.forecast.DemandForecastStrategy;
import br.com.seudominio.perishrescue.business.risk.RiskCalculator;
import br.com.seudominio.perishrescue.business.strategy.DiscountRecommendationStrategy;
import br.com.seudominio.perishrescue.business.strategy.SurplusDestinationStrategy;
import br.com.seudominio.pharmarescue.forecast.WeightedWeeklyForecastStrategy;
import br.com.seudominio.pharmarescue.strategy.PriorityFirstStrategy;
import br.com.seudominio.pharmarescue.strategy.RiskBandDiscountStrategy;
import br.com.seudominio.pharmarescue.strategy.SafetyStockRiskCalculator;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The four strategies the framework requires from every instance: demand
 * forecast, waste risk, discount suggestion and surplus destination. The
 * kernel ships none of them, so the application does not start without these
 * beans.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PharmaRescueProperties.class)
public class PharmaRescueStrategiesConfiguration {

    @Bean
    public DemandForecastStrategy demandForecastStrategy() {
        return new WeightedWeeklyForecastStrategy();
    }

    @Bean
    public RiskCalculator riskCalculator(PharmaRescueProperties properties) {
        return new SafetyStockRiskCalculator(properties.getRisk().getSafetyStock());
    }

    @Bean
    public DiscountRecommendationStrategy discountRecommendationStrategy() {
        return new RiskBandDiscountStrategy();
    }

    @Bean
    public SurplusDestinationStrategy surplusDestinationStrategy(PharmaRescueProperties properties) {
        PharmaRescueProperties.Surplus surplus = properties.getSurplus();
        return new PriorityFirstStrategy(surplus.getDiscountStep(), surplus.getMaxDiscount(),
                surplus.getDiscountWeeks());
    }
}
