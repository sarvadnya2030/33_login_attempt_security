package com.example.security.service;

import com.example.security.model.LoginAttempt;
import com.example.security.model.User;
import com.example.security.repository.LoginAttemptRepository;
import com.example.security.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class LoginAttemptService {

    private static final int MAX_FAILED_ATTEMPTS = 3;
    private static final long LOCK_DURATION_MINUTES = 5;

    @Autowired
    private LoginAttemptRepository loginAttemptRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    public boolean isAccountLocked(String username) {
        Optional<User> userOptional = userRepository.findByUsername(username);
        if (userOptional.isEmpty()) {
            return false;
        }

        User user = userOptional.get();
        if (!user.isAccountLocked()) {
            return false;
        }

        long lockTime = user.getLockTime();
        long currentTime = System.currentTimeMillis();
        long elapsedMinutes = (currentTime - lockTime) / (1000 * 60);

        return elapsedMinutes < LOCK_DURATION_MINUTES;
    }

    public void recordLoginAttempt(String username, boolean successful, String ipAddress) {
        LoginAttempt attempt = new LoginAttempt(username, successful, ipAddress);
        loginAttemptRepository.save(attempt);

        if (!successful) {
            int failedAttempts = countRecentFailedAttempts(username);
            if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                lockAccount(username);
            }
        }
    }

    public int countRecentFailedAttempts(String username) {
        LocalDateTime fiveMinutesAgo = LocalDateTime.now().minusMinutes(5);
        return loginAttemptRepository.countFailedAttempts(username, fiveMinutesAgo);
    }

    public void lockAccount(String username) {
        Optional<User> userOptional = userRepository.findByUsername(username);
        if (userOptional.isPresent()) {
            User user = userOptional.get();
            user.setAccountLocked(true);
            user.setLockTime(System.currentTimeMillis());
            userRepository.save(user);
        }
    }

    public void unlockAccount(String username) {
        Optional<User> userOptional = userRepository.findByUsername(username);
        if (userOptional.isPresent()) {
            User user = userOptional.get();
            user.setAccountLocked(false);
            user.setLockTime(null);
            userRepository.save(user);
        }
    }

    @Scheduled(fixedDelay = 60000)
    public void unlockExpiredAccounts() {
        java.util.List<User> lockedUsers = userRepository.findAll().stream()
                .filter(User::isAccountLocked)
                .toList();

        for (User user : lockedUsers) {
            if (user.getLockTime() != null) {
                long elapsedMinutes = (System.currentTimeMillis() - user.getLockTime()) / (1000 * 60);
                if (elapsedMinutes >= LOCK_DURATION_MINUTES) {
                    unlockAccount(user.getUsername());
                }
            }
        }
    }
}
