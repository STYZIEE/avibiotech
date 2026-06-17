package com.example.avibiotech.model;

import java.util.List;

public class NodeDocument {
    private String nodeId;
    private String name;
    private String location;
    private String description;
    private String mqttTopic;
    private String status;
    private long   addedAt;
    private String buildingId;
    private List<String> sensors; // e.g. ["temperature","humidity","gas"]

    public NodeDocument() {}

    public String getNodeId()            { return nodeId; }
    public void   setNodeId(String v)    { this.nodeId = v; }
    public String getName()              { return name; }
    public void   setName(String v)      { this.name = v; }
    public String getLocation()          { return location; }
    public void   setLocation(String v)  { this.location = v; }
    public String getDescription()       { return description; }
    public void   setDescription(String v){ this.description = v; }
    public String getMqttTopic()         { return mqttTopic; }
    public void   setMqttTopic(String v) { this.mqttTopic = v; }
    public String getStatus()            { return status; }
    public void   setStatus(String v)    { this.status = v; }
    public long   getAddedAt()           { return addedAt; }
    public void   setAddedAt(long v)     { this.addedAt = v; }
    public String getBuildingId()        { return buildingId; }
    public void   setBuildingId(String v){ this.buildingId = v; }
    public List<String> getSensors()     { return sensors; }
    public void   setSensors(List<String> v){ this.sensors = v; }
}
