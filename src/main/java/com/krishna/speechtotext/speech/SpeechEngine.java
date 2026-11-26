package com.krishna.speechtotext.speech;

/**
 * Turns one short, self-contained audio clip into text.
 * Two implementations are provided (self-hosted Whisper and Gemini), picked by the speech.engine property.
 */
public interface SpeechEngine {

    /**
     * @param audio    raw bytes of a complete audio file (webm / mp4 etc.)
     * @param mimeType content type reported by the browser
     * @param language ISO code like "hi" or "en", or null to let the model detect it
     */
    String transcribe(byte[] audio, String mimeType, String language);
}
