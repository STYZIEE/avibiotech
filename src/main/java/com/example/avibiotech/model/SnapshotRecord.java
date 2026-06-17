package com.example.avibiotech.model;

import jakarta.persistence.*;

// Local SQLite record for a surveillance snapshot pending Cloudinary/Firestore sync.
@Entity
@Table(name = "snapshots",
       indexes = {
           @Index(name = "idx_snap_cloudinary", columnList = "cloudinarySynced"),
           @Index(name = "idx_snap_firestore",  columnList = "firestoreSynced")
       })
public class SnapshotRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String localPath;

    @Column(nullable = false)
    private String filename;

    @Column(nullable = false)
    private long timestamp;

    @Column(nullable = false)
    private String cameraId;

    @Column(nullable = false)
    private boolean cloudinarySynced = false;

    @Column(length = 1000)
    private String cloudinaryUrl;

    @Column(length = 500)
    private String cloudinaryPublicId;

    @Column(nullable = false)
    private boolean firestoreSynced = false;

    @Column(nullable = false)
    private int retryCount = 0;

    public SnapshotRecord() {}

    public SnapshotRecord(String localPath, String filename, long timestamp, String cameraId) {
        this.localPath  = localPath;
        this.filename   = filename;
        this.timestamp  = timestamp;
        this.cameraId   = cameraId;
    }

    public Long    getId()                  { return id; }
    public String  getLocalPath()           { return localPath; }
    public String  getFilename()            { return filename; }
    public long    getTimestamp()           { return timestamp; }
    public String  getCameraId()            { return cameraId; }
    public boolean isCloudinarySynced()     { return cloudinarySynced; }
    public String  getCloudinaryUrl()       { return cloudinaryUrl; }
    public String  getCloudinaryPublicId()  { return cloudinaryPublicId; }
    public boolean isFirestoreSynced()      { return firestoreSynced; }
    public int     getRetryCount()          { return retryCount; }

    public void setCloudinarySynced(boolean v)    { this.cloudinarySynced = v; }
    public void setCloudinaryUrl(String v)        { this.cloudinaryUrl = v; }
    public void setCloudinaryPublicId(String v)   { this.cloudinaryPublicId = v; }
    public void setFirestoreSynced(boolean v)     { this.firestoreSynced = v; }
    public void incrementRetry()                  { this.retryCount++; }
}
