package com.intellicredit.repository;

import com.intellicredit.domain.Role;
import com.intellicredit.domain.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    List<User> findByRole(Role role);
    List<User> findByApprovalStatus(String approvalStatus);
}
