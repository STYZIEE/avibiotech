package com.example.avibiotech.service;

import com.example.avibiotech.model.UserDocument;
import com.google.cloud.firestore.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.*;

// Manages user accounts in Firestore, with BCrypt password hashing and a default-admin seed.
@Service
public class UserService {

    private static final String COLLECTION = "users";
    private static final BCryptPasswordEncoder ENCODER =
            new BCryptPasswordEncoder(12);

    @Value("${auth.username}")
    private String seedUsername;

    @Value("${auth.password}")
    private String seedPassword;

    // Seeds the default admin account on first startup if no users exist yet.
    @PostConstruct
    public void seedDefaultAdmin() {
        if (FirebaseApp.getApps().isEmpty()) return;
        try {
            long count = FirestoreClient.getFirestore()
                    .collection(COLLECTION).limit(1).get().get().size();
            if (count == 0) {
                createUser(seedUsername, seedPassword, "ADMIN", "system");
                System.out.println("[UserService] Default admin account created: " + seedUsername);
            }
        } catch (Exception e) {
            System.err.println("[UserService] Seed error: " + e.getMessage());
        }
    }

    // Creates a new user with a BCrypt-hashed password; throws if the username is taken.
    public UserDocument createUser(String username, String password,
                                   String role, String createdBy) {
        username = username.trim().toLowerCase();

        if (username.isEmpty() || password == null || password.length() < 6) {
            throw new IllegalArgumentException(
                "Username cannot be empty and password must be at least 6 characters.");
        }
        if (findByUsername(username) != null) {
            throw new IllegalArgumentException(
                "Username \"" + username + "\" is already taken.");
        }

        String hash = ENCODER.encode(password);
        long   now  = System.currentTimeMillis();
        String docId = username; // use username as Firestore document ID

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId",       docId);
        data.put("username",     username);
        data.put("passwordHash", hash);
        data.put("role",         role != null ? role : "USER");
        data.put("createdAt",    now);
        data.put("createdBy",    createdBy != null ? createdBy : "admin");

        try {
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(docId).set(data).get();
        } catch (Exception e) {
            throw new RuntimeException("Failed to save user: " + e.getMessage(), e);
        }

        UserDocument u = new UserDocument();
        u.setUserId(docId);
        u.setUsername(username);
        u.setPasswordHash(hash);
        u.setRole((String) data.get("role"));
        u.setCreatedAt(now);
        u.setCreatedBy(createdBy);
        return u;
    }

    // Validates login credentials, returns the user on success or null otherwise.
    public UserDocument validateCredentials(String username, String password) {
        if (username == null || password == null) return null;
        UserDocument user = findByUsername(username.trim().toLowerCase());
        if (user == null) return null;
        if (ENCODER.matches(password, user.getPasswordHash())) {
            return user;
        }
        return null;
    }

    // Looks up a user by username, returns null if not found.
    public UserDocument findByUsername(String username) {
        if (FirebaseApp.getApps().isEmpty()) return null;
        try {
            DocumentSnapshot doc = FirestoreClient.getFirestore()
                    .collection(COLLECTION)
                    .document(username.trim().toLowerCase())
                    .get().get();
            if (!doc.exists()) return null;
            return docToUser(doc);
        } catch (Exception e) {
            System.err.println("[UserService] findByUsername error: " + e.getMessage());
            return null;
        }
    }

    // Returns all users (oldest first), with password hashes stripped.
    public List<Map<String, Object>> getAllUsers() {
        List<Map<String, Object>> list = new ArrayList<>();
        if (FirebaseApp.getApps().isEmpty()) return list;
        try {
            for (QueryDocumentSnapshot doc : FirestoreClient.getFirestore()
                    .collection(COLLECTION)
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .get().get().getDocuments()) {
                Map<String, Object> safe = new LinkedHashMap<>(doc.getData());
                safe.remove("passwordHash"); // never send hash to the client
                list.add(safe);
            }
        } catch (Exception e) {
            System.err.println("[UserService] getAllUsers error: " + e.getMessage());
        }
        return list;
    }

    // Deletes a user by username; refuses to delete the last remaining admin.
    public void deleteUser(String username) {
        username = username.trim().toLowerCase();
        UserDocument target = findByUsername(username);
        if (target == null) throw new IllegalArgumentException("User not found.");

        // Safety: do not allow deleting the last admin
        if ("ADMIN".equals(target.getRole())) {
            long adminCount = countAdmins();
            if (adminCount <= 1) {
                throw new IllegalStateException(
                    "Cannot delete the last admin account.");
            }
        }

        try {
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(username).delete().get();
        } catch (Exception e) {
            throw new RuntimeException("Failed to delete user: " + e.getMessage(), e);
        }
    }

    private long countAdmins() {
        try {
            return FirestoreClient.getFirestore()
                    .collection(COLLECTION)
                    .whereEqualTo("role", "ADMIN")
                    .get().get().size();
        } catch (Exception e) {
            return 1; // safe default — assume at least one
        }
    }

    private UserDocument docToUser(DocumentSnapshot doc) {
        UserDocument u = new UserDocument();
        u.setUserId(    doc.getString("userId"));
        u.setUsername(  doc.getString("username"));
        u.setPasswordHash(doc.getString("passwordHash"));
        u.setRole(      doc.getString("role"));
        Long ca = doc.getLong("createdAt");
        u.setCreatedAt( ca != null ? ca : 0L);
        u.setCreatedBy( doc.getString("createdBy"));
        return u;
    }
}
