package br.com.seudominio.pharmarescue.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * PharmaRescue's own settings, under {@code pharmarescue.*}. The framework's
 * settings stay under {@code perishrescue.*}.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@ConfigurationProperties(prefix = "pharmarescue")
public class PharmaRescueProperties {

    private final Risk risk = new Risk();
    private final Surplus surplus = new Surplus();

    public Risk getRisk() {
        return risk;
    }

    public Surplus getSurplus() {
        return surplus;
    }

    /** Waste risk. */
    public static class Risk {

        /** Units the pharmacy keeps on purpose; they are never counted as surplus. */
        private int safetyStock = 5;

        public int getSafetyStock() {
            return safetyStock;
        }

        public void setSafetyStock(int safetyStock) {
            this.safetyStock = safetyStock;
        }
    }

    /** Surplus destination. */
    public static class Surplus {

        /** Discount points added at each reassessment in the last weeks. */
        private double discountStep = 5;

        /** Highest discount the surplus strategy goes up to, in percent. */
        private double maxDiscount = 50;

        /** Weeks before the deadline from which the surplus strategy cuts the price. */
        private long discountWeeks = 2;

        public double getDiscountStep() {
            return discountStep;
        }

        public void setDiscountStep(double discountStep) {
            this.discountStep = discountStep;
        }

        public double getMaxDiscount() {
            return maxDiscount;
        }

        public void setMaxDiscount(double maxDiscount) {
            this.maxDiscount = maxDiscount;
        }

        public long getDiscountWeeks() {
            return discountWeeks;
        }

        public void setDiscountWeeks(long discountWeeks) {
            this.discountWeeks = discountWeeks;
        }
    }
}
