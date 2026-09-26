package eu.bcz.micetpvp.postmatchinv;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class PostMatchHealthFormatter {

    private PostMatchHealthFormatter() {
    }

    public static String format(double health) {
        return BigDecimal.valueOf(health).setScale(2, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }
}
