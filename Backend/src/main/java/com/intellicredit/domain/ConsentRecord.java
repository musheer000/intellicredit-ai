package com.intellicredit.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "consent_records", indexes = {
        @Index(name = "idx_consent_user", columnList = "userEmail")
})
public class ConsentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 180)
    private String userEmail;

    @Column(nullable = false, length = 80)
    private String dataScope; // BUREAU_CIBIL, ACCOUNT_AGGREGATOR_BANK, GST_RETURNS, KYC_CKYC

    @Column(nullable = false, length = 250)
    private String purpose;

    @Column(nullable = false)
    private LocalDate expiresOn;

    @Column(nullable = false, length = 30)
    private String status = "ACTIVE"; // ACTIVE, WITHDRAWN, EXPIRED

    private Instant grantedAt = Instant.now();
    private Instant withdrawnAt;

    public ConsentRecord() {}

    public ConsentRecord(String userEmail, String dataScope, String purpose, LocalDate expiresOn) {
        this.userEmail = userEmail;
        this.dataScope = dataScope;
        this.purpose = purpose;
        this.expiresOn = expiresOn;
    }

    public Long getId() { return id; }
    public String getUserEmail() { return userEmail; }
    public String getDataScope() { return dataScope; }
    public String getPurpose() { return purpose; }
    public LocalDate getExpiresOn() { return expiresOn; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getGrantedAt() { return grantedAt; }
    public Instant getWithdrawnAt() { return withdrawnAt; }
    public void setWithdrawnAt(Instant withdrawnAt) { this.withdrawnAt = withdrawnAt; }
}
