package com.intellicredit.service;

import com.intellicredit.dto.LoanDtos.LoanResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class AiCreditService {

    private static final Logger log = LoggerFactory.getLogger(AiCreditService.class);

    private final ChatClient.Builder chatClientBuilder;
    private final LoanService loanService;
    private final PolicyRagService policyRagService;

    public AiCreditService(
            ObjectProvider<ChatClient.Builder> chatClientBuilderProvider,
            LoanService loanService,
            PolicyRagService policyRagService) {
        this.chatClientBuilder = chatClientBuilderProvider.getIfAvailable();
        this.loanService = loanService;
        this.policyRagService = policyRagService;
    }

    public LoanResponse analyzeLoanApplication(Long loanId, String overrideDocumentText, String actorEmail) {
        LoanResponse loan = loanService.getLoanById(loanId);
        String docText = (overrideDocumentText != null && !overrideDocumentText.isBlank())
                ? overrideDocumentText
                : "Applicant: " + loan.applicantName()
                  + ", Purpose: " + loan.loanPurpose()
                  + ", Requested: $" + loan.requestedAmount()
                  + ", Income: $" + loan.annualIncome()
                  + ", Credit Score: " + loan.creditScore();

        String policyGuidance = policyRagService.retrievePolicyContext(
                "Credit score " + loan.creditScore() + " and DTI " + loan.estimatedDtiPercent()
                        + "% for " + loan.loanPurpose() + " amount $" + loan.requestedAmount()
        );

        String prompt = """
                You are an enterprise credit underwriting assistant.
                Extract key financial facts (employer, monthly/annual income, existing obligations, requested amount, risk flags)
                and write a concise 3-sentence underwriting summary referencing internal policy compliance:
                
                Loan #%d | Purpose: %s | Amount: $%s | Term: %d months | Income: $%s | Credit Score: %d | IntelliScore: %d (%s)
                Internal Policy Context: %s
                Document Text:
                %s
                
                Respond in two clear sections:
                EXTRACTED_DATA: <bulleted key-value facts>
                SUMMARY: <3-sentence credit risk & policy compliance summary>
                """.formatted(
                loan.id(), loan.loanPurpose(), loan.requestedAmount(),
                loan.termMonths(), loan.annualIncome(), loan.creditScore(),
                loan.intelliScore(), loan.recommendation(), policyGuidance, docText
        );

        String extractedData;
        String summary;

        try {
            if (chatClientBuilder != null) {
                String aiOutput = chatClientBuilder.build().prompt().user(prompt).call().content();
                if (aiOutput != null && aiOutput.contains("SUMMARY:")) {
                    String[] parts = aiOutput.split("SUMMARY:", 2);
                    extractedData = parts[0].replace("EXTRACTED_DATA:", "").trim();
                    summary = parts[1].trim();
                } else {
                    extractedData = docText;
                    summary = aiOutput != null ? aiOutput.trim() : buildDeterministicSummary(loan);
                }
            } else {
                extractedData = buildDeterministicExtraction(loan, docText);
                summary = buildDeterministicSummary(loan);
            }
        } catch (Exception ex) {
            log.warn("Ollama LLM unavailable ({}), using deterministic credit extraction fallback", ex.getMessage());
            extractedData = buildDeterministicExtraction(loan, docText);
            summary = buildDeterministicSummary(loan);
        }

        return loanService.saveAiInsights(loanId, extractedData, summary, actorEmail);
    }

    public SseEmitter streamAnalyzeLoanApplication(Long loanId, String overrideDocumentText, String actorEmail) {
        SseEmitter emitter = new SseEmitter(180_000L);
        LoanResponse loan = loanService.getLoanById(loanId);
        String docText = (overrideDocumentText != null && !overrideDocumentText.isBlank())
                ? overrideDocumentText
                : "Applicant: " + loan.applicantName()
                  + ", Purpose: " + loan.loanPurpose()
                  + ", Requested: $" + loan.requestedAmount()
                  + ", Income: $" + loan.annualIncome()
                  + ", Credit Score: " + loan.creditScore();

        String policyGuidance = policyRagService.retrievePolicyContext(
                "Credit score " + loan.creditScore() + " and DTI " + loan.estimatedDtiPercent()
                        + "% for " + loan.loanPurpose() + " amount $" + loan.requestedAmount()
        );

        String prompt = """
                You are an enterprise credit underwriting assistant.
                Extract key financial facts (employer, monthly/annual income, existing obligations, requested amount, risk flags)
                and write a concise 3-sentence underwriting summary referencing internal policy compliance:
                
                Loan #%d | Purpose: %s | Amount: $%s | Term: %d months | Income: $%s | Credit Score: %d | IntelliScore: %d (%s)
                Internal Policy Context: %s
                Document Text:
                %s
                
                Respond in two clear sections:
                EXTRACTED_DATA: <bulleted key-value facts>
                SUMMARY: <3-sentence credit risk & policy compliance summary>
                """.formatted(
                loan.id(), loan.loanPurpose(), loan.requestedAmount(),
                loan.termMonths(), loan.annualIncome(), loan.creditScore(),
                loan.intelliScore(), loan.recommendation(), policyGuidance, docText
        );

        Thread.startVirtualThread(() -> {
            StringBuilder fullOutput = new StringBuilder();
            try {
                if (chatClientBuilder != null) {
                    chatClientBuilder.build().prompt().user(prompt).stream().content()
                            .doOnNext(chunk -> {
                                fullOutput.append(chunk);
                                try {
                                    emitter.send(SseEmitter.event().name("token").data(chunk));
                                } catch (Exception ignored) {
                                }
                            })
                            .blockLast();
                }
                String text = fullOutput.toString();
                String extracted = text.contains("SUMMARY:") ? text.split("SUMMARY:", 2)[0].replace("EXTRACTED_DATA:", "").trim() : docText;
                String summary = text.contains("SUMMARY:") ? text.split("SUMMARY:", 2)[1].trim() : (text.isBlank() ? buildDeterministicSummary(loan) : text.trim());
                if (text.isBlank()) {
                    emitter.send(SseEmitter.event().name("token").data(summary));
                }
                loanService.saveAiInsights(loanId, extracted, summary, actorEmail);
                emitter.send(SseEmitter.event().name("done").data("complete"));
                emitter.complete();
            } catch (Exception ex) {
                log.warn("Streaming AI brief fallback ({}): {}", loanId, ex.getMessage());
                try {
                    String extracted = buildDeterministicExtraction(loan, docText);
                    String summary = buildDeterministicSummary(loan);
                    loanService.saveAiInsights(loanId, extracted, summary, actorEmail);
                    emitter.send(SseEmitter.event().name("token").data(summary));
                    emitter.send(SseEmitter.event().name("done").data("fallback"));
                    emitter.complete();
                } catch (Exception ignored) {
                    emitter.completeWithError(ex);
                }
            }
        });
        return emitter;
    }

    private String buildDeterministicExtraction(LoanResponse loan, String docText) {
        return "Applicant: " + loan.applicantName()
                + " | Requested: $" + loan.requestedAmount()
                + " | Annual Income: $" + loan.annualIncome()
                + " | Credit Score: " + loan.creditScore()
                + " | Raw Snippet: " + docText.substring(0, Math.min(docText.length(), 180));
    }

    private String buildDeterministicSummary(LoanResponse loan) {
        String tier = loan.creditScore() >= 720 ? "Prime" : (loan.creditScore() >= 650 ? "Near-Prime" : "Subprime");
        return String.format(
                "Loan #%d for $%s (%s, %d months) is classified as %s based on credit score %d and annual income $%s. "
                        + "Recommend standard DTI and document verification before final underwriting sign-off.",
                loan.id(), loan.requestedAmount(), loan.loanPurpose(), loan.termMonths(),
                tier, loan.creditScore(), loan.annualIncome()
        );
    }
}
