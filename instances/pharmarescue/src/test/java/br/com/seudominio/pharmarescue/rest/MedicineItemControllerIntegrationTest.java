package br.com.seudominio.pharmarescue.rest;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.YearMonth;
import java.time.LocalTime;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The {@code /medicines} endpoints end to end: request binding, the instance's
 * DTO constraints, the refusal of controlled medicines, JWT security and
 * JOINED persistence of {@code MedicineItem}.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:medicinecontroller;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.liquibase.enabled=false"
})
class MedicineItemControllerIntegrationTest {

    private static final String EXPIRY = YearMonth.now().plusMonths(6).toString();

    private static final String DIPYRONE = """
            {
              "name": "Dipirona 500mg",
              "category": "analgesicos",
              "originalPrice": 12.50,
              "activeIngredient": "dipirona monoidratada",
              "batchNumber": "L2026-118",
              "batchExpiry": "%s",
              "stripe": "%s"
            }
            """;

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
                .name("Farmacia Popular")
                .cnpj(String.valueOf(System.nanoTime()))
                .address("Av. Central, 500")
                .category("PHARMACY")
                .businessHours(LocalTime.of(8, 0), LocalTime.of(22, 0))
                .email("farmacia" + System.nanoTime() + "@example.com")
                .passwordHash("hash")
                .build());
        offererToken = "Bearer " + jwtTokenProvider.generateToken(offerer.getId(), UserRole.OFFERER);
    }

    private ResultActions register(String json) throws Exception {
        return mockMvc.perform(post("/medicines").header("Authorization", offererToken)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void registersAMedicineAndListsItBackWithItsMedicineAttributes() throws Exception {
        register(DIPYRONE.formatted(EXPIRY, "FREE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.activeIngredient").value("dipirona monoidratada"))
                .andExpect(jsonPath("$.data.batchNumber").value("L2026-118"))
                .andExpect(jsonPath("$.data.batchExpiry").value(EXPIRY))
                .andExpect(jsonPath("$.data.stripe").value("FREE"));

        mockMvc.perform(get("/medicines").header("Authorization", offererToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].name").value("Dipirona 500mg"));
    }

    @Test
    void refusesAControlledMedicine() throws Exception {
        register(DIPYRONE.formatted(EXPIRY, "BLACK"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.data.subErrors[0].field").value("controlled"));

        mockMvc.perform(get("/medicines").header("Authorization", offererToken))
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void refusesAnExpiredBatchOrAMissingStripe() throws Exception {
        register(DIPYRONE.formatted(YearMonth.now().minusMonths(1), "FREE"))
                .andExpect(status().isBadRequest());
        register(DIPYRONE.formatted(EXPIRY, "FREE").replace("\"stripe\": \"FREE\"", "\"stripe\": null"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refusesARequestWithoutATokenAndABeneficiary() throws Exception {
        mockMvc.perform(post("/medicines").contentType(MediaType.APPLICATION_JSON)
                        .content(DIPYRONE.formatted(EXPIRY, "FREE")))
                .andExpect(status().isUnauthorized());

        String beneficiaryToken = "Bearer " + jwtTokenProvider.generateToken(999L, UserRole.BENEFICIARY);
        mockMvc.perform(post("/medicines").header("Authorization", beneficiaryToken)
                        .contentType(MediaType.APPLICATION_JSON).content(DIPYRONE.formatted(EXPIRY, "FREE")))
                .andExpect(status().isForbidden());
    }
}
