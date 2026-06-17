package com.example.avibiotech.controller;

import com.example.avibiotech.config.MqttConsumerConfig;
import com.example.avibiotech.model.*;
import com.example.avibiotech.service.*;
import com.cloudinary.Cloudinary;
import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.*;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
@CrossOrigin(origins = "*")
public class CentralWebGatewayController {

    @Value("${image.upload.dir}")
    private String uploadDir;

    /** Allowed host prefix for the camera proxy — prevents SSRF attacks. */
    @Value("${camera.allowed.host:192.168.1.}")
    private String cameraAllowedHost;

    @Autowired private NodeService         nodeService;
    @Autowired private BuildingService     buildingService;
    @Autowired private AlertService        alertService;
    @Autowired private FlockEventService   flockEventService;
    @Autowired private DailyStatsScheduler dailyStatsScheduler;
    @Autowired private CameraService       cameraService;
    @Autowired private MjpegStreamManager  mjpegStreamManager;
    @Autowired private Cloudinary          cloudinary;

    // ── Buildings ────────────────────────────────────────────────────────────
    @GetMapping("/buildings")
    public List<Map<String, Object>> getAllBuildings() { return buildingService.getAllBuildings(); }

    @PostMapping("/buildings")
    public ResponseEntity<?> createBuilding(@RequestBody BuildingDocument b) {
        if (b.getName() == null || b.getName().isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "name is required"));
        try {
            BuildingDocument c = buildingService.createBuilding(b);
            return ResponseEntity.ok(Map.of("buildingId", c.getBuildingId(), "name", c.getName(),
                    "location", c.getLocation() != null ? c.getLocation() : "", "addedAt", c.getAddedAt()));
        } catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    @PutMapping("/buildings/{buildingId}")
    public ResponseEntity<?> updateBuilding(@PathVariable String buildingId, @RequestBody BuildingDocument b) {
        try { buildingService.updateBuilding(buildingId, b); return ResponseEntity.ok(Map.of("updated", true)); }
        catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    @DeleteMapping("/buildings/{buildingId}")
    public ResponseEntity<?> deleteBuilding(@PathVariable String buildingId) {
        try { buildingService.deleteBuilding(buildingId); return ResponseEntity.ok(Map.of("deleted", true)); }
        catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    // ── Nodes ────────────────────────────────────────────────────────────────
    @GetMapping("/nodes")
    public List<Map<String, Object>> getAllNodes() { return nodeService.getAllNodes(); }

    @PostMapping("/nodes")
    public ResponseEntity<?> createNode(@RequestBody NodeDocument n) {
        if (n.getNodeId() == null || n.getNodeId().isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "nodeId is required"));
        if (n.getName() == null || n.getName().isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "name is required"));
        try {
            NodeDocument c = nodeService.createNode(n);
            return ResponseEntity.ok(nodeToMap(c));
        } catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    @PutMapping("/nodes/{nodeId}")
    public ResponseEntity<?> updateNode(@PathVariable String nodeId, @RequestBody NodeDocument n) {
        try { nodeService.updateNode(nodeId, n); return ResponseEntity.ok(Map.of("updated", true)); }
        catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    @DeleteMapping("/nodes/{nodeId}")
    public ResponseEntity<?> deleteNode(@PathVariable String nodeId) {
        try { nodeService.deleteNode(nodeId); return ResponseEntity.ok(Map.of("deleted", true)); }
        catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    // ── Telemetry ────────────────────────────────────────────────────────────
    @GetMapping("/telemetry/live")
    public Map<String, String> streamLiveMetrics() { return MqttConsumerConfig.liveTelemetry; }

    @GetMapping("/telemetry/live/{nodeId}")
    public Map<String, String> streamLiveMetricsForNode(@PathVariable String nodeId) {
        return MqttConsumerConfig.getTelemetryForNode(nodeId);
    }

    @GetMapping("/telemetry/history")
    public List<Map<String, Object>> getTelemetryHistory(@RequestParam(defaultValue = "500") int limit) {
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            for (QueryDocumentSnapshot doc : FirestoreClient.getFirestore()
                    .collection("telemetry_history")
                    .orderBy("timestamp", Query.Direction.DESCENDING).limit(limit)
                    .get().get().getDocuments()) {
                Map<String, Object> data = new LinkedHashMap<>(doc.getData());
                data.put("id", doc.getId());
                list.add(data);
            }
        } catch (Exception e) { System.err.println("[API] History: " + e.getMessage()); }
        return list;
    }

    // ── Daily Stats ──────────────────────────────────────────────────────────
    @GetMapping("/stats/daily")
    public List<Map<String, Object>> getDailyStats(
            @RequestParam(defaultValue = "30") int days) {
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            for (QueryDocumentSnapshot doc : FirestoreClient.getFirestore()
                    .collection("daily_stats")
                    .orderBy("date", Query.Direction.DESCENDING).limit(days * 20)
                    .get().get().getDocuments())
                list.add(new LinkedHashMap<>(doc.getData()));
        } catch (Exception e) { System.err.println("[API] DailyStats: " + e.getMessage()); }
        return list;
    }

    @PostMapping("/stats/compute")
    public ResponseEntity<?> triggerStatsCompute() {
        String result = dailyStatsScheduler.runCompute();
        return ResponseEntity.ok(Map.of("result", result));
    }

    // ── Thresholds ───────────────────────────────────────────────────────────
    @GetMapping("/thresholds")
    public Map<String, double[]> getThresholds() { return alertService.getThresholds(); }

    @PutMapping("/thresholds/{sensor}")
    public ResponseEntity<?> updateThreshold(@PathVariable String sensor,
                                             @RequestBody Map<String, Double> body) {
        Double warnMin = body.get("warnMin");
        Double warnMax = body.get("warnMax");
        Double critMin = body.get("critMin");
        Double critMax = body.get("critMax");
        if (warnMin == null || warnMax == null || critMin == null || critMax == null)
            return ResponseEntity.badRequest().body(Map.of("error", "warnMin, warnMax, critMin and critMax are required"));
        alertService.updateThreshold(sensor, warnMin, warnMax, critMin, critMax);
        return ResponseEntity.ok(Map.of("sensor", sensor,
                "warnMin", warnMin, "warnMax", warnMax,
                "critMin", critMin, "critMax", critMax));
    }

    // ── Alerts ───────────────────────────────────────────────────────────────
    @GetMapping("/alerts")
    public List<Map<String, Object>> getAlerts(
            @RequestParam(defaultValue = "false") boolean unresolvedOnly,
            @RequestParam(defaultValue = "100") int limit) {
        return unresolvedOnly ? alertService.getUnresolvedAlerts() : alertService.getAllAlerts(limit);
    }

    @PutMapping("/alerts/{alertId}/resolve")
    public ResponseEntity<?> resolveAlert(@PathVariable String alertId) {
        alertService.resolveAlert(alertId);
        return ResponseEntity.ok(Map.of("resolved", true));
    }

    // ── Flock Events ─────────────────────────────────────────────────────────
    @GetMapping("/flock-events")
    public List<Map<String, Object>> getFlockEvents(@RequestParam(defaultValue = "100") int limit) {
        return flockEventService.getAllEvents(limit);
    }

    @PostMapping("/flock-events")
    public ResponseEntity<?> createFlockEvent(@RequestBody FlockEventDocument ev) {
        if (ev.getType() == null || ev.getType().isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "type is required"));
        try {
            FlockEventDocument c = flockEventService.createEvent(ev);
            return ResponseEntity.ok(Map.of("eventId", c.getEventId(), "type", c.getType(),
                    "count", c.getCount(), "timestamp", c.getTimestamp()));
        } catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    @PutMapping("/flock-events/{eventId}")
    public ResponseEntity<?> updateFlockEvent(@PathVariable String eventId, @RequestBody FlockEventDocument ev) {
        try {
            flockEventService.updateEvent(eventId, ev);
            return ResponseEntity.ok(Map.of("updated", true));
        } catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    @DeleteMapping("/flock-events/{eventId}")
    public ResponseEntity<?> deleteFlockEvent(@PathVariable String eventId) {
        try {
            flockEventService.deleteEvent(eventId);
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    // ── Cameras ──────────────────────────────────────────────────────────
    // Single source of truth for SurveillanceSchedulerService — every camera
    // added/edited/deleted via the dashboard is synced here automatically.

    @GetMapping("/cameras")
    public List<CameraDocument> getCameras() {
        return cameraService.getAllCameras();
    }

    @PostMapping("/cameras")
    public ResponseEntity<?> saveCamera(@RequestBody CameraDocument cam) {
        if (cam.getUrl() == null || cam.getUrl().isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "url is required"));
        try {
            CameraDocument saved = cameraService.saveCamera(cam);
            return ResponseEntity.ok(saved);
        } catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    @DeleteMapping("/cameras/{cameraId}")
    public ResponseEntity<?> deleteCamera(@PathVariable String cameraId) {
        try {
            cameraService.deleteCamera(cameraId);
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (Exception e) { return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage())); }
    }

    // ── Surveillance ─────────────────────────────────────────────────────────
    @GetMapping("/surveillance/gallery")
    public List<Map<String, Object>> retrieveHistoricalGallery(
            @RequestParam(defaultValue = "40") int limit,
            @RequestParam(required = false) String cameraId) {
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            for (QueryDocumentSnapshot doc : FirestoreClient.getFirestore()
                    .collection("surveillance_snapshots")
                    .orderBy("timestamp", Query.Direction.DESCENDING).limit(limit)
                    .get().get().getDocuments()) {
                Map<String, Object> data = doc.getData();
                data.put("snapshotId", doc.getId());
                if (cameraId == null || cameraId.isBlank() || cameraId.equals(data.get("cameraId"))) {
                    list.add(data);
                }
            }
        } catch (Exception e) { System.err.println("[API] Gallery: " + e.getMessage()); }
        return list;
    }

    // Deletes a snapshot's Firestore doc and its Cloudinary image.
    @DeleteMapping("/surveillance/gallery/{snapshotId}")
    public ResponseEntity<?> deleteSnapshot(@PathVariable String snapshotId) {
        try {
            DocumentReference ref = FirestoreClient.getFirestore()
                    .collection("surveillance_snapshots").document(snapshotId);
            DocumentSnapshot doc = ref.get().get();
            if (doc.exists()) {
                String publicId = doc.getString("publicId");
                if (publicId != null && !publicId.isBlank()) {
                    try { cloudinary.uploader().destroy(publicId, Map.of()); }
                    catch (Exception ce) { System.err.println("[API] Cloudinary delete failed: " + ce.getMessage()); }
                }
            }
            ref.delete().get();
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping(value = "/surveillance/images/{filename}", produces = MediaType.IMAGE_JPEG_VALUE)
    public @ResponseBody byte[] serveSnapshotImage(@PathVariable String filename) throws java.io.IOException {
        // Resolve both paths to their canonical real paths to prevent traversal
        Path uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path target = uploadRoot.resolve(Paths.get(filename).getFileName()).normalize();
        // Reject if the resolved path escapes the upload directory
        if (!target.startsWith(uploadRoot) || !Files.isRegularFile(target)) {
            return new byte[0];
        }
        return Files.readAllBytes(target);
    }

    // Removes unused per-request JPEG extraction — now handled by MjpegStreamManager's persistent reader.

    @GetMapping(value = "/surveillance/proxy", produces = MediaType.IMAGE_JPEG_VALUE)
    public @ResponseBody byte[] proxyCameraSnapshot(@RequestParam String url) {
        URI uri;
        try { uri = new URI(url); } catch (Exception e) { return new byte[0]; }
        String host = uri.getHost();
        if (host == null || !host.startsWith(cameraAllowedHost)) {
            System.err.println("[CAM-PROXY] Rejected host: " + host + " (allowed prefix: " + cameraAllowedHost + ")");
            return new byte[0];
        }
        return mjpegStreamManager.getLatestFrame(url);
    }

    private Map<String, Object> nodeToMap(NodeDocument c) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("nodeId", c.getNodeId()); r.put("name", c.getName());
        r.put("location", c.getLocation()); r.put("mqttTopic", c.getMqttTopic());
        r.put("status", c.getStatus()); r.put("buildingId", c.getBuildingId());
        r.put("sensors", c.getSensors()); r.put("addedAt", c.getAddedAt());
        return r;
    }
}
