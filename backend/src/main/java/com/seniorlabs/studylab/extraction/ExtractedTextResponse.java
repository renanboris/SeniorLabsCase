package com.seniorlabs.studylab.extraction;

public record ExtractedTextResponse(
        String filename,
        String detectedMimeType,
        String text,
        int charCount,
        int wordCount,
        int estimatedPages,
        int estimatedTokens,
        String recommendedStrategy
) {}
