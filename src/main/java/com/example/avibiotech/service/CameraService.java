package com.example.avibiotech.service;

import com.example.avibiotech.model.CameraDocument;
import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

// Firestore CRUD for cameras registered via the dashboard.
@Service
public class CameraService {

    private static final String COLLECTION = "cameras";

    public List<CameraDocument> getAllCameras() {
        List<CameraDocument> list = new ArrayList<>();
        if (FirebaseApp.getApps().isEmpty()) return list;
        try {
            ApiFuture<QuerySnapshot> future = FirestoreClient.getFirestore()
                    .collection(COLLECTION).get();
            for (QueryDocumentSnapshot doc : future.get().getDocuments()) {
                list.add(doc.toObject(CameraDocument.class));
            }
        } catch (Exception e) {
            System.err.println("[CameraService] getAllCameras error: " + e.getMessage());
        }
        return list;
    }

    public CameraDocument saveCamera(CameraDocument cam) {
        if (FirebaseApp.getApps().isEmpty())
            throw new RuntimeException("Firebase not ready");
        if (cam.getCameraId() == null || cam.getCameraId().isBlank())
            cam.setCameraId("cam_" + System.currentTimeMillis());
        if (cam.getAddedAt() == 0) cam.setAddedAt(System.currentTimeMillis());
        try {
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(cam.getCameraId())
                    .set(cam).get();
            System.out.println("[CameraService] Saved camera: " + cam.getCameraId() + " -> " + cam.getUrl());
        } catch (Exception e) {
            throw new RuntimeException("Failed to save camera: " + e.getMessage(), e);
        }
        return cam;
    }

    public void deleteCamera(String cameraId) {
        if (FirebaseApp.getApps().isEmpty())
            throw new RuntimeException("Firebase not ready");
        try {
            FirestoreClient.getFirestore()
                    .collection(COLLECTION).document(cameraId).delete().get();
            System.out.println("[CameraService] Deleted camera: " + cameraId);
        } catch (Exception e) {
            throw new RuntimeException("Failed to delete camera: " + e.getMessage(), e);
        }
    }
}
