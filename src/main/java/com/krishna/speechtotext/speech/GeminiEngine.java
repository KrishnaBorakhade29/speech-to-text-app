package com.krishna.speechtotext.speech;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Alternative engine that sends each clip to the Gemini API. Handy when you deploy on a small
 * free-tier host that cannot run a Whisper container. Set speech.engine=gemini and GEMINI_API_KEY.
 */
@Component
@ConditionalOnProperty(name = "speech.engine", havingValue = "gemini")
public class GeminiEngine implements SpeechEngine {

    private final RestClient client;
    private final String apiKey;
    private final String model;

    public GeminiEngine(@Value("${speech.gemini.api-key}") String apiKey,
                        @Value("${speech.gemini.model}") String model) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(60_000);

        this.client = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .requestFactory(factory)
                .build();
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override
    public String transcribe(byte[] audio, String mimeType, String language) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("GEMINI_API_KEY is not configured");
        }

        String instruction = "Transcribe this audio exactly as spoken. The speaker may mix Hindi and English. "
                + "Write Hindi words in Devanagari and English words in the Latin alphabet. "
                + "Return only the transcript. If there is no speech, return an empty string.";
        if (language != null) {
            instruction += " The main language is: " + language + ".";
        }

        Map<String, Object> body = Map.of("contents", List.of(Map.of("parts", List.of(
                Map.of("text", instruction),
                Map.of("inline_data", Map.of(
                        "mime_type", AudioTypes.baseType(mimeType),
                        "data", Base64.getEncoder().encodeToString(audio)))
        ))));

        JsonNode response = client.post()
                .uri("/v1beta/models/{model}:generateContent?key={key}", model, apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        if (response == null) return "";
        return response.path("candidates").path(0).path("content").path("parts").path(0)
                .path("text").asText("").trim();
    }
}
