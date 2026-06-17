package com.example.avibiotech.service;

import com.example.avibiotech.model.FlockEventDocument;
import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class FlockEventService {

    private static final String COLLECTION = "flock_events";

    public FlockEventDocument createEvent(FlockEventDocument ev) {
        ev.setTimestamp(System.currentTimeMillis());
        String id = "evt_" + ev.getTimestamp();
        ev.setEventId(id);

        if (FirebaseApp.getApps().isEmpty())
            throw new RuntimeException("Firebase not ready");
        try {
            Firestore db = FirestoreClient.getFirestore();
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("eventId",    ev.getEventId());
            data.put("buildingId", ev.getBuildingId() != null ? ev.getBuildingId() : "");
            data.put("nodeId",     ev.getNodeId()     != null ? ev.getNodeId()     : "");
            data.put("type",       ev.getType());
            data.put("count",      ev.getCount());
            data.put("notes",      ev.getNotes()       != null ? ev.getNotes()      : "");
            data.put("timestamp",  ev.getTimestamp());
            data.put("recordedBy", ev.getRecordedBy() != null ? ev.getRecordedBy() : "admin");
            db.collection(COLLECTION).document(id).set(data).get();
        } catch (Exception e) {
            throw new RuntimeException("Failed to save event: " + e.getMessage(), e);
        }
        return ev;
    }

    public List<Map<String, Object>> getAllEvents(int limit) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (FirebaseApp.getApps().isEmpty()) return list;
        try {
            Firestore db = FirestoreClient.getFirestore();
            ApiFuture<QuerySnapshot> future = db.collection(COLLECTION)
                    .orderBy("timestamp", Query.Direction.DESCENDING)
                    .limit(limit).get();
            for (QueryDocumentSnapshot doc : future.get().getDocuments())
                list.add(new LinkedHashMap<>(doc.getData()));
        } catch (Exception e) {
            System.err.println("[FlockEventService] " + e.getMessage());
        }
        return list;
    }

    // Updates only the non-null fields of an existing event; eventId and timestamp stay unchanged.
    public FlockEventDocument updateEvent(String eventId, FlockEventDocument updates) {
        if (FirebaseApp.getApps().isEmpty())
            throw new RuntimeException("Firebase not ready");
        try {
            Firestore db = FirestoreClient.getFirestore();
            Map<String, Object> data = new HashMap<>();
            if (updates.getType()       != null) data.put("type",       updates.getType());
            if (updates.getBuildingId() != null) data.put("buildingId", updates.getBuildingId());
            if (updates.getNodeId()     != null) data.put("nodeId",     updates.getNodeId());
            data.put("count", updates.getCount());
            if (updates.getNotes()      != null) data.put("notes",      updates.getNotes());
            if (updates.getRecordedBy() != null) data.put("recordedBy", updates.getRecordedBy());
            db.collection(COLLECTION).document(eventId).update(data).get();
        } catch (Exception e) {
            throw new RuntimeException("Failed to update event: " + e.getMessage(), e);
        }
        return updates;
    }

    // Deletes a flock event by ID; does not touch telemetry, alerts, or other historical data.
    public void deleteEvent(String eventId) {
        if (FirebaseApp.getApps().isEmpty())
            throw new RuntimeException("Firebase not ready");
        try {
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(eventId).delete().get();
            System.out.println("[FlockEventService] Deleted: " + eventId);
        } catch (Exception e) {
            throw new RuntimeException("Failed to delete event: " + e.getMessage(), e);
        }
    }
}
