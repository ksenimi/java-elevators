package lift;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(60)
class SimulationTest {
    @Test void validation() { Checks.validation(); }
    @Test void routing() throws Exception { Checks.routing(); }
    @Test void selection() { Checks.selection(); }
    @Test void closing() throws Exception { Checks.closing(); }
    @Test void flow() throws Exception { Checks.flow(); }
}
