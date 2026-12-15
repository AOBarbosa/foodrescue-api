package br.com.seudominio.florescue.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * FloRescue's own settings, under {@code florescue.*}. The framework's
 * settings stay under {@code perishrescue.*}.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@ConfigurationProperties(prefix = "florescue")
public class FloRescueProperties {

    private final Rescue rescue = new Rescue();
    private final Recommendation recommendation = new Recommendation();
    private final Surplus surplus = new Surplus();

    public Rescue getRescue() {
        return rescue;
    }

    public Recommendation getRecommendation() {
        return recommendation;
    }

    public Surplus getSurplus() {
        return surplus;
    }

    /** Rescue rules (hot spot 3). */
    public static class Rescue {

        /** Stems in a bunch of cut flowers. */
        private int stemsPerBunch = 5;

        /** Minutes before closing after which cut flowers can no longer be reserved. */
        private long pickupMarginMinutes = 60;

        public int getStemsPerBunch() {
            return stemsPerBunch;
        }

        public void setStemsPerBunch(int stemsPerBunch) {
            this.stemsPerBunch = stemsPerBunch;
        }

        public long getPickupMarginMinutes() {
            return pickupMarginMinutes;
        }

        public void setPickupMarginMinutes(long pickupMarginMinutes) {
            this.pickupMarginMinutes = pickupMarginMinutes;
        }
    }

    /** Discount suggestion. */
    public static class Recommendation {

        /** Share of the waste risk turned into discount points. */
        private double riskFactor = 0.6;

        /** Extra points when the flower has a day or less left. */
        private double urgencyBonus = 15;

        /** Highest discount ever suggested, in percent. */
        private double maxDiscount = 60;

        public double getRiskFactor() {
            return riskFactor;
        }

        public void setRiskFactor(double riskFactor) {
            this.riskFactor = riskFactor;
        }

        public double getUrgencyBonus() {
            return urgencyBonus;
        }

        public void setUrgencyBonus(double urgencyBonus) {
            this.urgencyBonus = urgencyBonus;
        }

        public double getMaxDiscount() {
            return maxDiscount;
        }

        public void setMaxDiscount(double maxDiscount) {
            this.maxDiscount = maxDiscount;
        }
    }

    /** Surplus destination. */
    public static class Surplus {

        /** Discount points added at each reassessment. */
        private double discountStep = 10;

        /** Discount, in percent, from which leftover flowers go to donation. */
        private double donateFrom = 40;

        public double getDiscountStep() {
            return discountStep;
        }

        public void setDiscountStep(double discountStep) {
            this.discountStep = discountStep;
        }

        public double getDonateFrom() {
            return donateFrom;
        }

        public void setDonateFrom(double donateFrom) {
            this.donateFrom = donateFrom;
        }
    }
}
