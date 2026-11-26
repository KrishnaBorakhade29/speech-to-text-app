package com.krishna.speechtotext.speech;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Talks to a self-hosted faster-whisper server that exposes the OpenAI style
 * /v1/audio/transcriptions endpoint (see docker-compose.yml).
 */
@Component
@ConditionalOnProperty(name = "speech.engine", havingValue = "whisper", matchIfMissing = true)
public class WhisperEngine implements SpeechEngine {

    // Nudges the model towards Hinglish instead of forcing everything into one script
    private static final String MIXED_LANGUAGE_HINT =
            "यह बातचीत हिंदी और English मिलाकर होती है. Hindi and English mixed conversation.";

    private final RestClient client;
    private final String model;

    public WhisperEngine(@Value("${speech.whisper.url}") String baseUrl,
                         @Value("${speech.whisper.model}") String model) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(60_000);

        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
        this.model = model;
    }

    @Override
    public String transcribe(byte[] audio, String mimeType, String language) {
        final String fileName = "chunk." + AudioTypes.extensionFor(mimeType);

        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(audio) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        form.add("model", model);
        form.add("response_format", "json");
        form.add("temperature", "0");

        if (language == null) {
            form.add("prompt", MIXED_LANGUAGE_HINT);
        } else {
            form.add("language", language);
        }

        JsonNode response = client.post()
                .uri("/v1/audio/transcriptions")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(JsonNode.class);

        return response == null ? "" : response.path("text").asText("").trim();
    }
}
