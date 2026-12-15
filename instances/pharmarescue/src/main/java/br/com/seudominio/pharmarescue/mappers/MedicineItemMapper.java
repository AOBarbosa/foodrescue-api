package br.com.seudominio.pharmarescue.mappers;

import br.com.seudominio.perishrescue.core.money.Money;
import br.com.seudominio.perishrescue.domain.mappers.ResourceTypeMapper;
import br.com.seudominio.pharmarescue.domain.MedicineItem;
import br.com.seudominio.pharmarescue.dtos.MedicineItemDTO;
import br.com.seudominio.pharmarescue.dtos.RegisterMedicineItemDTO;

import org.springframework.stereotype.Component;

/**
 * Converts between {@link MedicineItem} and its API DTOs.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Component
public class MedicineItemMapper
        implements ResourceTypeMapper<MedicineItem, RegisterMedicineItemDTO, MedicineItemDTO> {

    @Override
    public Class<MedicineItem> resourceType() {
        return MedicineItem.class;
    }

    @Override
    public MedicineItem toNewEntity(RegisterMedicineItemDTO request) {
        if (request == null) {
            return null;
        }
        MedicineItem item = MedicineItem.builder()
                .name(request.name())
                .category(request.category())
                .originalPrice(Money.of(request.originalPrice()))
                .photoUrl(request.photoUrl())
                .build();
        item.setActiveIngredient(request.activeIngredient());
        item.setBatchNumber(request.batchNumber());
        item.setBatchExpiry(request.batchExpiry());
        item.setStripe(request.stripe());
        return item;
    }

    @Override
    public MedicineItemDTO toDto(MedicineItem item) {
        if (item == null) {
            return null;
        }
        return new MedicineItemDTO(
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
                item.getActiveIngredient(),
                item.getBatchNumber(),
                item.getBatchExpiry(),
                item.getStripe());
    }
}
