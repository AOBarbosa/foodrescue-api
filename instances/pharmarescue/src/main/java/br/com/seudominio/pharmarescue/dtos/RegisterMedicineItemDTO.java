package br.com.seudominio.pharmarescue.dtos;

import br.com.seudominio.pharmarescue.domain.Stripe;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.YearMonth;

/**
 * Request body to register a medicine batch. Stock is set afterwards through
 * the inventory endpoint, as for every resource.
 *
 * @param name             the product name
 * @param category         free-text category (e.g. "analgesicos", "antibioticos")
 * @param originalPrice    the full price, positive
 * @param photoUrl         optional photo
 * @param activeIngredient the active ingredient
 * @param batchNumber      the batch (lote) number
 * @param batchExpiry      the batch expiry month printed on the box (e.g. "2027-03"), in the future
 * @param stripe           free, red or black stripe; black is refused
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public record RegisterMedicineItemDTO(
        @NotBlank String name,
        @NotBlank String category,
        @NotNull @Positive BigDecimal originalPrice,
        String photoUrl,
        @NotBlank String activeIngredient,
        @NotBlank String batchNumber,
        @NotNull @Future YearMonth batchExpiry,
        @NotNull Stripe stripe) {
}
