package br.com.seudominio.florescue.rest;

import br.com.seudominio.perishrescue.domain.entities.Offerer;
import br.com.seudominio.perishrescue.persistence.repositories.OffererRepository;
import br.com.seudominio.perishrescue.rest.security.JwtTokenProvider;
import br.com.seudominio.perishrescue.rest.security.UserRole;

import jakarta.servlet.Filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The {@code /flowers} endpoints end to end: request binding, the instance's
 * DTO constraints, JWT security and JOINED persistence of {@code FlowerItem}.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flowercontroller;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.liquibase.enabled=false"
})
class FlowerItemControllerIntegrationTest {

    private static final String VALID_ROSES = """
            {
              "name": "Rosas vermelhas",
              "category": "rosas",
              "originalPrice": 4.00,
              "species": "Rosa gallica",
              "flowerType": "CUT_FLOWER",
              "harvestDate": "%s",
              "vaseLifeDays": 7
            }
            """.formatted(LocalDate.now());

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private OffererRepository offererRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private MockMvc mockMvc;
    private String offererToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();

        Offerer offerer = offererRepository.save(Offerer.builder()
                .name("Floricultura Primavera")
                .cnpj(String.valueOf(System.nanoTime()))
                .address("Rua das Flores, 123")
                .category("FLOWER_SHOP")
                .businessHours(LocalTime.of(8, 0), LocalTime.of(18, 0))
                .email("primavera" + System.nanoTime() + "@example.com")
                .passwordHash("hash")
                .build());
        offererToken = "Bearer " + jwtTokenProvider.generateToken(offerer.getId(), UserRole.OFFERER);
    }

    @Test
    void registersAFlowerAndListsItBackWithItsFlowerAttributes() throws Exception {
        mockMvc.perform(post("/flowers").header("Authorization", offererToken)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_ROSES))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.species").value("Rosa gallica"))
                .andExpect(jsonPath("$.data.flowerType").value("CUT_FLOWER"))
                .andExpect(jsonPath("$.data.harvestDate").value(LocalDate.now().toString()))
                .andExpect(jsonPath("$.data.vaseLifeDays").value(7));

        mockMvc.perform(get("/flowers").header("Authorization", offererToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].name").value("Rosas vermelhas"));
    }

    @Test
    void rejectsAFlowerHarvestedInTheFuture() throws Exception {
        String tomorrow = VALID_ROSES.replace(LocalDate.now().toString(), LocalDate.now().plusDays(1).toString());

        mockMvc.perform(post("/flowers").header("Authorization", offererToken)
                        .contentType(MediaType.APPLICATION_JSON).content(tomorrow))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAFlowerWithoutVaseLifeOrType() throws Exception {
        mockMvc.perform(post("/flowers").header("Authorization", offererToken)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                { "name": "Rosas", "category": "rosas", "originalPrice": 4.00,
                                  "species": "Rosa gallica", "harvestDate": "2026-01-01", "vaseLifeDays": 0 }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refusesARequestWithoutATokenAndABeneficiary() throws Exception {
        mockMvc.perform(post("/flowers").contentType(MediaType.APPLICATION_JSON).content(VALID_ROSES))
                .andExpect(status().isUnauthorized());

        String beneficiaryToken = "Bearer " + jwtTokenProvider.generateToken(999L, UserRole.BENEFICIARY);
        mockMvc.perform(post("/flowers").header("Authorization", beneficiaryToken)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_ROSES))
                .andExpect(status().isForbidden());
    }
}
