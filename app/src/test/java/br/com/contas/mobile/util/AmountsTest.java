package br.com.contas.mobile.util;

import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.*;

public class AmountsTest {
    @Test public void parsesBrazilianAndDecimalValues() {
        assertEquals(new BigDecimal("1234.56"), Amounts.parse("R$ 1.234,56"));
        assertEquals(new BigDecimal("-10.50"), Amounts.parse("-10,50"));
        assertEquals(new BigDecimal("12.30"), Amounts.parse("12.3"));
        assertEquals(new BigDecimal("7.00"), Amounts.parse("7"));
    }
    @Test public void roundTripsInput() {
        BigDecimal value = new BigDecimal("987654.32");
        assertEquals(value, Amounts.parse(Amounts.input(value)));
    }
    @Test public void rejectsInvalidValues() {
        for (String text : new String[]{"", "abc", "1,234", "1.2.3", "1000000000000", "--1"}) {
            try { Amounts.parse(text); fail(text); } catch (IllegalArgumentException expected) {}
        }
    }
}
