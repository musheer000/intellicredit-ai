package com.intellicredit.controller;

import com.intellicredit.domain.PolicyDocument;
import com.intellicredit.dto.AiDtos.*;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import com.intellicredit.service.AiCreditService;
import com.intellicredit.service.PolicyRagService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping({"/api/ai", "/api/v1/ai"})
public class AiController {

    private final AiCreditService aiCreditService;
    private final PolicyRagService policyRagService;

    public AiController(AiCreditService aiCreditService, PolicyRagService policyRagService) {
        this.aiCreditService = aiCreditService;
        this.policyRagService = policyRagService;
    }

    @PostMapping("/loans/{loanId}/analyze")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public LoanResponse analyzeLoan(
            @PathVariable Long loanId,
            @RequestBody(required = false) ExtractRequest request,
            Authentication auth) {
        String text = request != null ? request.documentText() : null;
        return aiCreditService.analyzeLoanApplication(loanId, text, auth.getName());
    }

    @PostMapping(value = "/loans/{loanId}/analyze/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public SseEmitter streamAnalyzeLoan(
            @PathVariable Long loanId,
            @RequestBody(required = false) ExtractRequest request,
            Authentication auth) {
        String text = request != null ? request.documentText() : null;
        return aiCreditService.streamAnalyzeLoanApplication(loanId, text, auth.getName());
    }

    @GetMapping("/policies")
    public List<PolicyDocument> listPolicies() {
        return policyRagService.listPolicies();
    }

    @PostMapping("/policies")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('UNDERWRITER', 'ADMIN')")
    public PolicyDocument addPolicy(@Valid @RequestBody PolicyUploadRequest request) {
        return policyRagService.addPolicy(request);
    }

    @PostMapping("/policies/ask")
    public PolicyAnswerResponse askPolicy(@Valid @RequestBody PolicyQuestionRequest request) {
        return policyRagService.askPolicyQuestion(request.question());
    }

    @PostMapping(value = "/policies/ask/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamAskPolicy(@Valid @RequestBody PolicyQuestionRequest request) {
        return policyRagService.streamPolicyQuestion(request.question());
    }
}
