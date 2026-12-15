package com.intellicredit.repository;

import com.intellicredit.domain.Feedback;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {
    List<Feedback> findTop10ByOrderByCreatedAtDesc();
}
