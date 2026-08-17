package org.openmuc.framework.lib.rest1.domain.model;

import java.time.LocalDateTime;

public class SocVoltageCurvePoint {
    private Long id;
    private String strId;
    private Long sourceEventId;
    private Double socPct;
    private Double voltageV;
    private Integer sampleCount;
    private Boolean active;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getStrId() { return strId; }
    public void setStrId(String strId) { this.strId = strId; }
    public Long getSourceEventId() { return sourceEventId; }
    public void setSourceEventId(Long sourceEventId) { this.sourceEventId = sourceEventId; }
    public Double getSocPct() { return socPct; }
    public void setSocPct(Double socPct) { this.socPct = socPct; }
    public Double getVoltageV() { return voltageV; }
    public void setVoltageV(Double voltageV) { this.voltageV = voltageV; }
    public Integer getSampleCount() { return sampleCount; }
    public void setSampleCount(Integer sampleCount) { this.sampleCount = sampleCount; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
