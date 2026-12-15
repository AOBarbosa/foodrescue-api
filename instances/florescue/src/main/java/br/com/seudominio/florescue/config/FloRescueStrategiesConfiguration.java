package br.com.seudominio.florescue.config;

import br.com.seudominio.florescue.forecast.DailyAverageForecastStrategy;
import br.com.seudominio.florescue.strategy.DonateFirstStrategy;
import br.com.seudominio.florescue.strategy.SurplusShareRiskCalculator;
import br.com.seudominio.florescue.strategy.VaseLifeDiscountStrategy;
import br.com.seudominio.perishrescue.business.forecast.DemandForecastStrategy;
import br.com.seudominio.perishrescue.business.risk.RiskCalculator;
import br.com.seudominio.perishrescue.business.strategy.DiscountRecommendationStrategy;
import br.com.seudominio.perishrescue.business.strategy.SurplusDestinationStrategy;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The four strategies the framework requires from every instance: demand
 * forecast, waste risk, discount suggestion and surplus destination. The
 * kernel ships none of them, so the application does not start without these
 * beans.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FloRescueProperties.class)
public class FloRescueStrategiesConfiguration {

    @Bean
    public DemandForecastStrategy demandForecastStrategy() {
        return new DailyAverageForecastStrategy();
    }

    @Bean
    public RiskCalculator riskCalculator() {
        return new SurplusShareRiskCalculator();
    }

    @Bean
    public DiscountRecommendationStrategy discountRecommendationStrategy(FloRescueProperties properties) {
        FloRescueProperties.Recommendation recommendation = properties.getRecommendation();
        return new VaseLifeDiscountStrategy(recommendation.getRiskFactor(), recommendation.getUrgencyBonus(),
                recommendation.getMaxDiscount());
    }

    @Bean
    public SurplusDestinationStrategy surplusDestinationStrategy(FloRescueProperties properties) {
        FloRescueProperties.Surplus surplus = properties.getSurplus();
        return new DonateFirstStrategy(surplus.getDiscountStep(), surplus.getDonateFrom());
    }
}
