package dev.devpath;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void moduleBoundariesHold() {
        ApplicationModules.of(DevpathApplication.class).verify();
    }
}
