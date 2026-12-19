package com.axlero.ragassistant.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Extracts normalized plain text from uploaded PDF and text-based corporate documents.
 */
@Component
public class DocumentTextExtractor {

    private static final Set<String> SUPPORTED_TEXT_EXTENSIONS = Set.of(".txt", ".md", ".csv", ".json");

    public String extract(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file cannot be empty.");
        }

        String fileName = file.getOriginalFilename() == null ? "document.txt" : file.getOriginalFilename();
        String lowerName = fileName.toLowerCase(Locale.ROOT);

        String extracted;
        if (lowerName.endsWith(".pdf") || "application/pdf".equalsIgnoreCase(file.getContentType())) {
            try (InputStream is = file.getInputStream(); PDDocument document = PDDocument.load(is)) {
                PDFTextStripper stripper = new PDFTextStripper();
                extracted = stripper.getText(document);
            }
        } else if (isSupportedTextFile(lowerName, file.getContentType())) {
            extracted = new String(file.getBytes(), StandardCharsets.UTF_8);
        } else {
            throw new IllegalArgumentException("Unsupported file type. Please upload PDF, TXT, MD, or CSV files.");
        }

        if (extracted == null || extracted.isBlank()) {
            throw new IllegalArgumentException("Extracted text is empty for file: " + fileName);
        }
        return extracted.trim();
    }

    private boolean isSupportedTextFile(String lowerName, String contentType) {
        if (SUPPORTED_TEXT_EXTENSIONS.stream().anyMatch(lowerName::endsWith)) {
            return true;
        }
        return contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("text/");
    }
}
