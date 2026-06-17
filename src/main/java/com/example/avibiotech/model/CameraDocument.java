package com.example.avibiotech.model;

// Camera registered via the dashboard, stored in Firestore "cameras" collection.
public class CameraDocument {

    private String cameraId;
    private String name;
    private String url;
    private long   addedAt;

    public CameraDocument() {}

    public CameraDocument(String cameraId, String name, String url, long addedAt) {
        this.cameraId = cameraId;
        this.name     = name;
        this.url      = url;
        this.addedAt  = addedAt;
    }

    public String getCameraId()        { return cameraId; }
    public void   setCameraId(String v){ this.cameraId = v; }
    public String getName()            { return name; }
    public void   setName(String v)    { this.name = v; }
    public String getUrl()             { return url; }
    public void   setUrl(String v)     { this.url = v; }
    public long   getAddedAt()         { return addedAt; }
    public void   setAddedAt(long v)   { this.addedAt = v; }
}
