package br.com.seudominio.pharmarescue;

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
import br.com.seudominio.pharmarescue.forecast.MedicineForecastHorizon;
import br.com.seudominio.pharmarescue.forecast.WeightedWeeklyForecastStrategy;
import br.com.seudominio.pharmarescue.pricing.MedicinePricingPolicy;
import br.com.seudominio.pharmarescue.rescue.OnePerActiveIngredientRule;
import br.com.seudominio.pharmarescue.rescue.PrescriptionRequiredRule;
import br.com.seudominio.pharmarescue.rest.MedicineItemController;
import br.com.seudominio.pharmarescue.strategy.PriorityFirstStrategy;
import br.com.seudominio.pharmarescue.strategy.RiskBandDiscountStrategy;
import br.com.seudominio.pharmarescue.strategy.SafetyStockRiskCalculator;

import jakarta.persistence.EntityManagerFactory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Boots the PharmaRescue instance with the whole framework kernel plugged in,
 * against an in-memory H2 database instead of PostgreSQL, and checks that the
 * instance provides every hot spot the kernel no longer ships.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pharmarescue;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.liquibase.enabled=false"
})
class PharmaRescueApplicationTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void bootsWithTheFrameworkKernelPluggedIn() {
        assertThat(context.getBeansOfType(OfferService.class)).hasSize(1);
        assertThat(context.getBeansOfType(ReservationService.class)).hasSize(1);
        assertThat(context.getBeansOfType(OfferController.class)).hasSize(1);
        assertThat(context.getBeansOfType(MedicineItemController.class)).hasSize(1);
    }

    @Test
    void theInstanceImplementsEveryHotSpot() {
        assertThat(context.getBean(PricingPolicy.class)).isInstanceOf(MedicinePricingPolicy.class);
        assertThat(context.getBean(ForecastHorizon.class)).isInstanceOf(MedicineForecastHorizon.class);
        assertThat(context.getBean(DemandForecastStrategy.class)).isInstanceOf(WeightedWeeklyForecastStrategy.class);
        assertThat(context.getBean(RiskCalculator.class)).isInstanceOf(SafetyStockRiskCalculator.class);
        assertThat(context.getBean(DiscountRecommendationStrategy.class)).isInstanceOf(RiskBandDiscountStrategy.class);
        assertThat(context.getBean(SurplusDestinationStrategy.class)).isInstanceOf(PriorityFirstStrategy.class);
        assertThat(context.getBeansOfType(RescueRule.class).values())
                .extracting(Object::getClass)
                .containsExactlyInAnyOrder(PrescriptionRequiredRule.class, OnePerActiveIngredientRule.class);
    }

    @Test
    void mapsTheFrameworkEntitiesAndTheMedicineItem() {
        assertThat(entityManagerFactory.getMetamodel().getEntities())
                .extracting(entity -> entity.getJavaType().getSimpleName())
                .contains("Offerer", "Beneficiary", "PerishableResource", "MedicineItem", "Offer", "Reservation",
                        "Sale", "DemandForecast", "AiRecommendation")
                .doesNotContain("FoodItem", "FlowerItem");
    }
}
