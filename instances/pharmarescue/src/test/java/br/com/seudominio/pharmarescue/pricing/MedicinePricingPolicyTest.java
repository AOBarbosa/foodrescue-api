package br.com.seudominio.pharmarescue.pricing;

import br.com.seudominio.perishrescue.business.pricing.PricingContext;
import br.com.seudominio.perishrescue.domain.entities.Offerer;
import br.com.seudominio.pharmarescue.domain.MedicineItem;
import br.com.seudominio.pharmarescue.domain.Stripe;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class MedicinePricingPolicyTest {

    private final MedicinePricingPolicy policy = new MedicinePricingPolicy();

    private static MedicineItem medicine(int stock) {
        Offerer offerer = Offerer.builder().businessHours(LocalTime.of(8, 0), LocalTime.of(22, 0)).build();
        MedicineItem item = MedicineItem.builder().offerer(offerer).build();
        item.setStripe(Stripe.FREE);
        item.setBatchExpiry(YearMonth.of(2027, 12));
        item.setStockQuantity(stock);
        return item;
    }

    private BigDecimal discountWithDaysLeft(MedicineItem item, int daysLeft) {
        LocalDateTime deadline = item.criticalDeadline(LocalDateTime.MIN);
        return policy.discountFor(new PricingContext(item, null, deadline.minusDays(daysLeft))).value();
    }

    @Test
    void theDiscountGrowsContinuouslyAsTheDeadlineGetsCloser() {
        MedicineItem item = medicine(10);

        assertThat(discountWithDaysLeft(item, 200)).isEqualByComparingTo("0");
        assertThat(discountWithDaysLeft(item, 120)).isEqualByComparingTo("0");
        assertThat(discountWithDaysLeft(item, 90)).isEqualByComparingTo("10");
        assertThat(discountWithDaysLeft(item, 89)).isEqualByComparingTo("10.33");
        assertThat(discountWithDaysLeft(item, 30)).isEqualByComparingTo("30");
        assertThat(discountWithDaysLeft(item, 0)).isEqualByComparingTo("40");
    }

    @Test
    void aLargeBatchGetsExtraPointsWhileItLasts() {
        assertThat(discountWithDaysLeft(medicine(30), 90)).isEqualByComparingTo("20");
        assertThat(discountWithDaysLeft(medicine(29), 90)).isEqualByComparingTo("10");
        assertThat(discountWithDaysLeft(medicine(30), 200)).isEqualByComparingTo("10");
    }
}
