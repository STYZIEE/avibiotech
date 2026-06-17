package com.example.avibiotech.service;

import com.example.avibiotech.model.SnapshotRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

// JPA repository for the local SQLite snapshot buffer.
@Repository
public interface SnapshotRepository extends JpaRepository<SnapshotRecord, Long> {

    // Snapshots not yet uploaded to Cloudinary, oldest first.
    @Query("SELECT s FROM SnapshotRecord s WHERE s.cloudinarySynced = false ORDER BY s.timestamp ASC")
    List<SnapshotRecord> findPendingCloudinaryUpload();

    // Snapshots uploaded to Cloudinary but not yet written to Firestore.
    @Query("SELECT s FROM SnapshotRecord s WHERE s.cloudinarySynced = true AND s.firestoreSynced = false ORDER BY s.timestamp ASC")
    List<SnapshotRecord> findPendingFirestoreWrite();

    // Deletes old fully-synced records to keep SQLite small.
    void deleteByCloudinarySyncedTrueAndFirestoreSyncedTrueAndTimestampBefore(long cutoff);

    // Counts pending uploads for status logging.
    long countByCloudinarySyncedFalse();
}
