package br.com.seudominio.foodrescue.config;

import br.com.seudominio.foodrescue.ai.GeminiClient;
import br.com.seudominio.foodrescue.forecast.GeminiDemandForecastStrategy;
import br.com.seudominio.foodrescue.forecast.HistoricalAverageForecastStrategy;
import br.com.seudominio.foodrescue.risk.SurplusRatioRiskCalculator;
import br.com.seudominio.foodrescue.strategy.DiscountThenPriorityStrategy;
import br.com.seudominio.foodrescue.strategy.RiskWeightedDiscountStrategy;
import br.com.seudominio.perishrescue.business.forecast.DemandForecastStrategy;
import br.com.seudominio.perishrescue.business.risk.RiskCalculator;
import br.com.seudominio.perishrescue.business.strategy.DiscountRecommendationStrategy;
import br.com.seudominio.perishrescue.business.strategy.SurplusDestinationStrategy;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * FoodRescue's implementations of the forecast algorithm (hot spot 4) and of
 * the waste-risk flow (risk formula, discount suggestion, surplus
 * destination), configured by {@link FoodRescueProperties} ({@code foodrescue.*}).
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FoodRescueProperties.class)
public class FoodRescueStrategiesConfiguration {

    /**
     * Gemini client, configured by {@code foodrescue.gemini.*}.
     *
     * @param properties FoodRescue's settings
     * @return the Gemini client
     */
    @Bean
    public GeminiClient geminiClient(FoodRescueProperties properties) {
        FoodRescueProperties.Gemini gemini = properties.getGemini();
        return new GeminiClient(gemini.getApiKey(), gemini.getModel(), gemini.getBaseUrl(),
                gemini.getTimeoutSeconds());
    }

    /**
     * Demand forecast: the historical average of past sales, or Gemini with
     * the historical average as fallback when {@code foodrescue.forecast.provider=gemini}.
     *
     * @param properties   FoodRescue's settings
     * @param geminiClient the Gemini client
     * @return the forecast strategy
     */
    @Bean
    public DemandForecastStrategy demandForecastStrategy(FoodRescueProperties properties, GeminiClient geminiClient) {
        HistoricalAverageForecastStrategy historical = new HistoricalAverageForecastStrategy();
        if ("gemini".equalsIgnoreCase(properties.getForecast().getProvider())) {
            return new GeminiDemandForecastStrategy(geminiClient, historical);
        }
        return historical;
    }

    /**
     * Waste risk: the expected surplus over the stock.
     *
     * @return the risk calculator
     */
    @Bean
    public RiskCalculator riskCalculator() {
        return new SurplusRatioRiskCalculator();
    }

    /**
     * Discount suggestion weighted by the risk and the hours left until closing.
     *
     * @param properties FoodRescue's settings
     * @return the discount recommendation strategy
     */
    @Bean
    public DiscountRecommendationStrategy discountRecommendationStrategy(FoodRescueProperties properties) {
        FoodRescueProperties.Recommendation recommendation = properties.getRecommendation();
        return new RiskWeightedDiscountStrategy(recommendation.getRiskFactor(), recommendation.getUrgencyBonus(),
                recommendation.getUrgentHours(), recommendation.getMaxDiscount());
    }

    /**
     * Surplus destination: deepen the discount, then prioritize, then
     * (if {@code foodrescue.surplus.donate-when-exhausted}) donate.
     *
     * @param properties FoodRescue's settings
     * @return the surplus destination strategy
     */
    @Bean
    public SurplusDestinationStrategy surplusDestinationStrategy(FoodRescueProperties properties) {
        return new DiscountThenPriorityStrategy(properties.getSurplus().getDiscountStep(),
                properties.getRecommendation().getMaxDiscount(), properties.getSurplus().isDonateWhenExhausted());
    }
}
