package com.intellicredit.service;

import com.intellicredit.domain.PolicyDocument;
import com.intellicredit.dto.AiDtos.PolicyAnswerResponse;
import com.intellicredit.dto.AiDtos.PolicyUploadRequest;
import com.intellicredit.repository.PolicyDocumentRepository;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class PolicyRagService {

    private static final Logger log = LoggerFactory.getLogger(PolicyRagService.class);

    private final PolicyDocumentRepository policyRepository;
    private final ChatClient.Builder chatClientBuilder;
    private final SimpleVectorStore vectorStore;

    public PolicyRagService(
            PolicyDocumentRepository policyRepository,
            ObjectProvider<ChatClient.Builder> chatClientBuilderProvider,
            ObjectProvider<EmbeddingModel> embeddingModelProvider) {
        this.policyRepository = policyRepository;
        this.chatClientBuilder = chatClientBuilderProvider.getIfAvailable();
        EmbeddingModel embeddingModel = embeddingModelProvider.getIfAvailable();
        this.vectorStore = embeddingModel != null ? SimpleVectorStore.builder(embeddingModel).build() : null;
    }

    @Transactional
    public PolicyDocument addPolicy(PolicyUploadRequest request) {
        PolicyDocument saved = policyRepository.save(
                new PolicyDocument(request.title(), request.sourceReference(), request.content())
        );
        indexDocumentQuietly(saved);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<PolicyDocument> listPolicies() {
        return policyRepository.findAll();
    }

    public String retrievePolicyContext(String query) {
        List<PolicyDocument> matchedDocs = retrieveRelevantPolicies(query);
        if (matchedDocs.isEmpty()) {
            return "No internal policy excerpts matched.";
        }
        return matchedDocs.stream()
                .map(d -> "[" + d.getSourceReference() + "] " + d.getTitle() + ": " + d.getContent())
                .collect(Collectors.joining("\n"));
    }

    public PolicyAnswerResponse askPolicyQuestion(String question) {
        List<PolicyDocument> matchedDocs = retrieveRelevantPolicies(question);
        if (matchedDocs.isEmpty()) {
            return new PolicyAnswerResponse(
                    "No internal banking policy documents matched your query.",
                    List.of(),
                    "none"
            );
        }

        List<String> sources = matchedDocs.stream()
                .map(d -> d.getSourceReference() + " (" + d.getTitle() + ")")
                .distinct()
                .toList();

        String context = matchedDocs.stream()
                .map(d -> "[" + d.getSourceReference() + "] " + d.getTitle() + ":\n" + d.getContent())
                .collect(Collectors.joining("\n\n"));

        try {
            if (chatClientBuilder != null) {
                String prompt = """
                        You are IntelliCredit AI's Banking Policy Assistant.
                        Answer the user's question ONLY using the internal policy excerpts below.
                        Always cite the policy source reference IDs (e.g. [POL-CR-101]) in your answer.
                        
                        Policies:
                        %s
                        
                        Question: %s
                        """.formatted(context, question);

                String answer = chatClientBuilder.build().prompt().user(prompt).call().content();
                if (answer != null && !answer.isBlank()) {
                    return new PolicyAnswerResponse(answer.trim(), sources, "ollama-rag");
                }
            }
        } catch (Exception ex) {
            log.warn("Ollama RAG generation unavailable ({}), returning retrieved policy excerpts", ex.getMessage());
        }

        String fallbackAnswer = matchedDocs.stream()
                .map(d -> "[" + d.getSourceReference() + "] " + d.getTitle() + ": " + d.getContent())
                .collect(Collectors.joining("\n\n"));
        return new PolicyAnswerResponse(fallbackAnswer, sources, "keyword-retrieval-fallback");
    }

    public SseEmitter streamPolicyQuestion(String question) {
        SseEmitter emitter = new SseEmitter(180_000L);
        List<PolicyDocument> matchedDocs = retrieveRelevantPolicies(question);
        List<String> sources = matchedDocs.stream()
                .map(d -> d.getSourceReference() + " (" + d.getTitle() + ")")
                .distinct()
                .toList();

        Thread.startVirtualThread(() -> {
            try {
                emitter.send(SseEmitter.event().name("sources").data(sources));
                if (matchedDocs.isEmpty()) {
                    emitter.send(SseEmitter.event().name("token").data("No internal banking policy documents matched your query."));
                    emitter.send(SseEmitter.event().name("done").data("complete"));
                    emitter.complete();
                    return;
                }

                String context = matchedDocs.stream()
                        .map(d -> "[" + d.getSourceReference() + "] " + d.getTitle() + ":\n" + d.getContent())
                        .collect(Collectors.joining("\n\n"));

                if (chatClientBuilder != null) {
                    String prompt = """
                            You are IntelliCredit AI's Banking Policy Assistant.
                            Answer the user's question ONLY using the internal policy excerpts below.
                            Always cite the policy source reference IDs (e.g. [POL-CR-101]) in your answer.
                            
                            Policies:
                            %s
                            
                            Question: %s
                            """.formatted(context, question);

                    chatClientBuilder.build().prompt().user(prompt).stream().content()
                            .doOnNext(chunk -> {
                                try {
                                    emitter.send(SseEmitter.event().name("token").data(chunk));
                                } catch (Exception ignored) {
                                }
                            })
                            .blockLast();
                } else {
                    emitter.send(SseEmitter.event().name("token").data(context));
                }
                emitter.send(SseEmitter.event().name("done").data("complete"));
                emitter.complete();
            } catch (Exception ex) {
                log.warn("Streaming RAG fallback triggered: {}", ex.getMessage());
                try {
                    String fallback = matchedDocs.stream()
                            .map(d -> "[" + d.getSourceReference() + "] " + d.getTitle() + ": " + d.getContent())
                            .collect(Collectors.joining("\n\n"));
                    emitter.send(SseEmitter.event().name("token").data(fallback));
                    emitter.send(SseEmitter.event().name("done").data("fallback"));
                    emitter.complete();
                } catch (Exception ignored) {
                    emitter.completeWithError(ex);
                }
            }
        });
        return emitter;
    }

    private List<PolicyDocument> retrieveRelevantPolicies(String question) {
        if (vectorStore != null) {
            try {
                List<Document> hits = vectorStore.similaritySearch(
                        SearchRequest.builder().query(question).topK(3).build()
                );
                if (hits != null && !hits.isEmpty()) {
                    Set<String> refs = hits.stream()
                            .map(d -> String.valueOf(d.getMetadata().get("sourceReference")))
                            .collect(Collectors.toSet());
                    List<PolicyDocument> byRef = policyRepository.findAll().stream()
                            .filter(p -> refs.contains(p.getSourceReference()))
                            .toList();
                    if (!byRef.isEmpty()) {
                        return byRef;
                    }
                }
            } catch (Exception ex) {
                log.debug("Vector store search skipped: {}", ex.getMessage());
            }
        }

        Set<String> tokens = Arrays.stream(question.toLowerCase().split("\\W+"))
                .filter(t -> t.length() > 2)
                .collect(Collectors.toSet());

        return policyRepository.findAll().stream()
                .sorted((a, b) -> Integer.compare(score(b, tokens), score(a, tokens)))
                .limit(3)
                .toList();
    }

    private int score(PolicyDocument doc, Set<String> tokens) {
        String haystack = (doc.getTitle() + " " + doc.getContent()).toLowerCase();
        int count = 0;
        for (String token : tokens) {
            if (haystack.contains(token)) {
                count++;
            }
        }
        return count;
    }

    public void indexDocumentQuietly(PolicyDocument doc) {
        if (vectorStore == null) {
            return;
        }
        try {
            Document springDoc = new Document(
                    doc.getContent(),
                    Map.of("title", doc.getTitle(), "sourceReference", doc.getSourceReference())
            );
            vectorStore.add(List.of(springDoc));
        } catch (Exception ex) {
            log.debug("Skipping Ollama embedding indexing (Ollama may be offline): {}", ex.getMessage());
        }
    }
}
