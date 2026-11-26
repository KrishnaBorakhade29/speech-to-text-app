package com.krishna.speechtotext.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record TranscriptionRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 150, message = "Title can be at most 150 characters")
        String title,

        @NotBlank(message = "Transcript text cannot be empty")
        String content,

        @Size(max = 20, message = "Language code is too long")
        String language,

        @PositiveOrZero(message = "Duration cannot be negative")
        Integer durationSeconds
) {
}
