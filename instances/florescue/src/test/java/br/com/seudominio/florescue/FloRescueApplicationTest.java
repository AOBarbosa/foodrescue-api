package br.com.seudominio.florescue;

import br.com.seudominio.florescue.forecast.DailyAverageForecastStrategy;
import br.com.seudominio.florescue.forecast.FlowerForecastHorizon;
import br.com.seudominio.florescue.pricing.FlowerPricingPolicy;
import br.com.seudominio.florescue.rescue.BunchSizeRule;
import br.com.seudominio.florescue.rescue.BusinessHoursRule;
import br.com.seudominio.florescue.rescue.PickupBeforeClosingRule;
import br.com.seudominio.florescue.rest.FlowerItemController;
import br.com.seudominio.florescue.strategy.DonateFirstStrategy;
import br.com.seudominio.florescue.strategy.SurplusShareRiskCalculator;
import br.com.seudominio.florescue.strategy.VaseLifeDiscountStrategy;
import br.com.seudominio.perishrescue.business.forecast.DemandForecastStrategy;
import br.com.seudominio.perishrescue.business.forecast.ForecastHorizon;
import br.com.seudominio.perishrescue.business.pricing.PricingPolicy;
import br.com.seudominio.perishrescue.business.rescue.RescueRule;
import br.com.seudominio.perishrescue.business.risk.RiskCalculator;
import br.com.seudominio.perishrescue.business.services.OfferService;
import br.com.seudominio.perishrescue.business.services.ReservationService;
import br.com.seudominio.perishrescue.business.strategy.DiscountRecommendationStrategy;
import br.com.seudominio.perishrescue.business.strategy.SurplusDestinationStrategy;
import br.com.seudominio.perishrescue.rest.controller.OfferController;

import jakarta.persistence.EntityManagerFactory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Boots the FloRescue instance with the whole framework kernel plugged in,
 * against an in-memory H2 database instead of PostgreSQL, and checks that the
 * instance provides every hot spot the kernel no longer ships.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:florescue;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.liquibase.enabled=false"
})
class FloRescueApplicationTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void bootsWithTheFrameworkKernelPluggedIn() {
        assertThat(context.getBeansOfType(OfferService.class)).hasSize(1);
        assertThat(context.getBeansOfType(ReservationService.class)).hasSize(1);
        assertThat(context.getBeansOfType(OfferController.class)).hasSize(1);
        assertThat(context.getBeansOfType(FlowerItemController.class)).hasSize(1);
    }

    @Test
    void theInstanceImplementsEveryHotSpot() {
        assertThat(context.getBean(PricingPolicy.class)).isInstanceOf(FlowerPricingPolicy.class);
        assertThat(context.getBean(ForecastHorizon.class)).isInstanceOf(FlowerForecastHorizon.class);
        assertThat(context.getBean(DemandForecastStrategy.class)).isInstanceOf(DailyAverageForecastStrategy.class);
        assertThat(context.getBean(RiskCalculator.class)).isInstanceOf(SurplusShareRiskCalculator.class);
        assertThat(context.getBean(DiscountRecommendationStrategy.class)).isInstanceOf(VaseLifeDiscountStrategy.class);
        assertThat(context.getBean(SurplusDestinationStrategy.class)).isInstanceOf(DonateFirstStrategy.class);
        assertThat(context.getBeansOfType(RescueRule.class).values())
                .extracting(Object::getClass)
                .containsExactlyInAnyOrder(BunchSizeRule.class, PickupBeforeClosingRule.class, BusinessHoursRule.class);
    }

    @Test
    void mapsTheFrameworkEntitiesAndTheFlowerItem() {
        assertThat(entityManagerFactory.getMetamodel().getEntities())
                .extracting(entity -> entity.getJavaType().getSimpleName())
                .contains("Offerer", "Beneficiary", "PerishableResource", "FlowerItem", "Offer", "Reservation",
                        "Sale", "DemandForecast", "AiRecommendation")
                .doesNotContain("FoodItem");
    }
}
