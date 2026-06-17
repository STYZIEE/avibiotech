package com.example.avibiotech.controller;

import com.example.avibiotech.model.UserDocument;
import com.example.avibiotech.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// Handles login, registration, listing and deleting users; tokens live in-memory until restart.
@RestController
@RequestMapping("/api/v1/auth")
@CrossOrigin(origins = "*")
public class AuthController {

    @Autowired
    private UserService userService;

    // Active sessions: token -> UserDocument
    private static final ConcurrentHashMap<String, UserDocument> SESSIONS
            = new ConcurrentHashMap<>();

    // ── Login ──────────────────────────────────────────────────────
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        String username = body.getOrDefault("username", "").trim();
        String password = body.getOrDefault("password", "");

        UserDocument user = userService.validateCredentials(username, password);
        if (user == null) {
            return ResponseEntity.status(401)
                    .body(Map.of("error", "Invalid username or password.", "ok", false));
        }

        // Issue a fresh token for this session
        String token = UUID.randomUUID().toString();
        SESSIONS.put(token, user);

        return ResponseEntity.ok(Map.of(
            "token",    token,
            "username", user.getUsername(),
            "role",     user.getRole(),
            "ok",       true
        ));
    }

    // ── Register (admin only — enforced in BearerTokenFilter via role check) ──
    @PostMapping("/register")
    public ResponseEntity<?> register(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody Map<String, String> body) {

        // Only admins may create accounts
        UserDocument caller = getUserFromHeader(authHeader);
        if (caller == null || !"ADMIN".equals(caller.getRole())) {
            return ResponseEntity.status(403)
                    .body(Map.of("error", "Only admins can create accounts.", "ok", false));
        }

        String newUsername = body.getOrDefault("username", "").trim();
        String newPassword = body.getOrDefault("password", "");
        String role        = body.getOrDefault("role", "USER");

        // Only allow valid roles
        if (!"ADMIN".equals(role) && !"USER".equals(role)) role = "USER";

        try {
            UserDocument created = userService.createUser(
                newUsername, newPassword, role, caller.getUsername());
            return ResponseEntity.ok(Map.of(
                "ok",       true,
                "username", created.getUsername(),
                "role",     created.getRole()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(400)
                    .body(Map.of("error", e.getMessage(), "ok", false));
        } catch (Exception e) {
            return ResponseEntity.status(500)
                    .body(Map.of("error", "Server error: " + e.getMessage(), "ok", false));
        }
    }

    // ── List users (admin only) ────────────────────────────────────
    @GetMapping("/users")
    public ResponseEntity<?> listUsers(
            @RequestHeader("Authorization") String authHeader) {
        UserDocument caller = getUserFromHeader(authHeader);
        if (caller == null || !"ADMIN".equals(caller.getRole())) {
            return ResponseEntity.status(403)
                    .body(Map.of("error", "Admins only.", "ok", false));
        }
        return ResponseEntity.ok(userService.getAllUsers());
    }

    // ── Delete user (admin only) ───────────────────────────────────
    @DeleteMapping("/users/{username}")
    public ResponseEntity<?> deleteUser(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String username) {
        UserDocument caller = getUserFromHeader(authHeader);
        if (caller == null || !"ADMIN".equals(caller.getRole())) {
            return ResponseEntity.status(403)
                    .body(Map.of("error", "Admins only.", "ok", false));
        }
        if (caller.getUsername().equals(username.trim().toLowerCase())) {
            return ResponseEntity.status(400)
                    .body(Map.of("error", "You cannot delete your own account.", "ok", false));
        }
        try {
            userService.deleteUser(username);
            // Invalidate any active session for that user
            SESSIONS.entrySet().removeIf(e -> e.getValue().getUsername().equals(username));
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (Exception e) {
            return ResponseEntity.status(400)
                    .body(Map.of("error", e.getMessage(), "ok", false));
        }
    }

    // ── Helpers used by BearerTokenFilter ─────────────────────────

    // Returns true if the token exists in the sessions map.
    public static boolean isValid(String token) {
        return SESSIONS.containsKey(token);
    }

    // Returns the user for a token, or null.
    public static UserDocument getUserForToken(String token) {
        return SESSIONS.get(token);
    }

    // Parses "Bearer <token>" and returns the associated user.
    public static UserDocument getUserFromHeader(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        return getUserForToken(authHeader.substring(7).trim());
    }
}
