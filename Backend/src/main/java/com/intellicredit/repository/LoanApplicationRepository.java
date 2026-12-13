package com.intellicredit.repository;

import com.intellicredit.domain.LoanApplication;
import com.intellicredit.domain.LoanStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoanApplicationRepository extends JpaRepository<LoanApplication, Long> {

    @EntityGraph(attributePaths = {"applicant", "assignedOfficer"})
    @Query("SELECT l FROM LoanApplication l")
    Page<LoanApplication> findAllWithUsers(Pageable pageable);

    @EntityGraph(attributePaths = {"applicant", "assignedOfficer"})
    Page<LoanApplication> findByStatus(LoanStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"applicant", "assignedOfficer"})
    Page<LoanApplication> findByApplicantId(Long applicantId, Pageable pageable);

    @EntityGraph(attributePaths = {"applicant", "assignedOfficer"})
    @Query("SELECT l FROM LoanApplication l WHERE l.id = :id")
    Optional<LoanApplication> findByIdWithUsers(@Param("id") Long id);
}
