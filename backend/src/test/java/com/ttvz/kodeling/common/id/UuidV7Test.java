package com.ttvz.kodeling.common.id;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidV7Test {

    @Test
    void generatesVersion7Rfc9562UuidsInMonotonicOrder() {
        UUID previous = UuidV7.generate();
        assertThat(previous.version()).isEqualTo(7);
        assertThat(previous.variant()).isEqualTo(2);

        for (int i = 0; i < 1000; i++) {
            UUID current = UuidV7.generate();
            assertThat(current.version()).isEqualTo(7);
            assertThat(current.variant()).isEqualTo(2);
            assertThat(current.toString()).isGreaterThan(previous.toString());
            previous = current;
        }
    }
}
