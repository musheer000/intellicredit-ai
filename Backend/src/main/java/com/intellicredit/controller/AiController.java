package com.intellicredit.controller;

import com.intellicredit.client.ResilientMlGateway;
import com.intellicredit.domain.PolicyDocument;
import com.intellicredit.dto.AiDtos.*;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import com.intellicredit.service.AiCreditService;
import com.intellicredit.service.PolicyRagService;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping({"/api/ai", "/api/v1/ai"})
public class AiController {

    private final AiCreditService aiCreditService;
    private final PolicyRagService policyRagService;
    private final ResilientMlGateway resilientMlGateway;
    private final RestClient restClient = RestClient.create();

    public AiController(
            AiCreditService aiCreditService,
            PolicyRagService policyRagService,
            ResilientMlGateway resilientMlGateway) {
        this.aiCreditService = aiCreditService;
        this.policyRagService = policyRagService;
        this.resilientMlGateway = resilientMlGateway;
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

    @PostMapping("/credit-coach")
    public Map<String, Object> creditCoach(@RequestBody Map<String, Object> body) {
        return resilientMlGateway.runCreditCoach(body);
    }

    @PostMapping("/statement-insights")
    public Map<String, Object> analyzeStatementForApplicant(@RequestBody Map<String, String> body) {
        String text = body.getOrDefault("statementText", "");
        if (text.trim().length() < 10) {
            throw new IllegalArgumentException("Please paste at least 10 characters of financial/salary statement text.");
        }
        String lower = text.toLowerCase();
        List<Double> numbers = new ArrayList<>();
        Matcher m = Pattern.compile("\\$?([0-9][0-9,]{2,}(?:\\.[0-9]{1,2})?)").matcher(text);
        while (m.find()) {
            try {
                numbers.add(Double.parseDouble(m.group(1).replace(",", "")));
            } catch (NumberFormatException ignored) {}
        }
        double detectedIncome = numbers.stream().max(Double::compareTo).orElse(60000.0);
        boolean zeroLate = lower.contains("zero late") || lower.contains("no late") || lower.contains("on-time");
        boolean highDebtSignal = lower.contains("overdraft") || lower.contains("bounced") || lower.contains("default");
        int readinessScore = Math.min(98, Math.max(35, (zeroLate ? 86 : 68) - (highDebtSignal ? 22 : 0)));
        String verdict = readinessScore >= 80 ? "PRIME_READY" : (readinessScore >= 60 ? "STANDARD_READY" : "NEEDS_REVIEW");

        return Map.of(
                "readinessScore", readinessScore,
                "verdict", verdict,
                "detectedPeakFigure", detectedIncome,
                "zeroLateHistoryDetected", zeroLate,
                "riskSignalsFound", highDebtSignal ? List.of("Overdraft or bounce keywords detected") : List.of("Clean cashflow & repayment indicators"),
                "aiSummary", String.format("AI Statement Scan detected peak figure %.0f with %d/100 readiness (%s).", detectedIncome, readinessScore, verdict)
        );
    }

    @GetMapping("/market-rates")
    @SuppressWarnings("unchecked")
    public Map<String, Object> getLiveMarketRates() {
        double usdToInr = 84.0;
        String fxSource = "rbi-reference-fallback";
        try {
            Map<String, Object> fx = restClient.get()
                    .uri("https://open.er-api.com/v6/latest/USD")
                    .retrieve()
                    .body(Map.class);
            if (fx != null && fx.get("rates") instanceof Map<?, ?> rates && rates.get("INR") instanceof Number inr) {
                usdToInr = Math.round(inr.doubleValue() * 100.0) / 100.0;
                fxSource = "live-open-er-api";
            }
        } catch (Exception ignored) {}

        return Map.of(
                "usdToInr", usdToInr,
                "rbiRepoRatePct", 6.50,
                "primeBenchmarkAprPct", 8.75,
                "fxSource", fxSource,
                "timestamp", Instant.now().toString()
        );
    }

    @PostMapping("/ml-whatif")
    public Map<String, Object> runMlWhatIf(@RequestBody Map<String, Object> body) {
        return resilientMlGateway.runCounterfactualWhatIf(body);
    }

    @PostMapping("/nlp-risk")
    public Map<String, Object> runNlpRisk(@RequestBody Map<String, String> body) {
        return resilientMlGateway.runDocumentNlpRisk(body.get("documentText"));
    }
}
