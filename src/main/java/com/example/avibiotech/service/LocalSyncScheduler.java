package com.example.avibiotech.service;

import com.example.avibiotech.model.TelemetryRecord;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Syncs SQLite-buffered telemetry and node status records to Firebase Firestore.
@Service
public class LocalSyncScheduler {

    private static final int  MAX_RETRIES  = 10;
    private static final int  BATCH_SIZE   = 200;
    private static final long PURGE_AGE_MS = 7L * 24 * 60 * 60 * 1000;

    @Autowired
    private TelemetryRepository repo;

    // Job 1: sync sensor readings
    @Scheduled(fixedDelayString = "${local.sync.interval:30000}")
    public void syncSensorReadings() {
        if (FirebaseApp.getApps().isEmpty()) return;

        List<TelemetryRecord> pending = repo.findPendingSensorSync();
        if (pending.isEmpty()) return;

        if (pending.size() > BATCH_SIZE) pending = pending.subList(0, BATCH_SIZE);

        System.out.println("[Sync] Uploading " + pending.size() +
                           " sensor record(s) to Firebase...");

        Firestore db = FirestoreClient.getFirestore();
        int success = 0;

        for (TelemetryRecord r : pending) {

            if (r.getRetryCount() >= MAX_RETRIES) {
                r.setSynced(true);
                repo.save(r);
                System.err.println("[Sync] Abandoned id=" + r.getId());
                continue;
            }

            try {
                String status = r.getSensorStatus() != null ? r.getSensorStatus() : "SAFE";

                // Write to telemetry_history
                Map<String, Object> history = new LinkedHashMap<>();
                history.put("node",         r.getNodeId());
                history.put("sensor",       r.getSensor());
                history.put("value",        r.getValue());
                history.put("sensorStatus", status);
                history.put("timestamp",    r.getTimestamp());

                String docId = r.getSensor() + "_" + r.getNodeId() + "_" + r.getTimestamp();
                db.collection("telemetry_history").document(docId).set(history).get();

                // Write to sensor_status
                Map<String, Object> sensorState = new LinkedHashMap<>();
                sensorState.put("nodeId",      r.getNodeId());
                sensorState.put("sensor",      r.getSensor());
                sensorState.put("value",       r.getValue());
                sensorState.put("status",      status);
                sensorState.put("lastUpdated", r.getTimestamp());

                String statusDocId = r.getNodeId() + "_" + r.getSensor();
                db.collection("sensor_status").document(statusDocId).set(sensorState).get();

                r.setSynced(true);
                repo.save(r);
                success++;

            } catch (Exception e) {
                r.incrementRetry();
                repo.save(r);
                System.err.println("[Sync] Firebase error (retry " +
                                   r.getRetryCount() + "): " + e.getMessage());
                break;
            }
        }

        if (success > 0) {
            System.out.println("[Sync] Sensor sync: " + success + " uploaded. " +
                               "Pending: " + repo.countBySyncedFalse());
        }
    }

    // Job 2: sync node status
    @Scheduled(fixedDelayString = "${local.sync.interval:30000}", initialDelay = 15000)
    public void syncNodeStatus() {
        if (FirebaseApp.getApps().isEmpty()) return;

        List<TelemetryRecord> pending = repo.findPendingStatusSync();
        if (pending.isEmpty()) return;

        System.out.println("[Sync] Uploading " + pending.size() +
                           " node status record(s) to Firebase...");

        Firestore db = FirestoreClient.getFirestore();

        for (TelemetryRecord r : pending) {
            try {
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("nodeId",   r.getNodeId());
                data.put("status",   r.getTextValue());   // "ONLINE" | "OFFLINE"
                data.put("lastSeen", r.getTimestamp());

                db.collection("node_status")
                  .document(r.getNodeId())
                  .set(data)
                  .get();

                r.setSynced(true);
                repo.save(r);

                System.out.println("[Sync] Node status: " + r.getNodeId() +
                                   " → " + r.getTextValue());

            } catch (Exception e) {
                r.incrementRetry();
                repo.save(r);
                System.err.println("[Sync] Node status error: " + e.getMessage());
                break;
            }
        }
    }

    // Weekly cleanup
    @Scheduled(cron = "0 0 3 * * SUN")
    public void purgeOldSyncedRecords() {
        long cutoff = System.currentTimeMillis() - PURGE_AGE_MS;
        repo.deleteBySyncedTrueAndTimestampBefore(cutoff);
        System.out.println("[Sync] Weekly purge complete.");
    }
}
