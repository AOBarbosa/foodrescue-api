package br.com.seudominio.pharmarescue.rescue;

/**
 * How many reservations a beneficiary still holds (not picked up yet) for
 * medicines with a given active ingredient. Kept as an interface so the rule
 * can be tested without a database.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@FunctionalInterface
public interface OpenReservationsByIngredient {

    /**
     * Open reservations of the beneficiary for the active ingredient.
     *
     * @param beneficiaryId    the beneficiary
     * @param activeIngredient the active ingredient, compared ignoring case
     * @return how many reservations are still held
     */
    long count(Long beneficiaryId, String activeIngredient);
}
