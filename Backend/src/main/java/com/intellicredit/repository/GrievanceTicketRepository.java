package com.intellicredit.repository;

import com.intellicredit.domain.GrievanceTicket;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GrievanceTicketRepository extends JpaRepository<GrievanceTicket, Long> {
    List<GrievanceTicket> findByUserEmailOrderByCreatedAtDesc(String userEmail);
    List<GrievanceTicket> findAllByOrderByCreatedAtDesc();
}
