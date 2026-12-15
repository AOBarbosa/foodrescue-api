package br.com.seudominio.pharmarescue.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Stores a {@link YearMonth} (the batch expiry printed on the box, e.g.
 * "03/2027") as the last day of that month in a {@code DATE} column.
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Converter
public class YearMonthConverter implements AttributeConverter<YearMonth, LocalDate> {

    @Override
    public LocalDate convertToDatabaseColumn(YearMonth month) {
        return month == null ? null : month.atEndOfMonth();
    }

    @Override
    public YearMonth convertToEntityAttribute(LocalDate date) {
        return date == null ? null : YearMonth.from(date);
    }
}
