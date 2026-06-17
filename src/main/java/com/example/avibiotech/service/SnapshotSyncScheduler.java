package com.example.avibiotech.service;

import com.cloudinary.Cloudinary;
import com.example.avibiotech.model.SnapshotRecord;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Two-phase sync: uploads pending snapshots to Cloudinary, then writes their metadata to Firestore.
@Service
public class SnapshotSyncScheduler {

    private static final int MAX_RETRIES  = 5;
    private static final long PURGE_AGE   = 7L * 24 * 60 * 60 * 1000;

    @Autowired private Cloudinary          cloudinary;
    @Autowired private SnapshotRepository  snapshotRepo;

    @Value("${cloudinary.folder:avibiotech/snapshots}")
    private String cloudinaryFolder;

    // ── Phase 1: Upload to Cloudinary ────────────────────────────────────
    @Scheduled(fixedDelay = 60000)
    public void uploadPendingToCloudinary() {
        List<SnapshotRecord> pending = snapshotRepo.findPendingCloudinaryUpload();
        if (pending.isEmpty()) return;

        System.out.println("[SnapSync] Uploading " + pending.size() + " snapshot(s) to Cloudinary...");

        for (SnapshotRecord snap : pending) {
            if (snap.getRetryCount() >= MAX_RETRIES) {
                // Too many failures — abandon Cloudinary, still write to Firestore with local URL fallback
                snap.setCloudinarySynced(true);
                snap.setCloudinaryUrl("/api/v1/surveillance/images/" + snap.getFilename());
                snap.setCloudinaryPublicId("");
                snapshotRepo.save(snap);
                System.err.println("[SnapSync] Abandoned Cloudinary upload for: " + snap.getFilename());
                continue;
            }

            try {
                byte[] imageBytes = Files.readAllBytes(Paths.get(snap.getLocalPath()));

                String publicId = cloudinaryFolder + "/" + snap.getFilename().replace(".jpg", "");

                Map<String, Object> opts = new HashMap<>();
                opts.put("public_id",     publicId);
                opts.put("resource_type", "image");
                opts.put("format",        "jpg");
                opts.put("overwrite",     false);

                @SuppressWarnings("unchecked")
                Map<String, Object> result = cloudinary.uploader().upload(imageBytes, opts);

                String secureUrl = (String) result.get("secure_url");
                String cloudId   = (String) result.get("public_id");

                snap.setCloudinaryUrl(secureUrl);
                snap.setCloudinaryPublicId(cloudId);
                snap.setCloudinarySynced(true);
                snapshotRepo.save(snap);

                System.out.println("[SnapSync] Cloudinary OK: " + secureUrl);

            } catch (IOException e) {
                // Local file missing — abandon
                snap.setCloudinarySynced(true);
                snap.setCloudinaryUrl("");
                snapshotRepo.save(snap);
                System.err.println("[SnapSync] Local file missing: " + snap.getLocalPath());
            } catch (Exception e) {
                snap.incrementRetry();
                snapshotRepo.save(snap);
                System.err.println("[SnapSync] Cloudinary error (retry " +
                                   snap.getRetryCount() + "): " + e.getMessage());
                break; // stop cycle, retry next time
            }
        }
    }

    // ── Phase 2: Write metadata to Firestore ─────────────────────────────
    @Scheduled(fixedDelay = 60000, initialDelay = 30000)
    public void writePendingToFirestore() {
        if (FirebaseApp.getApps().isEmpty()) return;

        List<SnapshotRecord> pending = snapshotRepo.findPendingFirestoreWrite();
        if (pending.isEmpty()) return;

        System.out.println("[SnapSync] Writing " + pending.size() + " snapshot(s) to Firestore...");

        Firestore db = FirestoreClient.getFirestore();

        for (SnapshotRecord snap : pending) {
            // Skip records with no valid URL
            if (snap.getCloudinaryUrl() == null || snap.getCloudinaryUrl().isEmpty()) {
                snap.setFirestoreSynced(true);
                snapshotRepo.save(snap);
                continue;
            }

            try {
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("imageUrl",  snap.getCloudinaryUrl());
                metadata.put("timestamp", snap.getTimestamp());
                metadata.put("cameraId",  snap.getCameraId());
                metadata.put("publicId",  snap.getCloudinaryPublicId());

                String docId = "snap_" + snap.getTimestamp();
                db.collection("surveillance_snapshots").document(docId).set(metadata).get();

                snap.setFirestoreSynced(true);
                snapshotRepo.save(snap);

                System.out.println("[SnapSync] Firestore OK: snap_" + snap.getTimestamp());

            } catch (Exception e) {
                System.err.println("[SnapSync] Firestore error: " + e.getMessage());
                break; // retry next cycle
            }
        }
    }

    // ── Weekly cleanup ────────────────────────────────────────────────────
    @Scheduled(cron = "0 0 4 * * SUN")
    public void purgeOldSyncedSnapshots() {
        long cutoff = System.currentTimeMillis() - PURGE_AGE;
        snapshotRepo.deleteByCloudinarySyncedTrueAndFirestoreSyncedTrueAndTimestampBefore(cutoff);
        System.out.println("[SnapSync] Weekly purge complete.");
    }
}
