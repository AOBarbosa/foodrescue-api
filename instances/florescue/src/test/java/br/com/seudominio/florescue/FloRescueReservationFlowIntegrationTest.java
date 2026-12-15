package br.com.seudominio.florescue;

import br.com.seudominio.perishrescue.domain.entities.Beneficiary;
import br.com.seudominio.perishrescue.domain.entities.Offerer;
import br.com.seudominio.perishrescue.persistence.repositories.BeneficiaryRepository;
import br.com.seudominio.perishrescue.persistence.repositories.OffererRepository;
import br.com.seudominio.perishrescue.rest.security.JwtTokenProvider;
import br.com.seudominio.perishrescue.rest.security.UserRole;

import com.jayway.jsonpath.JsonPath;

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

import java.time.LocalDate;
import java.time.LocalTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The whole rescue flow of the FloRescue instance through the framework's
 * kernel: register flowers, give them stock, publish an offer priced by
 * {@code FlowerPricingPolicy} (hot spot 2), reserve as a beneficiary under
 * the bunch rule (hot spot 3) and confirm the pickup.
 *
 * <p>The shop is open all day and the closing margin is zero, so the
 * time-dependent rules never depend on the time the build runs.</p>
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:floreservationflow;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.liquibase.enabled=false",
        "florescue.rescue.pickup-margin-minutes=0"
})
class FloRescueReservationFlowIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private OffererRepository offererRepository;

    @Autowired
    private BeneficiaryRepository beneficiaryRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private MockMvc mockMvc;
    private String offererToken;
    private String beneficiaryToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();

        Offerer offerer = offererRepository.save(Offerer.builder()
                .name("Floricultura 24h")
                .cnpj(String.valueOf(System.nanoTime()))
                .address("Rua das Flores, 123")
                .category("FLOWER_SHOP")
                .businessHours(LocalTime.MIN, LocalTime.of(23, 59, 59))
                .email("flores" + System.nanoTime() + "@example.com")
                .passwordHash("hash")
                .build());
        Beneficiary beneficiary = beneficiaryRepository.save(Beneficiary.builder()
                .name("Joana")
                .document(String.valueOf(System.nanoTime()).substring(0, 11))
                .email("joana" + System.nanoTime() + "@example.com")
                .passwordHash("hash")
                .build());
        offererToken = "Bearer " + jwtTokenProvider.generateToken(offerer.getId(), UserRole.OFFERER);
        beneficiaryToken = "Bearer " + jwtTokenProvider.generateToken(beneficiary.getId(), UserRole.BENEFICIARY);
    }

    private String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private ResultActions postJson(String url, String token, String json) throws Exception {
        return mockMvc.perform(post(url).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private Integer registerWithStock(String flowerType, LocalDate harvest, int vaseLifeDays, int stock)
            throws Exception {
        String item = body(postJson("/flowers", offererToken, """
                {"name": "Flores do dia", "category": "flores", "originalPrice": 10.00,
                 "species": "Rosa gallica", "flowerType": "%s", "harvestDate": "%s", "vaseLifeDays": %d}
                """.formatted(flowerType, harvest, vaseLifeDays)).andExpect(status().isOk()));
        Integer itemId = JsonPath.read(item, "$.data.id");
        mockMvc.perform(patch("/flowers/" + itemId + "/inventory").header("Authorization", offererToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stockQuantity\": " + stock + "}"))
                .andExpect(status().isOk());
        return itemId;
    }

    @Test
    void reservesCutFlowersInBunchesAndPicksThemUp() throws Exception {
        // roses cut 10 days ago with a 10-day vase life: their last day, over 90% of the life gone
        Integer itemId = registerWithStock("CUT_FLOWER", LocalDate.now().minusDays(10), 10, 20);

        // the offer is priced by FlowerPricingPolicy: 60% off at the end of the vase life
        String offer = body(postJson("/offers", offererToken, "{\"resourceId\": " + itemId + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.data.discountedPrice").value(4.00)));
        Integer offerId = JsonPath.read(offer, "$.data.id");

        // 3 stems is not a whole bunch of 5
        postJson("/reservations", beneficiaryToken, "{\"offerId\": " + offerId + ", \"quantity\": 3}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.data.subErrors[0].code").value("BUNCH_SIZE_REQUIRED"));

        // a bunch of 5 is reserved and held in the stock
        String reservation = body(postJson("/reservations", beneficiaryToken,
                "{\"offerId\": " + offerId + ", \"quantity\": 5}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESERVED")));
        Integer reservationId = JsonPath.read(reservation, "$.data.id");
        String pickupCode = JsonPath.read(reservation, "$.data.pickupCode");
        mockMvc.perform(get("/flowers/" + itemId).header("Authorization", offererToken))
                .andExpect(jsonPath("$.data.stockQuantity").value(15));

        // the shop confirms the pickup
        postJson("/reservations/" + reservationId + "/pickup", offererToken,
                "{\"pickupCode\": \"" + pickupCode + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESCUED"));
    }

    @Test
    void pottedPlantsAreReservedOneByOne() throws Exception {
        Integer itemId = registerWithStock("POTTED_PLANT", LocalDate.now(), 30, 3);
        String offer = body(postJson("/offers", offererToken, "{\"resourceId\": " + itemId + "}")
                .andExpect(status().isOk()));
        Integer offerId = JsonPath.read(offer, "$.data.id");

        postJson("/reservations", beneficiaryToken, "{\"offerId\": " + offerId + ", \"quantity\": 1}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESERVED"));
    }
}
