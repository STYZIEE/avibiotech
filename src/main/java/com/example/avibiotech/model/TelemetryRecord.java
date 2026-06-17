package com.example.avibiotech.model;

import jakarta.persistence.*;

// Local SQLite record for a sensor reading or a node status event.
@Entity
@Table(name = "telemetry",
       indexes = {
           @Index(name = "idx_synced",   columnList = "synced"),
           @Index(name = "idx_is_status", columnList = "isStatus")
       })
public class TelemetryRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nodeId;

    @Column(nullable = false)
    private String sensor;

    @Column(nullable = false)
    private double value;

    @Column
    private String sensorStatus;

    @Column
    private String textValue;

    @Column(nullable = false)
    private boolean isStatus = false;

    @Column(nullable = false)
    private long timestamp;

    @Column(nullable = false)
    private boolean synced = false;

    @Column(nullable = false)
    private int retryCount = 0;

    public TelemetryRecord() {}

    public TelemetryRecord(String nodeId, String sensor, double value,
                           String sensorStatus, long timestamp) {
        this.nodeId        = nodeId;
        this.sensor        = sensor;
        this.value         = value;
        this.sensorStatus  = sensorStatus;
        this.timestamp     = timestamp;
        this.isStatus      = false;
    }

    public TelemetryRecord(String nodeId, String statusPayload, long timestamp) {
        this.nodeId     = nodeId;
        this.sensor     = "status";
        this.value      = 0;
        this.textValue  = statusPayload;
        this.timestamp  = timestamp;
        this.isStatus   = true;
    }

    public Long    getId()           { return id; }
    public String  getNodeId()       { return nodeId; }
    public String  getSensor()       { return sensor; }
    public double  getValue()        { return value; }
    public String  getSensorStatus() { return sensorStatus; }
    public String  getTextValue()    { return textValue; }
    public boolean isStatus()        { return isStatus; }
    public long    getTimestamp()    { return timestamp; }
    public boolean isSynced()        { return synced; }
    public int     getRetryCount()   { return retryCount; }

    public void setSynced(boolean v)      { this.synced = v; }
    public void incrementRetry()          { this.retryCount++; }
    public void setRetryCount(int v)      { this.retryCount = v; }
}
