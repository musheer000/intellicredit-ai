package com.intellicredit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public class AiDtos {

    public record ExtractRequest(@Size(max = 5000) String documentText) {}

    public record PolicyUploadRequest(
            @NotBlank @Size(min = 3, max = 200) String title,
            @NotBlank @Size(min = 3, max = 120) String sourceReference,
            @NotBlank @Size(min = 10, max = 10000) String content
    ) {}

    public record PolicyQuestionRequest(@NotBlank @Size(min = 3, max = 1000) String question) {}

    public record PolicyAnswerResponse(
            String answer,
            List<String> sourceReferences,
            String provider
    ) {}
}
