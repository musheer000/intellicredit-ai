package com.intellicredit.repository;

import com.intellicredit.domain.ConsentRecord;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentRecordRepository extends JpaRepository<ConsentRecord, Long> {
    List<ConsentRecord> findByUserEmailOrderByGrantedAtDesc(String userEmail);
}
