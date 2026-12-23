package com.intellicredit.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "model_decision_logs", indexes = {
        @Index(name = "idx_model_log_loan", columnList = "loanId")
})
public class ModelDecisionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long loanId;

    @Column(nullable = false, length = 60)
    private String modelVersion;

    @Column(nullable = false, length = 60)
    private String mlSource;

    private Integer creditScore;
    private Double dtiPct;
    private Double predictedPdPct;

    @Column(nullable = false, length = 40)
    private String recommendedDecision;

    @Column(length = 180)
    private String actorEmail;

    private Instant loggedAt = Instant.now();

    public ModelDecisionLog() {}

    public ModelDecisionLog(Long loanId, String modelVersion, String mlSource, Integer creditScore, Double dtiPct, Double predictedPdPct, String recommendedDecision, String actorEmail) {
        this.loanId = loanId;
        this.modelVersion = modelVersion;
        this.mlSource = mlSource;
        this.creditScore = creditScore;
        this.dtiPct = dtiPct;
        this.predictedPdPct = predictedPdPct;
        this.recommendedDecision = recommendedDecision;
        this.actorEmail = actorEmail;
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public String getModelVersion() { return modelVersion; }
    public String getMlSource() { return mlSource; }
    public Integer getCreditScore() { return creditScore; }
    public Double getDtiPct() { return dtiPct; }
    public Double getPredictedPdPct() { return predictedPdPct; }
    public String getRecommendedDecision() { return recommendedDecision; }
    public String getActorEmail() { return actorEmail; }
    public Instant getLoggedAt() { return loggedAt; }
}
