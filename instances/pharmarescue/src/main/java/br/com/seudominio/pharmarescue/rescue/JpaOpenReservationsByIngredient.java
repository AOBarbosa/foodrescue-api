package br.com.seudominio.pharmarescue.rescue;

import br.com.seudominio.perishrescue.domain.enums.ReservationStatus;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Component;

/**
 * {@link OpenReservationsByIngredient} over JPA. The kernel's
 * {@code ReservationHistory} only knows units and periods; this query reads an
 * attribute of the instance's own resource ({@code MedicineItem.activeIngredient})
 * with {@code TREAT}, so the kernel stays unaware of medicines.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Component
public class JpaOpenReservationsByIngredient implements OpenReservationsByIngredient {

    private static final String QUERY = """
            SELECT COUNT(r) FROM Reservation r
              JOIN r.offer o
              JOIN TREAT(o.resource AS MedicineItem) m
             WHERE r.beneficiary.id = :beneficiaryId
               AND r.status = :status
               AND LOWER(m.activeIngredient) = LOWER(:activeIngredient)
            """;

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public long count(Long beneficiaryId, String activeIngredient) {
        return entityManager.createQuery(QUERY, Long.class)
                .setParameter("beneficiaryId", beneficiaryId)
                .setParameter("status", ReservationStatus.RESERVED)
                .setParameter("activeIngredient", activeIngredient)
                .getSingleResult();
    }
}
