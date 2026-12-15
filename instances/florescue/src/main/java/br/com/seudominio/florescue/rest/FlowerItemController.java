package br.com.seudominio.florescue.rest;

import br.com.seudominio.florescue.domain.FlowerItem;
import br.com.seudominio.florescue.dtos.FlowerItemDTO;
import br.com.seudominio.florescue.dtos.RegisterFlowerItemDTO;
import br.com.seudominio.florescue.mappers.FlowerItemMapper;
import br.com.seudominio.perishrescue.business.services.ResourceService;
import br.com.seudominio.perishrescue.rest.controller.AbstractResourceController;

import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Flower item endpoints under {@code /flowers}. Registration, listing and
 * inventory come from the framework's {@link AbstractResourceController}.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@Tag(name = "Flowers", description = "Flower item registration, listing and inventory management")
@RestController
@RequestMapping("/flowers")
public class FlowerItemController
        extends AbstractResourceController<FlowerItem, RegisterFlowerItemDTO, FlowerItemDTO> {

    public FlowerItemController(ResourceService resourceService, FlowerItemMapper mapper) {
        super(resourceService, mapper);
    }
}
