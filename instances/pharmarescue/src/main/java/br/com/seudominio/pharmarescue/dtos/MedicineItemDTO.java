package br.com.seudominio.pharmarescue.dtos;

import br.com.seudominio.pharmarescue.domain.Stripe;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

/**
 * A medicine item as returned by the API.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public record MedicineItemDTO(
        Long id,
        String name,
        String category,
        BigDecimal originalPrice,
        BigDecimal currentPrice,
        String photoUrl,
        int stockQuantity,
        LocalDate expirationDate,
        Long offererId,
        LocalDateTime modificationDate,
        String activeIngredient,
        String batchNumber,
        YearMonth batchExpiry,
        Stripe stripe) {
}
