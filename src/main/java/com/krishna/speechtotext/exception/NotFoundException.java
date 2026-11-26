package com.krishna.speechtotext.exception;

public class NotFoundException extends RuntimeException {

    public NotFoundException(Long id) {
        super("Transcription not found with id " + id);
    }
}
