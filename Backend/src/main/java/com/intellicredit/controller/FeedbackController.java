package com.intellicredit.controller;

import com.intellicredit.domain.Feedback;
import com.intellicredit.repository.FeedbackRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/feedback")
public class FeedbackController {

    public record CreateFeedbackRequest(
            @NotBlank @Size(min = 2, max = 80) String authorName,
            @Size(max = 60) String authorRole,
            @NotNull @Min(1) @Max(5) Integer rating,
            @NotBlank @Size(min = 4, max = 600) String comment
    ) {}

    private final FeedbackRepository feedbackRepository;

    public FeedbackController(FeedbackRepository feedbackRepository) {
        this.feedbackRepository = feedbackRepository;
    }

    @GetMapping
    public List<Feedback> listRecent() {
        return feedbackRepository.findTop10ByOrderByCreatedAtDesc();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Feedback submit(@Valid @RequestBody CreateFeedbackRequest request) {
        String role = (request.authorRole() == null || request.authorRole().isBlank())
                ? "Reviewer"
                : request.authorRole().trim();
        return feedbackRepository.save(new Feedback(
                request.authorName().trim(),
                role,
                request.rating(),
                request.comment().trim()
        ));
    }
}
