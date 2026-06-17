package com.example.avibiotech.service;

import com.example.avibiotech.model.CameraDocument;
import com.example.avibiotech.model.SnapshotRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

// Captures a snapshot from every registered camera's persistent stream once a minute and queues it for cloud sync.
@Service
public class SurveillanceSchedulerService {

    @Value("${droidcam.stream.url}")
    private String fallbackCameraUrl;

    @Value("${image.upload.dir}")
    private String uploadDir;

    @Autowired
    private SnapshotRepository snapshotRepo;

    @Autowired
    private CameraService cameraService;

    @Autowired
    private MjpegStreamManager mjpegStreamManager;

    @Scheduled(cron = "0 * * * * ?")
    public void executeMinuteSnapshotCapture() {
        List<CameraDocument> cameras = cameraService.getAllCameras();

        if (cameras.isEmpty()) {
            captureFromStream(fallbackCameraUrl, "DroidCam");
            return;
        }

        for (CameraDocument cam : cameras) {
            captureFromStream(cam.getUrl(), cam.getCameraId());
        }
    }

    // Reads the latest cached frame from the camera's persistent connection, validates it, and saves it.
    private void captureFromStream(String cameraUrl, String cameraId) {
        try {
            Files.createDirectories(Paths.get(uploadDir));

            byte[] imageBytes = mjpegStreamManager.getLatestFrame(cameraUrl);

            if (imageBytes.length < 1000) {
                System.err.println("[CAM:" + cameraId + "] No frame available yet — skipping.");
                return;
            }
            if (imageBytes[0] != (byte) 0xFF || imageBytes[1] != (byte) 0xD8) {
                System.err.println("[CAM:" + cameraId + "] Invalid JPEG header — skipping.");
                return;
            }

            String filename   = "snap_" + cameraId + "_" + System.currentTimeMillis() + ".jpg";
            String localPath  = uploadDir + (uploadDir.endsWith("/") || uploadDir.endsWith("\\") ? "" : "/") + filename;
            File   targetFile = new File(localPath);

            try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                fos.write(imageBytes);
            }

            System.out.println("[CAM:" + cameraId + "] Snapshot saved: " + filename + " (" + (imageBytes.length / 1024) + " KB)");

            SnapshotRecord record = new SnapshotRecord(localPath, filename, System.currentTimeMillis(), cameraId);
            snapshotRepo.save(record);
            System.out.println("[CAM:" + cameraId + "] Queued for cloud sync (id=" + record.getId() + ")");

        } catch (Exception e) {
            System.err.println("[CAM:" + cameraId + "] Snapshot capture failed: " + e.getMessage());
        }
    }
}
