package br.com.seudominio.florescue.dtos;

import br.com.seudominio.florescue.domain.FlowerType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A flower item as returned by the API.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public record FlowerItemDTO(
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
        String species,
        FlowerType flowerType,
        LocalDate harvestDate,
        int vaseLifeDays) {
}
