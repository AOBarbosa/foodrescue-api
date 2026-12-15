package br.com.seudominio.pharmarescue.domain;

import br.com.seudominio.perishrescue.domain.builders.ResourceBuilder;
import br.com.seudominio.perishrescue.domain.entities.PerishableResource;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.validation.constraints.AssertFalse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.hibernate.envers.Audited;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;

/**
 * A medicine or pharmacy product from one batch (hot spot 1 of the
 * PerishRescue framework).
 *
 * <p>A medicine box prints its expiry as a month ("VAL 03/2027"), valid until
 * the last day of that month. The medicine must still have some validity left
 * when it reaches the beneficiary, so its critical deadline is the end of the
 * expiry month minus a {@link #SAFETY_MARGIN_DAYS safety margin}, at the end
 * of that day. Unlike food and flowers, the deadline does not depend on the
 * pharmacy's opening hours: it is a calendar date.</p>
 *
 * <p>A controlled medicine (black stripe) cannot be registered at all, so it
 * never reaches an offer.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Entity
@Audited
@Table(name = "medicine_items")
@SuppressWarnings("serial")
public class MedicineItem extends PerishableResource {

    /** Days before the end of the expiry month when the medicine stops being offered. */
    public static final int SAFETY_MARGIN_DAYS = 30;

    @NotBlank
    @Column(name = "active_ingredient", nullable = false, length = 150)
    private String activeIngredient;

    @NotBlank
    @Column(name = "batch_number", nullable = false, length = 50)
    private String batchNumber;

    @NotNull
    @Convert(converter = YearMonthConverter.class)
    @Column(name = "batch_expiry", nullable = false)
    private YearMonth batchExpiry;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Stripe stripe;

    public MedicineItem() {
        super();
    }

    public static ResourceBuilder<MedicineItem> builder() {
        return new ResourceBuilder<>(MedicineItem::new);
    }

    /**
     * The end of the day, {@link #SAFETY_MARGIN_DAYS} days before the end of
     * the expiry month, or the end of the inventory expiration date when it
     * comes first.
     *
     * @param now the current date and time (unused: the deadline is fixed by the batch)
     * @return the medicine's critical deadline
     */
    @Override
    public LocalDateTime criticalDeadline(LocalDateTime now) {
        LocalDateTime endOfOfferPeriod = batchExpiry.atEndOfMonth().minusDays(SAFETY_MARGIN_DAYS)
                .atTime(LocalTime.MAX);
        if (getExpirationDate() == null) {
            return endOfOfferPeriod;
        }
        LocalDateTime endOfExpirationDate = getExpirationDate().atTime(LocalTime.MAX);
        return endOfExpirationDate.isBefore(endOfOfferPeriod) ? endOfExpirationDate : endOfOfferPeriod;
    }

    /**
     * Whether this is a controlled medicine. Bean Validation rejects it, so a
     * controlled medicine is refused when it is registered.
     *
     * @return {@code true} for a black-stripe medicine
     */
    @AssertFalse(message = "controlled medicines (black stripe) cannot be offered")
    public boolean isControlled() {
        return stripe == Stripe.BLACK;
    }

    /**
     * Whether the medicine needs a prescription to be rescued.
     *
     * @return {@code true} for a red-stripe medicine
     */
    public boolean requiresPrescription() {
        return stripe == Stripe.RED;
    }

    public String getActiveIngredient() {
        return activeIngredient;
    }

    public void setActiveIngredient(String activeIngredient) {
        this.activeIngredient = activeIngredient;
    }

    public String getBatchNumber() {
        return batchNumber;
    }

    public void setBatchNumber(String batchNumber) {
        this.batchNumber = batchNumber;
    }

    public YearMonth getBatchExpiry() {
        return batchExpiry;
    }

    public void setBatchExpiry(YearMonth batchExpiry) {
        this.batchExpiry = batchExpiry;
    }

    public Stripe getStripe() {
        return stripe;
    }

    public void setStripe(Stripe stripe) {
        this.stripe = stripe;
    }

    @Override
    public String toString() {
        return "MedicineItem [id=" + getId() + ", name=" + getName() + ", stripe=" + stripe + "]";
    }
}
