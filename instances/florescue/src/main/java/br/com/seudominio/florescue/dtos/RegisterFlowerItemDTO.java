package br.com.seudominio.florescue.dtos;

import br.com.seudominio.florescue.domain.FlowerType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Request body to register a flower item. Stock and expiration date are set
 * afterwards through the inventory endpoint, as for every resource.
 *
 * @param name          the product name
 * @param category      free-text category (e.g. "rosas", "orquideas")
 * @param originalPrice the full price, positive
 * @param photoUrl      optional photo
 * @param species       the flower species
 * @param flowerType    cut flower, potted plant or arrangement
 * @param harvestDate   the day the flower was cut, not in the future
 * @param vaseLifeDays  how many days the flower lasts after the harvest, positive
 * @author André Barbosa
 * @since 1.0.0
 */
public record RegisterFlowerItemDTO(
        @NotBlank String name,
        @NotBlank String category,
        @NotNull @Positive BigDecimal originalPrice,
        String photoUrl,
        @NotBlank String species,
        @NotNull FlowerType flowerType,
        @NotNull @PastOrPresent LocalDate harvestDate,
        @Positive int vaseLifeDays) {
}
