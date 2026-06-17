package com.pacific.llm;

import org.springframework.stereotype.Service;

@Service
public class EmbeddingService {

    private final GeminiClient gemini;

    public EmbeddingService(GeminiClient gemini) { this.gemini = gemini; }

    public float[] embed(String text) { return gemini.embed(text); }
}
