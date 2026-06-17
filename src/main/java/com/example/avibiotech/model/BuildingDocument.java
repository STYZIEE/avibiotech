package com.example.avibiotech.model;

public class BuildingDocument {
    private String buildingId;
    private String name;
    private String location;
    private String description;
    private long   addedAt;

    public BuildingDocument() {}

    public String getBuildingId()           { return buildingId; }
    public void   setBuildingId(String v)   { this.buildingId = v; }
    public String getName()                 { return name; }
    public void   setName(String v)         { this.name = v; }
    public String getLocation()             { return location; }
    public void   setLocation(String v)     { this.location = v; }
    public String getDescription()          { return description; }
    public void   setDescription(String v)  { this.description = v; }
    public long   getAddedAt()              { return addedAt; }
    public void   setAddedAt(long v)        { this.addedAt = v; }
}
