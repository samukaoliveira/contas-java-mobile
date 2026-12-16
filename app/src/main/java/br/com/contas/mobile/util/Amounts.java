package br.com.contas.mobile.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

public final class Amounts {
    private static final Locale BRAZIL = new Locale("pt", "BR");
    private Amounts() {}

    public static BigDecimal parse(String text) {
        if (text == null || text.trim().isEmpty()) throw new IllegalArgumentException("Informe o valor.");
        String s = text.trim().replace("R$", "").replace(" ", "");
        if (s.contains(",")) s = s.replace(".", "").replace(',', '.');
        if (!s.matches("-?[0-9]+(\\.[0-9]{1,2})?"))
            throw new IllegalArgumentException("Valor inválido. Use até duas casas decimais.");
        BigDecimal value = new BigDecimal(s).setScale(2, RoundingMode.UNNECESSARY);
        if (value.abs().compareTo(new BigDecimal("999999999999.99")) > 0)
            throw new IllegalArgumentException("Valor acima do limite.");
        return value;
    }

    public static String format(BigDecimal value) {
        return NumberFormat.getCurrencyInstance(BRAZIL).format(value == null ? BigDecimal.ZERO : value);
    }

    public static String input(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP)
                .toPlainString().replace('.', ',');
    }
}
