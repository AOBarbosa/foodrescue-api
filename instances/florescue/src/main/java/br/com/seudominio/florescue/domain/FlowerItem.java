package br.com.seudominio.florescue.domain;

import br.com.seudominio.perishrescue.domain.builders.ResourceBuilder;
import br.com.seudominio.perishrescue.domain.entities.PerishableResource;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.hibernate.envers.Audited;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * A flower product (hot spot 1 of the PerishRescue framework).
 *
 * <p>A flower starts losing value on the day it is cut, not when the shop
 * closes: its life starts at {@link #getHarvestDate() harvest} and lasts
 * {@link #getVaseLifeDays() vaseLifeDays} days. Its critical deadline is the
 * shop's closing time on the last day of that vase life, or the end of the
 * expiration date when one is set and comes first.</p>
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@Entity
@Audited
@Table(name = "flower_items")
@SuppressWarnings("serial")
public class FlowerItem extends PerishableResource {

    @NotBlank
    @Column(nullable = false, length = 100)
    private String species;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "flower_type", nullable = false, length = 20)
    private FlowerType flowerType;

    @NotNull
    @Column(name = "harvest_date", nullable = false)
    private LocalDate harvestDate;

    @Positive
    @Column(name = "vase_life_days", nullable = false)
    private int vaseLifeDays;

    public FlowerItem() {
        super();
    }

    public static ResourceBuilder<FlowerItem> builder() {
        return new ResourceBuilder<>(FlowerItem::new);
    }

    /**
     * The flower's life starts when it is cut.
     *
     * @return the start of the harvest day
     */
    @Override
    public LocalDateTime lifecycleStart() {
        return harvestDate == null ? super.lifecycleStart() : harvestDate.atStartOfDay();
    }

    /**
     * The shop's closing time on the last day of the vase life, or the end of
     * the expiration date when it comes first.
     *
     * @param now the current date and time (unused: the deadline is fixed by the harvest)
     * @return the flower's critical deadline
     */
    @Override
    public LocalDateTime criticalDeadline(LocalDateTime now) {
        LocalDateTime endOfVaseLife = harvestDate.plusDays(vaseLifeDays).atTime(getOfferer().getClosingTime());
        if (getExpirationDate() == null) {
            return endOfVaseLife;
        }
        LocalDateTime endOfExpirationDate = getExpirationDate().atTime(LocalTime.MAX);
        return endOfExpirationDate.isBefore(endOfVaseLife) ? endOfExpirationDate : endOfVaseLife;
    }

    public boolean isCutFlower() {
        return flowerType == FlowerType.CUT_FLOWER;
    }

    public String getSpecies() {
        return species;
    }

    public void setSpecies(String species) {
        this.species = species;
    }

    public FlowerType getFlowerType() {
        return flowerType;
    }

    public void setFlowerType(FlowerType flowerType) {
        this.flowerType = flowerType;
    }

    public LocalDate getHarvestDate() {
        return harvestDate;
    }

    public void setHarvestDate(LocalDate harvestDate) {
        this.harvestDate = harvestDate;
    }

    public int getVaseLifeDays() {
        return vaseLifeDays;
    }

    public void setVaseLifeDays(int vaseLifeDays) {
        this.vaseLifeDays = vaseLifeDays;
    }

    @Override
    public String toString() {
        return "FlowerItem [id=" + getId() + ", name=" + getName() + ", flowerType=" + flowerType + "]";
    }
}
