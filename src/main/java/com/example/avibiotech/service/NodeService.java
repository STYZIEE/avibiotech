package com.example.avibiotech.service;

import com.example.avibiotech.config.MqttConsumerConfig;
import com.example.avibiotech.model.NodeDocument;
import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class NodeService {

    @Autowired
    private MqttConsumerConfig mqttConsumerConfig;
    private static final String COLLECTION = "nodes";

    @EventListener(ContextRefreshedEvent.class)
    public void loadPersistedNodes() {
        if (FirebaseApp.getApps().isEmpty()) return;
        try {
            List<QueryDocumentSnapshot> docs = FirestoreClient.getFirestore()
                    .collection(COLLECTION).get().get().getDocuments();
            for (QueryDocumentSnapshot doc : docs) {
                String mqttTopic = doc.getString("mqttTopic");
                String nodeId    = doc.getString("nodeId");
                if (mqttTopic != null && nodeId != null) {
                    MqttConsumerConfig.ensureNodeInLiveTelemetry(nodeId);
                    mqttConsumerConfig.subscribeToTopic("avibiotech/" + mqttTopic + "/#");
                }
            }
            System.out.println("[NodeService] Loaded " + docs.size() + " node(s).");
        } catch (Exception e) { System.err.println("[NodeService] Load error: " + e.getMessage()); }
    }

    public NodeDocument createNode(NodeDocument node) {
        node.setStatus("PENDING");
        node.setAddedAt(System.currentTimeMillis());
        if (node.getMqttTopic() == null || node.getMqttTopic().isBlank()) {
            node.setMqttTopic(node.getNodeId().toLowerCase()
                    .replace("esp32-", "node").replaceAll("[^a-z0-9]", ""));
        }
        if (node.getSensors() == null || node.getSensors().isEmpty()) {
            node.setSensors(List.of("temperature", "humidity", "gas"));
        }
        try {
            Map<String, Object> data = nodeToMap(node);
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(node.getNodeId()).set(data).get();
            MqttConsumerConfig.ensureNodeInLiveTelemetry(node.getNodeId());
            mqttConsumerConfig.subscribeToTopic("avibiotech/" + node.getMqttTopic() + "/#");
            System.out.println("[NodeService] Registered: " + node.getNodeId());
        } catch (Exception e) { throw new RuntimeException("Failed to save node: " + e.getMessage(), e); }
        return node;
    }

    public NodeDocument updateNode(String nodeId, NodeDocument updates) {
        try {
            Firestore db = FirestoreClient.getFirestore();
            Map<String, Object> data = new LinkedHashMap<>();
            if (updates.getName()        != null) data.put("name",        updates.getName());
            if (updates.getLocation()    != null) data.put("location",    updates.getLocation());
            if (updates.getDescription() != null) data.put("description", updates.getDescription());
            if (updates.getBuildingId()  != null) data.put("buildingId",  updates.getBuildingId());
            if (updates.getSensors()     != null) data.put("sensors",     updates.getSensors());
            if (updates.getMqttTopic()   != null) {
                data.put("mqttTopic", updates.getMqttTopic());
                mqttConsumerConfig.subscribeToTopic("avibiotech/" + updates.getMqttTopic() + "/#");
            }
            db.collection(COLLECTION).document(nodeId).update(data).get();
        } catch (Exception e) { throw new RuntimeException("Failed to update node: " + e.getMessage(), e); }
        return updates;
    }

    public void deleteNode(String nodeId) {
        try {
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(nodeId).delete().get();
            System.out.println("[NodeService] Deleted: " + nodeId);
        } catch (Exception e) { throw new RuntimeException("Failed to delete node: " + e.getMessage(), e); }
    }

    public List<Map<String, Object>> getAllNodes() {
        List<Map<String, Object>> result = new ArrayList<>();
        if (FirebaseApp.getApps().isEmpty()) return result;
        try {
            for (QueryDocumentSnapshot doc : FirestoreClient.getFirestore()
                    .collection(COLLECTION).orderBy("addedAt", Query.Direction.ASCENDING)
                    .get().get().getDocuments()) {
                Map<String, Object> data = new LinkedHashMap<>(doc.getData());
                String nodeId = doc.getString("nodeId");
                if (nodeId != null && MqttConsumerConfig.hasLiveTelemetry(nodeId))
                    data.put("status", "ONLINE");
                result.add(data);
            }
        } catch (Exception e) { System.err.println("[NodeService] List error: " + e.getMessage()); }
        return result;
    }

    private Map<String, Object> nodeToMap(NodeDocument n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nodeId",      n.getNodeId());
        m.put("name",        n.getName());
        m.put("location",    n.getLocation()    != null ? n.getLocation()    : "");
        m.put("description", n.getDescription() != null ? n.getDescription() : "");
        m.put("mqttTopic",   n.getMqttTopic());
        m.put("status",      n.getStatus());
        m.put("addedAt",     n.getAddedAt());
        m.put("buildingId",  n.getBuildingId()  != null ? n.getBuildingId()  : "");
        m.put("sensors",     n.getSensors());
        return m;
    }
}
