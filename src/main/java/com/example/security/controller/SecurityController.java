package com.example.security.controller;

import com.example.security.dto.AuthRequest;
import com.example.security.model.User;
import com.example.security.repository.UserRepository;
import com.example.security.service.LoginAttemptService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/security")
@CrossOrigin(origins = "*", maxAge = 3600)
public class SecurityController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody AuthRequest request) {
        Map<String, Object> response = new HashMap<>();

        if (userRepository.findByUsername(request.getUsername()).isPresent()) {
            response.put("success", false);
            response.put("message", "Username already exists");
            return ResponseEntity.badRequest().body(response);
        }

        String encryptedPassword = passwordEncoder.encode(request.getPassword());
        User user = new User(request.getUsername(), encryptedPassword, request.getEmail());
        User savedUser = userRepository.save(user);

        response.put("success", true);
        response.put("message", "User registered successfully");
        response.put("user", new HashMap<String, Object>() {{
            put("id", savedUser.getId());
            put("username", savedUser.getUsername());
            put("email", savedUser.getEmail());
        }});

        return ResponseEntity.ok(response);
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody AuthRequest request, HttpServletRequest httpRequest) {
        Map<String, Object> response = new HashMap<>();
        String ipAddress = getClientIpAddress(httpRequest);

        // Check if account is locked
        if (loginAttemptService.isAccountLocked(request.getUsername())) {
            response.put("success", false);
            response.put("message", "Account is locked due to multiple failed login attempts. Please try again after 5 minutes.");
            response.put("accountLocked", true);
            loginAttemptService.recordLoginAttempt(request.getUsername(), false, ipAddress);
            return ResponseEntity.status(403).body(response);
        }

        Optional<User> userOptional = userRepository.findByUsername(request.getUsername());

        if (userOptional.isEmpty()) {
            response.put("success", false);
            response.put("message", "Invalid username or password");
            loginAttemptService.recordLoginAttempt(request.getUsername(), false, ipAddress);
            return ResponseEntity.badRequest().body(response);
        }

        User user = userOptional.get();
        boolean passwordMatches = passwordEncoder.matches(request.getPassword(), user.getPassword());

        if (!passwordMatches) {
            int failedAttempts = loginAttemptService.countRecentFailedAttempts(request.getUsername());
            loginAttemptService.recordLoginAttempt(request.getUsername(), false, ipAddress);

            response.put("success", false);
            response.put("message", "Invalid username or password");
            response.put("failedAttempts", failedAttempts + 1);
            response.put("remainingAttempts", 3 - (failedAttempts + 1));

            if (failedAttempts + 1 >= 3) {
                response.put("accountLocked", true);
                response.put("message", "Account locked after 3 failed attempts. Try again after 5 minutes.");
            }

            return ResponseEntity.badRequest().body(response);
        }

        // Successful login
        loginAttemptService.recordLoginAttempt(request.getUsername(), true, ipAddress);

        response.put("success", true);
        response.put("message", "Login successful");
        response.put("user", new HashMap<String, Object>() {{
            put("id", user.getId());
            put("username", user.getUsername());
            put("email", user.getEmail());
        }});

        return ResponseEntity.ok(response);
    }

    @PostMapping("/unlock/{username}")
    public ResponseEntity<Map<String, Object>> unlockAccount(@PathVariable String username) {
        Map<String, Object> response = new HashMap<>();

        Optional<User> userOptional = userRepository.findByUsername(username);
        if (userOptional.isEmpty()) {
            response.put("success", false);
            response.put("message", "User not found");
            return ResponseEntity.badRequest().body(response);
        }

        loginAttemptService.unlockAccount(username);
        response.put("success", true);
        response.put("message", "Account unlocked successfully");

        return ResponseEntity.ok(response);
    }

    @GetMapping("/account-status/{username}")
    public ResponseEntity<Map<String, Object>> getAccountStatus(@PathVariable String username) {
        Map<String, Object> response = new HashMap<>();

        Optional<User> userOptional = userRepository.findByUsername(username);
        if (userOptional.isEmpty()) {
            response.put("success", false);
            response.put("message", "User not found");
            return ResponseEntity.badRequest().body(response);
        }

        User user = userOptional.get();
        boolean isLocked = loginAttemptService.isAccountLocked(username);
        int failedAttempts = loginAttemptService.countRecentFailedAttempts(username);

        response.put("success", true);
        response.put("username", user.getUsername());
        response.put("accountLocked", isLocked);
        response.put("recentFailedAttempts", failedAttempts);

        return ResponseEntity.ok(response);
    }

    private String getClientIpAddress(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0];
        }
        return request.getRemoteAddr();
    }
}
