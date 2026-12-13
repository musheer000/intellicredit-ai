package com.intellicredit.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SsrfGuardTest {

    private final SsrfGuard guard = new SsrfGuard();

    @Test
    void blocksLoopbackMetadataAndFileSchemes() {
        assertThatThrownBy(() -> guard.validateExternalUrl("http://127.0.0.1:8080/admin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SSRF blocked");

        assertThatThrownBy(() -> guard.validateExternalUrl("http://169.254.169.254/latest/meta-data/"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SSRF blocked");

        assertThatThrownBy(() -> guard.validateExternalUrl("file:///etc/passwd"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SSRF blocked");
    }

    @Test
    void allowsPublicHttpsUrl() {
        assertThatCode(() -> guard.validateExternalUrl("https://example.com/statements.pdf"))
                .doesNotThrowAnyException();
    }
}
