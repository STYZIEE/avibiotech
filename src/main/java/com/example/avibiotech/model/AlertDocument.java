package com.example.avibiotech.model;

public class AlertDocument {
    private String alertId;
    private String nodeId;
    private String sensor;
    private double value;
    private double threshold;
    private String level;      // ATTENTION | CRITIQUE
    private String message;
    private long   timestamp;
    private boolean resolved;
    private long   resolvedAt;

    public AlertDocument() {}

    public String  getAlertId()            { return alertId; }
    public void    setAlertId(String v)    { this.alertId = v; }
    public String  getNodeId()             { return nodeId; }
    public void    setNodeId(String v)     { this.nodeId = v; }
    public String  getSensor()             { return sensor; }
    public void    setSensor(String v)     { this.sensor = v; }
    public double  getValue()              { return value; }
    public void    setValue(double v)      { this.value = v; }
    public double  getThreshold()          { return threshold; }
    public void    setThreshold(double v)  { this.threshold = v; }
    public String  getLevel()              { return level; }
    public void    setLevel(String v)      { this.level = v; }
    public String  getMessage()            { return message; }
    public void    setMessage(String v)    { this.message = v; }
    public long    getTimestamp()          { return timestamp; }
    public void    setTimestamp(long v)    { this.timestamp = v; }
    public boolean isResolved()            { return resolved; }
    public void    setResolved(boolean v)  { this.resolved = v; }
    public long    getResolvedAt()         { return resolvedAt; }
    public void    setResolvedAt(long v)   { this.resolvedAt = v; }
}
