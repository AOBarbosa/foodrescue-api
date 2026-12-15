package br.com.seudominio.pharmarescue.domain;

/**
 * The stripe (tarja) on a medicine's box, which tells whether it needs a
 * prescription.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
public enum Stripe {

    /** No stripe: over-the-counter, no prescription needed. */
    FREE,

    /** Red stripe: sold only with a prescription. */
    RED,

    /** Black stripe: controlled medicine, which this instance never offers. */
    BLACK
}
