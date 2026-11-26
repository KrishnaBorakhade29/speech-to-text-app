package com.krishna.speechtotext.speech;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Map;

/**
 * Protocol with the browser:
 *  1. client sends a text frame {"type":"config","mime":"audio/webm","language":"auto"}
 *  2. client then sends one binary frame per recorded clip
 *  3. for every clip the server answers with exactly one text frame,
 *     either {"type":"transcript","text":"..."} or {"type":"error","message":"..."}
 */
@Component
public class LiveTranscriptionHandler extends AbstractWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(LiveTranscriptionHandler.class);

    private final SpeechEngine engine;
    private final ObjectMapper mapper;

    public LiveTranscriptionHandler(SpeechEngine engine, ObjectMapper mapper) {
        this.engine = engine;
        this.mapper = mapper;
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        JsonNode json = mapper.readTree(message.getPayload());
        if ("config".equals(json.path("type").asText())) {
            session.getAttributes().put("mime", json.path("mime").asText("audio/webm"));
            String lang = json.path("language").asText("auto");
            session.getAttributes().put("language", "auto".equalsIgnoreCase(lang) ? "" : lang);
        }
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) throws IOException {
        ByteBuffer buffer = message.getPayload();
        byte[] audio = new byte[buffer.remaining()];
        buffer.get(audio);

        String mime = (String) session.getAttributes().getOrDefault("mime", "audio/webm");
        String language = (String) session.getAttributes().getOrDefault("language", "");

        try {
            String text = engine.transcribe(audio, mime, language.isEmpty() ? null : language);
            reply(session, Map.of("type", "transcript", "text", text));
        } catch (Exception ex) {
            log.warn("Transcription failed for session {}: {}", session.getId(), ex.getMessage());
            reply(session, Map.of("type", "error", "message", "Could not transcribe this part of the audio"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.debug("Session {} closed: {}", session.getId(), status);
    }

    private void reply(WebSocketSession session, Map<String, String> payload) throws IOException {
        if (session.isOpen()) {
            session.sendMessage(new TextMessage(mapper.writeValueAsString(payload)));
        }
    }
}
