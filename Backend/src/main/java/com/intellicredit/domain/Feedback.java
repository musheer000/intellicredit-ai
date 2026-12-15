package com.intellicredit.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "feedback")
public class Feedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String authorName;

    @Column(nullable = false, length = 60)
    private String authorRole;

    @Column(nullable = false)
    private Integer rating;

    @Column(nullable = false, length = 600)
    private String comment;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Feedback() {}

    public Feedback(String authorName, String authorRole, Integer rating, String comment) {
        this.authorName = authorName;
        this.authorRole = authorRole;
        this.rating = rating;
        this.comment = comment;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getAuthorName() { return authorName; }
    public String getAuthorRole() { return authorRole; }
    public Integer getRating() { return rating; }
    public String getComment() { return comment; }
    public Instant getCreatedAt() { return createdAt; }
}
