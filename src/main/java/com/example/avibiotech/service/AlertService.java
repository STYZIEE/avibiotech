package com.example.avibiotech.service;

import com.google.cloud.firestore.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.*;
import java.util.stream.Collectors;

// Evaluates sensor readings against 4-value warn/crit thresholds and creates alerts.
@Service
public class AlertService {

    @Autowired(required = false)
    private EmailService emailService;

    private static final String COLLECTION  = "alerts";
    private static final String CONFIG_DOC  = "config/alert_thresholds";

    public static final Map<String, double[]> THRESHOLDS = new LinkedHashMap<>();
    static {
        //                                  warnMin  warnMax  critMin  critMax
        THRESHOLDS.put("temperature", new double[]{ 18.0,    28.0,    10.0,    35.0   });
        THRESHOLDS.put("humidity",    new double[]{ 40.0,    70.0,    25.0,    85.0   });
        THRESHOLDS.put("gas",         new double[]{ 0.0,     200.0,   0.0,     400.0  });
        THRESHOLDS.put("co2",         new double[]{ 0.0,     1000.0,  0.0,     2000.0 });
        THRESHOLDS.put("h2s",         new double[]{ 0.0,     2.0,     0.0,     10.0   });
        THRESHOLDS.put("lux",         new double[]{ 100.0,   1000.0,  20.0,    1500.0 });
        THRESHOLDS.put("pressure",    new double[]{ 990.0,   1030.0,  970.0,   1050.0 });
    }

    private final Map<String, Long> lastAlertTime = new HashMap<>();

    // Loads saved thresholds from Firestore, falling back to the defaults above.
    @PostConstruct
    public void loadThresholdsFromFirestore() {
        if (FirebaseApp.getApps().isEmpty()) return;
        try {
            DocumentSnapshot doc = FirestoreClient.getFirestore()
                    .document(CONFIG_DOC).get().get();
            if (doc.exists()) {
                for (String sensor : THRESHOLDS.keySet()) {
                    Double warnMin = doc.getDouble(sensor + "_warnMin");
                    Double warnMax = doc.getDouble(sensor + "_warnMax");
                    Double critMin = doc.getDouble(sensor + "_critMin");
                    Double critMax = doc.getDouble(sensor + "_critMax");
                    if (warnMin != null && warnMax != null && critMin != null && critMax != null) {
                        THRESHOLDS.put(sensor, new double[]{ warnMin, warnMax, critMin, critMax });
                    }
                }
                System.out.println("[AlertService] Thresholds loaded from Firestore.");
            }
        } catch (Exception e) {
            System.err.println("[AlertService] Could not load thresholds: " + e.getMessage());
        }
    }

    public void updateThreshold(String sensor, double warnMin, double warnMax,
                                double critMin, double critMax) {
        THRESHOLDS.put(sensor, new double[]{ warnMin, warnMax, critMin, critMax });
        persistThresholds();
        System.out.println("[AlertService] Threshold updated: " + sensor +
                           " warn=[" + warnMin + "," + warnMax + "]" +
                           " crit=[" + critMin + "," + critMax + "]");
    }

