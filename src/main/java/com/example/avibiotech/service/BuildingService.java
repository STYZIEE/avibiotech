package com.example.avibiotech.service;

import com.example.avibiotech.model.BuildingDocument;
import com.google.cloud.firestore.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class BuildingService {

    private static final String COLLECTION = "buildings";

    public BuildingDocument createBuilding(BuildingDocument b) {
        b.setAddedAt(System.currentTimeMillis());
        if (b.getBuildingId() == null || b.getBuildingId().isBlank()) {
            String base = b.getName().toLowerCase()
                    .replaceAll("[^a-z0-9]", "-").replaceAll("-+", "-").replaceAll("^-|-$", "");
            b.setBuildingId(base + "-" + (System.currentTimeMillis() % 10000));
        }
        try {
            Map<String, Object> data = toMap(b);
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(b.getBuildingId()).set(data).get();
        } catch (Exception e) { throw new RuntimeException("Failed to save building: " + e.getMessage(), e); }
        return b;
    }

    public BuildingDocument updateBuilding(String buildingId, BuildingDocument updates) {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            if (updates.getName()        != null) data.put("name",        updates.getName());
            if (updates.getLocation()    != null) data.put("location",    updates.getLocation());
            if (updates.getDescription() != null) data.put("description", updates.getDescription());
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(buildingId).update(data).get();
        } catch (Exception e) { throw new RuntimeException("Failed to update building: " + e.getMessage(), e); }
        return updates;
    }

    public void deleteBuilding(String buildingId) {
        try {
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(buildingId).delete().get();
        } catch (Exception e) { throw new RuntimeException("Failed to delete building: " + e.getMessage(), e); }
    }

    public List<Map<String, Object>> getAllBuildings() {
        List<Map<String, Object>> result = new ArrayList<>();
        if (FirebaseApp.getApps().isEmpty()) return result;
        try {
            for (QueryDocumentSnapshot doc : FirestoreClient.getFirestore()
                    .collection(COLLECTION).orderBy("addedAt", Query.Direction.ASCENDING)
                    .get().get().getDocuments())
                result.add(new LinkedHashMap<>(doc.getData()));
        } catch (Exception e) { System.err.println("[BuildingService] List: " + e.getMessage()); }
        return result;
    }

    private Map<String, Object> toMap(BuildingDocument b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("buildingId",  b.getBuildingId());
        m.put("name",        b.getName());
        m.put("location",    b.getLocation()    != null ? b.getLocation()    : "");
        m.put("description", b.getDescription() != null ? b.getDescription() : "");
        m.put("addedAt",     b.getAddedAt());
        return m;
    }
}
