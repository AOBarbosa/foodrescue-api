package br.com.seudominio.foodrescue.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of FoodRescue's own hot spot implementations, bound from
 * {@code foodrescue.*}. The kernel's settings stay under {@code perishrescue.*}.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@ConfigurationProperties(prefix = "foodrescue")
public class FoodRescueProperties {

    private final Forecast forecast = new Forecast();
    private final Gemini gemini = new Gemini();
    private final Recommendation recommendation = new Recommendation();
    private final Surplus surplus = new Surplus();

    public Forecast getForecast() {
        return forecast;
    }

    public Gemini getGemini() {
        return gemini;
    }

    public Recommendation getRecommendation() {
        return recommendation;
    }

    public Surplus getSurplus() {
        return surplus;
    }

    /**
     * Demand forecast algorithm.
     */
    public static class Forecast {

        /** {@code historical} or {@code gemini}, which falls back to the historical average. */
        private String provider = "historical";

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }
    }

    /**
     * Google Gemini client used by the AI forecast.
     */
    public static class Gemini {

        /** API key; blank disables the client. */
        private String apiKey = "";

        /** Model id. */
        private String model = "gemini-3.8-flash";

        /** API base URL. */
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";

        /** Maximum time, in seconds, to wait for an answer. */
        private long timeoutSeconds = 15;

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public long getTimeoutSeconds() {
            return timeoutSeconds;
        }

        public void setTimeoutSeconds(long timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
        }
    }

    /**
     * Discount suggested to the offerer (RiskWeightedDiscountStrategy).
     */
    public static class Recommendation {

        /** Weight of the waste risk in the suggested discount. */
        private double riskFactor = 0.6;

        /** Percentage points added when little time is left. */
        private double urgencyBonus = 15;

        /** Hours before closing below which the urgency bonus applies. */
        private long urgentHours = 4;

        /** Largest discount (%) a recommendation may suggest. */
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

        public long getUrgentHours() {
            return urgentHours;
        }

        public void setUrgentHours(long urgentHours) {
            this.urgentHours = urgentHours;
        }

        public double getMaxDiscount() {
            return maxDiscount;
        }

        public void setMaxDiscount(double maxDiscount) {
            this.maxDiscount = maxDiscount;
        }
    }

    /**
     * Destination of a surplus that persists (DiscountThenPriorityStrategy).
     */
    public static class Surplus {

        /** Percentage points added to the current discount at each reassessment. */
        private double discountStep = 10;

        /** Whether a donation is suggested after a priority exposure. */
        private boolean donateWhenExhausted = false;

        public double getDiscountStep() {
            return discountStep;
        }

        public void setDiscountStep(double discountStep) {
            this.discountStep = discountStep;
        }

        public boolean isDonateWhenExhausted() {
            return donateWhenExhausted;
        }

        public void setDonateWhenExhausted(boolean donateWhenExhausted) {
            this.donateWhenExhausted = donateWhenExhausted;
        }
    }
}