    private void persistThresholds() {
        if (FirebaseApp.getApps().isEmpty()) return;
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            for (Map.Entry<String, double[]> e : THRESHOLDS.entrySet()) {
                double[] t = e.getValue();
                data.put(e.getKey() + "_warnMin", t[0]);
                data.put(e.getKey() + "_warnMax", t[1]);
                data.put(e.getKey() + "_critMin", t[2]);
                data.put(e.getKey() + "_critMax", t[3]);
            }
            FirestoreClient.getFirestore().document(CONFIG_DOC).set(data);
        } catch (Exception e) {
            System.err.println("[AlertService] Could not persist thresholds: " + e.getMessage());
        }
    }

    public void evaluateAndAlert(String nodeId, String sensor, double value) {
        double[] t = THRESHOLDS.get(sensor);
        if (t == null) return;
        double warnMin = t[0], warnMax = t[1], critMin = t[2], critMax = t[3];

        String level = null;
        double boundaryHit = 0;

        if (value < critMin)      { level = "CRITICAL"; boundaryHit = critMin; }
        else if (value > critMax) { level = "CRITICAL"; boundaryHit = critMax; }
        else if (value < warnMin) { level = "WARNING";  boundaryHit = warnMin; }
        else if (value > warnMax) { level = "WARNING";  boundaryHit = warnMax; }

        if (level == null) return;

        // Per-node per-sensor per-level cooldown of 10 minutes
        String cooldownKey = nodeId + "_" + sensor + "_" + level;
        long now  = System.currentTimeMillis();
        Long last = lastAlertTime.get(cooldownKey);
        if (last != null && (now - last) < 10 * 60 * 1000L) return;
        lastAlertTime.put(cooldownKey, now);

        String sensorLabel = sensor.substring(0, 1).toUpperCase() + sensor.substring(1);
        String message = String.format("%s on %s: %.2f (out of %s range, boundary %.2f)",
                sensorLabel, nodeId, value,
                "CRITICAL".equals(level) ? "critical" : "warning", boundaryHit);

        Map<String, Object> alert = new LinkedHashMap<>();
        String alertId = sensor + "_" + nodeId + "_" + now;
        alert.put("alertId",    alertId);
        alert.put("nodeId",     nodeId);
        alert.put("sensor",     sensor);
        alert.put("value",      value);
        alert.put("threshold",  boundaryHit);
        alert.put("level",      level);
        alert.put("message",    message);
        alert.put("timestamp",  now);
        alert.put("resolved",   false);
        alert.put("resolvedAt", 0L);

        try {
            if (FirebaseApp.getApps().isEmpty()) return;
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(alertId).set(alert);
            System.out.println("[ALERT] " + level + " — " + message);
            if ("CRITICAL".equals(level) && emailService != null) {
                emailService.sendAlertEmail(nodeId, sensor, value, boundaryHit, level);
            }
        } catch (Exception e) {
            System.err.println("[AlertService] write error: " + e.getMessage());
        }
    }

    public String getSensorStatus(String sensor, double value) {
        double[] t = THRESHOLDS.get(sensor);
        if (t == null) return "SAFE";
        double warnMin = t[0], warnMax = t[1], critMin = t[2], critMax = t[3];

        if (value < critMin || value > critMax) return "CRITICAL";
        if (value < warnMin || value > warnMax) return "WARNING";
        return "SAFE";
    }

    public Map<String, double[]> getThresholds() { return THRESHOLDS; }

    public List<Map<String, Object>> getUnresolvedAlerts() {
        return getAllAlerts(200).stream()
                .filter(a -> Boolean.FALSE.equals(a.get("resolved")))
                .collect(Collectors.toList());
    }

    public List<Map<String, Object>> getAllAlerts(int limit) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (FirebaseApp.getApps().isEmpty()) return list;
        try {
            for (QueryDocumentSnapshot doc : FirestoreClient.getFirestore()
                    .collection(COLLECTION)
                    .orderBy("timestamp", Query.Direction.DESCENDING)
                    .limit(limit)
                    .get().get().getDocuments()) {
                list.add(new LinkedHashMap<>(doc.getData()));
            }
        } catch (Exception e) {
            System.err.println("[AlertService] getAllAlerts error: " + e.getMessage());
        }
        return list;
    }

    public void resolveAlert(String alertId) {
        if (FirebaseApp.getApps().isEmpty()) return;
        try {
            Map<String, Object> u = new HashMap<>();
            u.put("resolved",   true);
            u.put("resolvedAt", System.currentTimeMillis());
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(alertId).update(u);
        } catch (Exception e) {
            System.err.println("[AlertService] resolve error: " + e.getMessage());
        }
    }
}
