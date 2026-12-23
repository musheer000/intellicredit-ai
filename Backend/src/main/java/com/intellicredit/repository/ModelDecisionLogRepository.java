package com.intellicredit.repository;

import com.intellicredit.domain.ModelDecisionLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ModelDecisionLogRepository extends JpaRepository<ModelDecisionLog, Long> {
    List<ModelDecisionLog> findTop50ByOrderByLoggedAtDesc();
}
