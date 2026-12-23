package com.intellicredit.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "grievance_tickets", indexes = {
        @Index(name = "idx_grievance_user", columnList = "userEmail")
})
public class GrievanceTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 180)
    private String userEmail;

    private Long loanId;

    @Column(nullable = false, length = 140)
    private String subject;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false, length = 120)
    private String assignedOfficer = "Priya Sharma — Nodal Grievance Officer (intellicreditai.support@gmail.com)";

    @Column(nullable = false, length = 30)
    private String status = "OPEN"; // OPEN, ESCALATED, RESOLVED

    @Column(length = 500)
    private String resolutionNote;

    private Instant slaDeadline = Instant.now().plusSeconds(48 * 3600);
    private Instant createdAt = Instant.now();
    private Instant resolvedAt;

    public GrievanceTicket() {}

    public GrievanceTicket(String userEmail, Long loanId, String subject, String description) {
        this.userEmail = userEmail;
        this.loanId = loanId;
        this.subject = subject;
        this.description = description;
    }

    public Long getId() { return id; }
    public String getUserEmail() { return userEmail; }
    public Long getLoanId() { return loanId; }
    public String getSubject() { return subject; }
    public String getDescription() { return description; }
    public String getAssignedOfficer() { return assignedOfficer; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String resolutionNote) { this.resolutionNote = resolutionNote; }
    public Instant getSlaDeadline() { return slaDeadline; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
}
