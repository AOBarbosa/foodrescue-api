package br.com.seudominio.pharmarescue;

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

import java.time.LocalTime;
import java.time.YearMonth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The whole rescue flow of the PharmaRescue instance through the framework's
 * kernel: register a medicine, give it stock, publish an offer priced by
 * {@code MedicinePricingPolicy} (hot spot 2), reserve as a beneficiary under
 * the prescription and active-ingredient rules (hot spot 3) and confirm the
 * pickup.
 *
 * <p>Batches expire two years from now, so the time curve of the price is
 * still at 0% and only the large-batch bonus depends on the test.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pharmareservationflow;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.liquibase.enabled=false"
})
class PharmaRescueReservationFlowIntegrationTest {

    private static final String FAR_EXPIRY = YearMonth.now().plusYears(2).toString();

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
                .name("Farmacia 24h")
                .cnpj(String.valueOf(System.nanoTime()))
                .address("Av. Central, 500")
                .category("PHARMACY")
                .businessHours(LocalTime.MIN, LocalTime.of(23, 59, 59))
                .email("farmacia" + System.nanoTime() + "@example.com")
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

    /** Registers a medicine (R$ 20,00) with stock and offers it, checking the offer's price. */
    private Integer offer(String ingredient, String stripe, int stock, double expectedPrice) throws Exception {
        String item = body(postJson("/medicines", offererToken, """
                {"name": "Medicamento", "category": "geral", "originalPrice": 20.00,
                 "activeIngredient": "%s", "batchNumber": "L-77", "batchExpiry": "%s", "stripe": "%s"}
                """.formatted(ingredient, FAR_EXPIRY, stripe)).andExpect(status().isOk()));
        Integer itemId = JsonPath.read(item, "$.data.id");
        mockMvc.perform(patch("/medicines/" + itemId + "/inventory").header("Authorization", offererToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stockQuantity\": " + stock + "}"))
                .andExpect(status().isOk());
        String offer = body(postJson("/offers", offererToken, "{\"resourceId\": " + itemId + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.data.discountedPrice").value(expectedPrice)));
        return JsonPath.read(offer, "$.data.id");
    }

    private ResultActions reserve(int offerId, String attributes) throws Exception {
        return postJson("/reservations", beneficiaryToken,
                "{\"offerId\": " + offerId + ", \"quantity\": 1" + attributes + "}");
    }

    @Test
    void aPrescriptionMedicineIsReservedWithTheNumberAndPickedUp() throws Exception {
        // a small batch far from its deadline: full price
        Integer offerId = offer("amoxicilina", "RED", 10, 20.00);

        reserve(offerId, "")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.data.subErrors[0].code").value("PRESCRIPTION_REQUIRED"));

        String reservation = body(reserve(offerId, ", \"attributes\": {\"prescriptionNumber\": \"RX-2026-0042\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESERVED")));
        Integer reservationId = JsonPath.read(reservation, "$.data.id");
        String pickupCode = JsonPath.read(reservation, "$.data.pickupCode");

        postJson("/reservations/" + reservationId + "/pickup", offererToken,
                "{\"pickupCode\": \"" + pickupCode + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESCUED"));
    }

    @Test
    void oneOpenReservationPerActiveIngredientAcrossOffers() throws Exception {
        // a large batch gets the clearance bonus: 10% off
        Integer bigBatch = offer("dipirona", "FREE", 30, 18.00);
        Integer otherBrand = offer("DIPIRONA", "FREE", 10, 20.00);
        Integer otherIngredient = offer("loratadina", "FREE", 10, 20.00);

        String first = body(reserve(bigBatch, "").andExpect(status().isOk()));

        reserve(otherBrand, "")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.data.subErrors[0].code").value("ACTIVE_INGREDIENT_ALREADY_RESERVED"));
        reserve(otherIngredient, "").andExpect(status().isOk());

        // once the first one is picked up, the same ingredient can be reserved again
        postJson("/reservations/" + JsonPath.read(first, "$.data.id") + "/pickup", offererToken,
                "{\"pickupCode\": \"" + JsonPath.read(first, "$.data.pickupCode") + "\"}")
                .andExpect(status().isOk());
        reserve(otherBrand, "").andExpect(status().isOk());
    }
}
