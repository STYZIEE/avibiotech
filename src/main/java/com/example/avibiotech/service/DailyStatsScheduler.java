package com.example.avibiotech.service;

import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class DailyStatsScheduler {

    @Scheduled(cron = "0 0 * * * ?")   // top of every hour
    public void computeDailyStats() {
        runCompute();
    }

    /** Called directly from the controller for manual trigger */
    public String runCompute() {
        if (FirebaseApp.getApps().isEmpty()) return "Firebase not ready";
        String today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
        long startOfDay = LocalDate.now()
                .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        try {
            Firestore db = FirestoreClient.getFirestore();
            ApiFuture<QuerySnapshot> future = db.collection("telemetry_history")
                    .whereGreaterThanOrEqualTo("timestamp", startOfDay).get();

            Map<String, List<Double>> buckets = new LinkedHashMap<>();
            for (QueryDocumentSnapshot doc : future.get().getDocuments()) {
                String id = doc.getId();
                Object valObj  = doc.get("value");
                Object nodeObj = doc.get("node");
                if (valObj == null || nodeObj == null) continue;
                String[] parts = id.split("_");
                if (parts.length < 2) continue;
                String sensor = parts[0];
                String nodeId = nodeObj.toString();
                double val;
                try { val = ((Number) valObj).doubleValue(); } catch (Exception e) { continue; }
                buckets.computeIfAbsent(nodeId + "|" + sensor, k -> new ArrayList<>()).add(val);
            }

            for (Map.Entry<String, List<Double>> e : buckets.entrySet()) {
                String[] kp = e.getKey().split("\\|");
                String nodeId = kp[0], sensor = kp[1];
                List<Double> vals = e.getValue();
                double avg = vals.stream().mapToDouble(d->d).average().orElse(0);
                double min = vals.stream().mapToDouble(d->d).min().orElse(0);
                double max = vals.stream().mapToDouble(d->d).max().orElse(0);

                Map<String, Object> stat = new LinkedHashMap<>();
                stat.put("nodeId", nodeId); stat.put("sensor", sensor);
                stat.put("date",   today);
                stat.put("avg",    Math.round(avg * 100.0) / 100.0);
                stat.put("min",    Math.round(min * 100.0) / 100.0);
                stat.put("max",    Math.round(max * 100.0) / 100.0);
                stat.put("count",  vals.size());
                stat.put("updatedAt", System.currentTimeMillis());

                db.collection("daily_stats")
                  .document(nodeId + "_" + sensor + "_" + today).set(stat);
            }
            String msg = "Stats computed: " + buckets.size() + " bucket(s) for " + today;
            System.out.println("[DailyStats] " + msg);
            return msg;
        } catch (Exception e) {
            System.err.println("[DailyStats] Error: " + e.getMessage());
            return "Error: " + e.getMessage();
        }
    }
}
