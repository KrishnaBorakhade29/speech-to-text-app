package com.krishna.speechtotext.speech;

final class AudioTypes {

    private AudioTypes() {
    }

    static String extensionFor(String mimeType) {
        String m = mimeType == null ? "" : mimeType.toLowerCase();
        if (m.contains("mp4") || m.contains("m4a")) return "mp4";
        if (m.contains("ogg")) return "ogg";
        if (m.contains("wav")) return "wav";
        return "webm";
    }

    static String baseType(String mimeType) {
        if (mimeType == null || mimeType.isBlank()) return "audio/webm";
        int idx = mimeType.indexOf(';');
        return idx > 0 ? mimeType.substring(0, idx) : mimeType;
    }
}
