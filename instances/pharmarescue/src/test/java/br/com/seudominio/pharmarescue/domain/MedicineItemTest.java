package br.com.seudominio.pharmarescue.domain;

import br.com.seudominio.perishrescue.domain.entities.Offerer;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class MedicineItemTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

    private static MedicineItem medicine(Stripe stripe, YearMonth expiry, LocalTime closing) {
        Offerer offerer = Offerer.builder().businessHours(LocalTime.of(8, 0), closing).build();
        MedicineItem item = MedicineItem.builder().offerer(offerer).build();
        item.setStripe(stripe);
        item.setBatchExpiry(expiry);
        return item;
    }

    @Test
    void theDeadlineIsTheEndOfTheExpiryMonthMinusTheSafetyMargin() {
        MedicineItem item = medicine(Stripe.FREE, YearMonth.of(2027, 3), LocalTime.of(22, 0));

        // "VAL 03/2027" is valid until March 31; 30 days before that is March 1
        assertThat(item.criticalDeadline(NOW)).isEqualTo(LocalDate.of(2027, 3, 1).atTime(LocalTime.MAX));
    }

    @Test
    void theDeadlineDoesNotDependOnOpeningHours() {
        YearMonth expiry = YearMonth.of(2027, 3);

        assertThat(medicine(Stripe.FREE, expiry, LocalTime.of(18, 0)).criticalDeadline(NOW))
                .isEqualTo(medicine(Stripe.FREE, expiry, LocalTime.of(23, 0)).criticalDeadline(NOW));
    }

    @Test
    void anEarlierInventoryExpirationDateWins() {
        MedicineItem item = medicine(Stripe.FREE, YearMonth.of(2027, 6), LocalTime.of(22, 0));
        item.setExpirationDate(LocalDate.of(2027, 1, 10));

        assertThat(item.criticalDeadline(NOW)).isEqualTo(LocalDate.of(2027, 1, 10).atTime(LocalTime.MAX));
    }

    @Test
    void onlyRedStripeMedicinesNeedAPrescription() {
        assertThat(medicine(Stripe.RED, YearMonth.of(2027, 6), LocalTime.NOON).requiresPrescription()).isTrue();
        assertThat(medicine(Stripe.FREE, YearMonth.of(2027, 6), LocalTime.NOON).requiresPrescription()).isFalse();
    }

    @Test
    void beanValidationRefusesControlledMedicines() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        assertThat(validator.validateProperty(medicine(Stripe.BLACK, YearMonth.of(2027, 6), LocalTime.NOON),
                "controlled"))
                .extracting(violation -> violation.getMessage())
                .containsExactly("controlled medicines (black stripe) cannot be offered");
        assertThat(validator.validateProperty(medicine(Stripe.RED, YearMonth.of(2027, 6), LocalTime.NOON),
                "controlled")).isEmpty();
    }

    @Test
    void theExpiryMonthIsStoredAsTheLastDayOfTheMonth() {
        YearMonthConverter converter = new YearMonthConverter();

        assertThat(converter.convertToDatabaseColumn(YearMonth.of(2028, 2))).isEqualTo(LocalDate.of(2028, 2, 29));
        assertThat(converter.convertToEntityAttribute(LocalDate.of(2028, 2, 29))).isEqualTo(YearMonth.of(2028, 2));
    }
}
