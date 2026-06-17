package com.example.avibiotech.model;

// Firestore "users" document; passwords stored as BCrypt hashes only.
public class UserDocument {

    private String userId;       // same as username, used as document ID
    private String username;
    private String passwordHash; // BCrypt hash
    private String role;         // "ADMIN" or "USER"
    private long   createdAt;    // epoch millis
    private String createdBy;    // username of the admin who created this account

    public UserDocument() {}

    public UserDocument(String userId, String username, String passwordHash,
                        String role, long createdAt, String createdBy) {
        this.userId       = userId;
        this.username     = username;
        this.passwordHash = passwordHash;
        this.role         = role;
        this.createdAt    = createdAt;
        this.createdBy    = createdBy;
    }

    public String getUserId()       { return userId; }
    public void   setUserId(String v)       { this.userId = v; }

    public String getUsername()     { return username; }
    public void   setUsername(String v)     { this.username = v; }

    public String getPasswordHash() { return passwordHash; }
    public void   setPasswordHash(String v) { this.passwordHash = v; }

    public String getRole()         { return role; }
    public void   setRole(String v)         { this.role = v; }

    public long   getCreatedAt()    { return createdAt; }
    public void   setCreatedAt(long v)      { this.createdAt = v; }

    public String getCreatedBy()    { return createdBy; }
    public void   setCreatedBy(String v)    { this.createdBy = v; }
}
