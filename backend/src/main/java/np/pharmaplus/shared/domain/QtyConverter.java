package np.pharmaplus.shared.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.math.BigDecimal;

/** Stores Qty as a DECIMAL(18,3) column. */
@Converter(autoApply = true)
public class QtyConverter implements AttributeConverter<Qty, BigDecimal> {

    @Override
    public BigDecimal convertToDatabaseColumn(Qty qty) {
        return qty == null ? null : qty.value();
    }

    @Override
    public Qty convertToEntityAttribute(BigDecimal value) {
        return value == null ? null : Qty.of(value);
    }
}