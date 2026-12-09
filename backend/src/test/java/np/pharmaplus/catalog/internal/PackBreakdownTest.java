package np.pharmaplus.catalog.internal;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PackBreakdownTest {

    private static final List<PackBreakdown.Pack> PACKS = List.of(
            new PackBreakdown.Pack("Tablet", BigDecimal.ONE),
            new PackBreakdown.Pack("Strip", new BigDecimal("10")),
            new PackBreakdown.Pack("Box", new BigDecimal("100")));

    @Test
    void largestPacksFirst() {
        assertThat(PackBreakdown.of(new BigDecimal("125"), PACKS)).containsExactly(
                new PackBreakdown.Line("Box", BigDecimal.ONE),
                new PackBreakdown.Line("Strip", new BigDecimal("2")),
                new PackBreakdown.Line("Tablet", new BigDecimal("5")));
    }

    @Test
    void exactMultiplesAndZero() {
        assertThat(PackBreakdown.of(new BigDecimal("200"), PACKS)).containsExactly(new PackBreakdown.Line("Box", new BigDecimal("2")));
        assertThat(PackBreakdown.of(BigDecimal.ZERO, PACKS)).isEmpty();
    }

    @Test
    void toBaseMultiplies() {
        assertThat(PackBreakdown.toBase(new BigDecimal("3"), new BigDecimal("10"))).isEqualByComparingTo("30");
    }
}