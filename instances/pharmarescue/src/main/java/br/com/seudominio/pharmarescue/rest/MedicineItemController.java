package br.com.seudominio.pharmarescue.rest;

import br.com.seudominio.perishrescue.business.services.ResourceService;
import br.com.seudominio.perishrescue.rest.controller.AbstractResourceController;
import br.com.seudominio.pharmarescue.domain.MedicineItem;
import br.com.seudominio.pharmarescue.dtos.MedicineItemDTO;
import br.com.seudominio.pharmarescue.dtos.RegisterMedicineItemDTO;
import br.com.seudominio.pharmarescue.mappers.MedicineItemMapper;

import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Medicine item endpoints under {@code /medicines}. Registration, listing and
 * inventory come from the framework's {@link AbstractResourceController}.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Tag(name = "Medicines", description = "Medicine registration, listing and inventory management")
@RestController
@RequestMapping("/medicines")
public class MedicineItemController
        extends AbstractResourceController<MedicineItem, RegisterMedicineItemDTO, MedicineItemDTO> {

    public MedicineItemController(ResourceService resourceService, MedicineItemMapper mapper) {
        super(resourceService, mapper);
    }
}
