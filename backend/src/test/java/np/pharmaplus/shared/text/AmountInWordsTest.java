package np.pharmaplus.shared.text;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AmountInWordsTest {

    private static String w(String amount) {
        return AmountInWords.rupees(new BigDecimal(amount));
    }

    @Test
    void usesNepaliGrouping() {
        assertThat(w("0")).isEqualTo("Rupees Zero Only");
        assertThat(w("30.00")).isEqualTo("Rupees Thirty Only");
        assertThat(w("1234.50")).isEqualTo("Rupees One Thousand Two Hundred Thirty-Four and Fifty Paisa Only");
        assertThat(w("100000")).isEqualTo("Rupees One Lakh Only");
        assertThat(w("123456789.05"))
                .isEqualTo("Rupees Twelve Crore Thirty-Four Lakh Fifty-Six Thousand Seven Hundred Eighty-Nine and Five Paisa Only");
        assertThat(w("1500000000")).isEqualTo("Rupees One Hundred Fifty Crore Only");
    }

    @Test
    void roundsToPaisaFirst_andRefusesNegatives() {
        assertThat(w("999.995")).isEqualTo("Rupees One Thousand Only");
        assertThat(AmountInWords.rupees(null)).isNull();
        assertThatThrownBy(() -> w("-1")).isInstanceOf(IllegalArgumentException.class);
    }
}