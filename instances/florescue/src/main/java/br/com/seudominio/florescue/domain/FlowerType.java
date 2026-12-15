package br.com.seudominio.florescue.domain;

/**
 * What kind of flower product a {@link FlowerItem} is.
 *
 * @author André Barbosa
 * @since 1.0.0
 */
public enum FlowerType {

    /** Cut stems, sold in bunches and picked up on the day they are reserved. */
    CUT_FLOWER,

    /** A plant in a pot, which lasts for weeks. */
    POTTED_PLANT,

    /** A ready-made arrangement or bouquet. */
    ARRANGEMENT
}
