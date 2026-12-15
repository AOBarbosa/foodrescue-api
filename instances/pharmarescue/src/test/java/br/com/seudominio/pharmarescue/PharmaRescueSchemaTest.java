package br.com.seudominio.pharmarescue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Builds the schema with the real Liquibase changelogs (kernel + PharmaRescue)
 * on H2 in PostgreSQL mode, and lets Hibernate validate the mapping against
 * it: the context only starts if {@code medicine_items} matches
 * {@code MedicineItem}.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pharmaschema;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.liquibase.enabled=true"
})
class PharmaRescueSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void theLiquibaseSchemaMatchesTheMedicineMapping() {
        Integer tables = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name IN ('medicine_items', 'medicine_items_aud')",
                Integer.class);

        assertThat(tables).isEqualTo(2);
    }
}
