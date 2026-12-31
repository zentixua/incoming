package ua.zentix.blast.run;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import ua.zentix.blast.law.Charge;

class ChargesTest {
    /** One block that counts for thousands is all of them, and no more than the laws look at. */
    @Test
    void manyInOneStayWithinTheLaws() {
        assertEquals(19.2, Charges.kg(4, 1), 1e-9);
        assertEquals(96_000, Charges.kg(4, 5000), 1e-6);
        assertEquals(Charge.MOST, Charges.kg(4, 50_000));
        assertEquals(Charge.MOST, Charges.kg(5000, 1));
    }
}
