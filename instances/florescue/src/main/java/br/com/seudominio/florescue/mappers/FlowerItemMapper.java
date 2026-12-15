package br.com.seudominio.florescue.mappers;

import br.com.seudominio.florescue.domain.FlowerItem;
import br.com.seudominio.florescue.dtos.FlowerItemDTO;
import br.com.seudominio.florescue.dtos.RegisterFlowerItemDTO;
import br.com.seudominio.perishrescue.core.money.Money;
import br.com.seudominio.perishrescue.domain.mappers.ResourceTypeMapper;

import org.springframework.stereotype.Component;

/**
 * Converts between {@link FlowerItem} and its API DTOs.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@Component
public class FlowerItemMapper implements ResourceTypeMapper<FlowerItem, RegisterFlowerItemDTO, FlowerItemDTO> {

    @Override
    public Class<FlowerItem> resourceType() {
        return FlowerItem.class;
    }

    @Override
    public FlowerItem toNewEntity(RegisterFlowerItemDTO request) {
        if (request == null) {
            return null;
        }
        FlowerItem item = FlowerItem.builder()
                .name(request.name())
                .category(request.category())
                .originalPrice(Money.of(request.originalPrice()))
                .photoUrl(request.photoUrl())
                .build();
        item.setSpecies(request.species());
        item.setFlowerType(request.flowerType());
        item.setHarvestDate(request.harvestDate());
        item.setVaseLifeDays(request.vaseLifeDays());
        return item;
    }

    @Override
    public FlowerItemDTO toDto(FlowerItem item) {
        if (item == null) {
            return null;
        }
        return new FlowerItemDTO(
                item.getId(),
                item.getName(),
                item.getCategory(),
                item.getOriginalPrice().amount(),
                item.getCurrentPrice().amount(),
                item.getPhotoUrl(),
                item.getStockQuantity(),
                item.getExpirationDate(),
                item.getOfferer().getId(),
                item.getModificationDate(),
                item.getSpecies(),
                item.getFlowerType(),
                item.getHarvestDate(),
                item.getVaseLifeDays());
    }
}
