package com.intellicredit.repository;

import com.intellicredit.domain.LoanLifecycleRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanLifecycleRepository extends JpaRepository<LoanLifecycleRecord, Long> {
    Optional<LoanLifecycleRecord> findByLoanId(Long loanId);
}
