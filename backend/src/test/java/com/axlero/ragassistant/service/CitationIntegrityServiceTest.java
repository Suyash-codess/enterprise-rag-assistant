package com.axlero.ragassistant.service;

import com.axlero.ragassistant.model.CitationIntegrity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CitationIntegrityServiceTest {

    private final CitationIntegrityService service = new CitationIntegrityService();

    @Test
    void validate_detectsValidInlineCitations() {
        CitationIntegrity result = service.validate(
                "Interns get 2 medical leave days [S1], and core hours are 10 AM to 4 PM [S2].",
                List.of("S1", "S2")
        );

        assertThat(result.isValid()).isTrue();
        assertThat(result.citationCount()).isEqualTo(2);
        assertThat(result.citedSourceIds()).containsExactly("S1", "S2");
        assertThat(result.unknownSourceIds()).isEmpty();
    }

    @Test
    void validate_flagsUnknownSourceTags() {
        CitationIntegrity result = service.validate(
                "Policy mentions stipend [S9].",
                List.of("S1", "S2")
        );

        assertThat(result.isValid()).isFalse();
        assertThat(result.status()).isEqualTo("UNKNOWN_SOURCE");
        assertThat(result.unknownSourceIds()).containsExactly("S9");
    }
}
