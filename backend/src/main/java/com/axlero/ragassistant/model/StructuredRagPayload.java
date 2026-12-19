package com.axlero.ragassistant.model;

import java.util.List;

/**
 * Constrained JSON schema record mapped by Spring AI BeanOutputConverter.
 */
public record StructuredRagPayload(
        String answer,
        List<String> citedSourceIds,
        boolean foundInContext,
        double confidenceScore
) {
}
