package com.example.security.repository;

import com.example.security.model.LoginAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, Long> {
    @Query("SELECT la FROM LoginAttempt la WHERE la.username = ?1 AND la.successful = false AND la.attemptTime >= ?2 ORDER BY la.attemptTime DESC")
    List<LoginAttempt> findFailedLoginAttempts(String username, LocalDateTime since);

    @Query("SELECT COUNT(la) FROM LoginAttempt la WHERE la.username = ?1 AND la.successful = false AND la.attemptTime >= ?2")
    int countFailedAttempts(String username, LocalDateTime since);

    List<LoginAttempt> findByUsername(String username);
}
