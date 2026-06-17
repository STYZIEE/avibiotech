package com.example.avibiotech.model;

public class FlockEventDocument {
    private String eventId;
    private String buildingId;
    private String nodeId;
    private String type;        // MORTALITY | ARRIVAL | DEPARTURE | VACCINATION | NOTE
    private int    count;
    private String notes;
    private long   timestamp;
    private String recordedBy;

    public FlockEventDocument() {}

    public String getEventId()              { return eventId; }
    public void   setEventId(String v)      { this.eventId = v; }
    public String getBuildingId()           { return buildingId; }
    public void   setBuildingId(String v)   { this.buildingId = v; }
    public String getNodeId()               { return nodeId; }
    public void   setNodeId(String v)       { this.nodeId = v; }
    public String getType()                 { return type; }
    public void   setType(String v)         { this.type = v; }
    public int    getCount()                { return count; }
    public void   setCount(int v)           { this.count = v; }
    public String getNotes()                { return notes; }
    public void   setNotes(String v)        { this.notes = v; }
    public long   getTimestamp()            { return timestamp; }
    public void   setTimestamp(long v)      { this.timestamp = v; }
    public String getRecordedBy()           { return recordedBy; }
    public void   setRecordedBy(String v)   { this.recordedBy = v; }
}
