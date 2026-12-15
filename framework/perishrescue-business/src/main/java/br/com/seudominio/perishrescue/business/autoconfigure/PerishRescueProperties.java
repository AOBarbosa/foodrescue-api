package br.com.seudominio.perishrescue.business.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Every setting of the framework kernel, bound from {@code perishrescue.*}.
 *
 * <p>These settings tune the frozen spots only. The hot spots have no default
 * implementation in the kernel, so they have no settings here either: each
 * instance implements and configures its own. The web layer's settings
 * ({@code perishrescue.api.*}, {@code perishrescue.security.*}) live in
 * {@code PerishRescueWebProperties}.</p>
 *
 * <p>The scheduler periods ({@code *-interval-ms}) are also read by the
 * {@code @Scheduled} placeholders of the kernel's monitors, which resolve them
 * before any bean exists; the defaults declared here and there are the same.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@ConfigurationProperties(prefix = "perishrescue")
public class PerishRescueProperties {

    private final Pricing pricing = new Pricing();
    private final Forecast forecast = new Forecast();
    private final WasteRisk wasteRisk = new WasteRisk();
    private final Recommendation recommendation = new Recommendation();
    private final Surplus surplus = new Surplus();
    private final Reservation reservation = new Reservation();
    private final Lifecycle lifecycle = new Lifecycle();
    private final Offerer offerer = new Offerer();

    public Pricing getPricing() {
        return pricing;
    }

    public Forecast getForecast() {
        return forecast;
    }

    public WasteRisk getWasteRisk() {
        return wasteRisk;
    }

    public Recommendation getRecommendation() {
        return recommendation;
    }

    public Surplus getSurplus() {
        return surplus;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public Lifecycle getLifecycle() {
        return lifecycle;
    }

    public Offerer getOfferer() {
        return offerer;
    }

    /**
     * Pricing: the kernel's guard over the instance's policy and the repricing period.
     */
    public static class Pricing {

        /** Largest discount (%) any pricing policy may grant. */
        private double maxDiscount = 90;

        /** Period, in milliseconds, of the repricing of open offers. */
        private long repricingIntervalMs = 300_000;

        public double getMaxDiscount() {
            return maxDiscount;
        }

        public void setMaxDiscount(double maxDiscount) {
            this.maxDiscount = maxDiscount;
        }

        public long getRepricingIntervalMs() {
            return repricingIntervalMs;
        }

        public void setRepricingIntervalMs(long repricingIntervalMs) {
            this.repricingIntervalMs = repricingIntervalMs;
        }
    }

    /**
     * Demand forecast: eligibility and the sales history handed to the instance's strategy.
     */
    public static class Forecast {

        /** How the business is described to the forecast strategy (e.g. an AI model). */
        private String businessDescription = "um estabelecimento que vende itens perecíveis";

        /** Minimum number of past sales before a resource can be forecast. */
        private int minSales = 5;

        /** How many weeks of sales history are considered. */
        private int lookbackWeeks = 4;

        public String getBusinessDescription() {
            return businessDescription;
        }

        public void setBusinessDescription(String businessDescription) {
            this.businessDescription = businessDescription;
        }

        public int getMinSales() {
            return minSales;
        }

        public void setMinSales(int minSales) {
            this.minSales = minSales;
        }

        public int getLookbackWeeks() {
            return lookbackWeeks;
        }

        public void setLookbackWeeks(int lookbackWeeks) {
            this.lookbackWeeks = lookbackWeeks;
        }
    }

    /**
     * Waste risk assessment (UC06).
     */
    public static class WasteRisk {

        /** Risk (%) above which a resource is flagged as at risk of being wasted. */
        private double threshold = 70;

        public double getThreshold() {
            return threshold;
        }

        public void setThreshold(double threshold) {
            this.threshold = threshold;
        }
    }

    /**
     * Discount recommendations to the offerer (UC07).
     */
    public static class Recommendation {

        /** Hours a pending recommendation stays answerable. */
        private long ttlHours = 24;

        public long getTtlHours() {
            return ttlHours;
        }

        public void setTtlHours(long ttlHours) {
            this.ttlHours = ttlHours;
        }
    }

    /**
     * Reassessment of a surplus that persists after a discount (UC10).
     */
    public static class Surplus {

        /** Time before the end of the forecast window, in the window's unit, when a persisting risk is reassessed. */
        private long window = 3;

        /** Minimum minutes between two recommendations of the same resource. */
        private long cooldownMinutes = 60;

        /** Period, in milliseconds, of the reassessment. */
        private long reassessmentIntervalMs = 900_000;

        public long getWindow() {
            return window;
        }

        public void setWindow(long window) {
            this.window = window;
        }

        public long getCooldownMinutes() {
            return cooldownMinutes;
        }

        public void setCooldownMinutes(long cooldownMinutes) {
            this.cooldownMinutes = cooldownMinutes;
        }

        public long getReassessmentIntervalMs() {
            return reassessmentIntervalMs;
        }

        public void setReassessmentIntervalMs(long reassessmentIntervalMs) {
            this.reassessmentIntervalMs = reassessmentIntervalMs;
        }
    }

    /**
     * Reservation flow.
     */
    public static class Reservation {

        /** How long, in minutes, a reservation waits for pickup (never past the offer's deadline). */
        private long pickupToleranceMinutes = 120;

        public long getPickupToleranceMinutes() {
            return pickupToleranceMinutes;
        }

        public void setPickupToleranceMinutes(long pickupToleranceMinutes) {
            this.pickupToleranceMinutes = pickupToleranceMinutes;
        }
    }

    /**
     * Lifecycle monitoring.
     */
    public static class Lifecycle {

        /** Period, in milliseconds, of the expiration check. */
        private long checkIntervalMs = 60_000;

        public long getCheckIntervalMs() {
            return checkIntervalMs;
        }

        public void setCheckIntervalMs(long checkIntervalMs) {
            this.checkIntervalMs = checkIntervalMs;
        }
    }

    /**
     * Offerers.
     */
    public static class Offerer {

        /** Categories an offerer may declare; empty = any category. */
        private List<String> categories = new ArrayList<>();

        public List<String> getCategories() {
            return categories;
        }

        public void setCategories(List<String> categories) {
            this.categories = categories == null ? new ArrayList<>() : categories;
        }
    }
}
