package com.axlero.ragassistant.service;

import com.axlero.ragassistant.model.CitationIntegrity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verifies that inline [S1]..[Sn] citations in the AI's answer match the retrieved context chunks.
 */
@Service
public class CitationIntegrityService {

    private static final Pattern CITATION_PATTERN = Pattern.compile("\\[(S[1-9][0-9]*)\\]");

    public CitationIntegrity validate(String answer, List<String> availableSourceIds) {
        String safeAnswer = answer == null ? "" : answer;
        Set<String> available = availableSourceIds == null ? Set.of() : new LinkedHashSet<>(availableSourceIds);

        Set<String> cited = new LinkedHashSet<>();
        Set<String> unknown = new LinkedHashSet<>();
        int count = 0;

        Matcher matcher = CITATION_PATTERN.matcher(safeAnswer);
        while (matcher.find()) {
            count++;
            String sourceId = matcher.group(1);
            if (available.contains(sourceId)) {
                cited.add(sourceId);
            } else {
                unknown.add(sourceId);
            }
        }

        String status;
        if (!unknown.isEmpty()) {
            status = "UNKNOWN_SOURCE";
        } else if (count == 0) {
            status = "NO_INLINE_CITATIONS";
        } else {
            status = "VALID";
        }

        return new CitationIntegrity(status, count, new ArrayList<>(cited), new ArrayList<>(unknown));
    }
}
