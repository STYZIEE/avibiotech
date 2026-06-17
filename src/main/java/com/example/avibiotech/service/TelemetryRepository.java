package com.example.avibiotech.service;

import com.example.avibiotech.model.TelemetryRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

// JPA repository for the local SQLite telemetry buffer (sensor readings + status events).
@Repository
public interface TelemetryRepository extends JpaRepository<TelemetryRecord, Long> {

    // Pending sensor records to sync to Firestore telemetry_history, oldest first.
    @Query("SELECT r FROM TelemetryRecord r WHERE r.synced = false AND r.isStatus = false ORDER BY r.timestamp ASC")
    List<TelemetryRecord> findPendingSensorSync();

    // Pending status records to sync to Firestore node_status, oldest first.
    @Query("SELECT r FROM TelemetryRecord r WHERE r.synced = false AND r.isStatus = true ORDER BY r.timestamp ASC")
    List<TelemetryRecord> findPendingStatusSync();

    // Combined pending count for logging.
    long countBySyncedFalse();

    // Weekly cleanup of old synced records.
    void deleteBySyncedTrueAndTimestampBefore(long timestamp);
}
