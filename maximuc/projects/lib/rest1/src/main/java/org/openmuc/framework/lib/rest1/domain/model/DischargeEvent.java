package org.openmuc.framework.lib.rest1.domain.model;

import java.time.LocalDateTime;

public class DischargeEvent {
    private Long id;
    private String strId;
    private String eventType;
    private Long baselineEventId;
    private Double current;
    private Double usedAh;
    private Double baselineUsedAh;
    private Double baselineReferenceAh;
    private Double nominalCapacityAh;
    private String baselineCapacitySource;
    private Double computedSoh;
    private Double vcutoffSocPct;
    private Boolean endpointReached;
    private Boolean startedFull;
    private Boolean activeBaseline;
    private Boolean automaticMode;
    private Double automaticStartCurrentA;
    private Integer sampleIntervalSeconds;
    private Double timeScaleFactor;
    private String status;
    private String failureReason;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getStrId() { return strId; }
    public void setStrId(String strId) { this.strId = strId; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public Long getBaselineEventId() { return baselineEventId; }
    public void setBaselineEventId(Long baselineEventId) { this.baselineEventId = baselineEventId; }
    public Double getCurrent() { return current; }
    public void setCurrent(Double current) { this.current = current; }
    public Double getUsedAh() { return usedAh; }
    public void setUsedAh(Double usedAh) { this.usedAh = usedAh; }
    public Double getBaselineUsedAh() { return baselineUsedAh; }
    public void setBaselineUsedAh(Double baselineUsedAh) { this.baselineUsedAh = baselineUsedAh; }
    public Double getBaselineReferenceAh() { return baselineReferenceAh; }
    public void setBaselineReferenceAh(Double baselineReferenceAh) { this.baselineReferenceAh = baselineReferenceAh; }
    public Double getNominalCapacityAh() { return nominalCapacityAh; }
    public void setNominalCapacityAh(Double nominalCapacityAh) { this.nominalCapacityAh = nominalCapacityAh; }
    public String getBaselineCapacitySource() { return baselineCapacitySource; }
    public void setBaselineCapacitySource(String baselineCapacitySource) { this.baselineCapacitySource = baselineCapacitySource; }
    public Double getComputedSoh() { return computedSoh; }
    public void setComputedSoh(Double computedSoh) { this.computedSoh = computedSoh; }
    public Double getVcutoffSocPct() { return vcutoffSocPct; }
    public void setVcutoffSocPct(Double vcutoffSocPct) { this.vcutoffSocPct = vcutoffSocPct; }
    public Boolean getEndpointReached() { return endpointReached; }
    public void setEndpointReached(Boolean endpointReached) { this.endpointReached = endpointReached; }
    public Boolean getStartedFull() { return startedFull; }
    public void setStartedFull(Boolean startedFull) { this.startedFull = startedFull; }
    public Boolean getActiveBaseline() { return activeBaseline; }
    public void setActiveBaseline(Boolean activeBaseline) { this.activeBaseline = activeBaseline; }
    public Boolean getAutomaticMode() { return automaticMode; }
    public void setAutomaticMode(Boolean automaticMode) { this.automaticMode = automaticMode; }
    public Double getAutomaticStartCurrentA() { return automaticStartCurrentA; }
    public void setAutomaticStartCurrentA(Double automaticStartCurrentA) { this.automaticStartCurrentA = automaticStartCurrentA; }
    public Integer getSampleIntervalSeconds() { return sampleIntervalSeconds; }
    public void setSampleIntervalSeconds(Integer sampleIntervalSeconds) { this.sampleIntervalSeconds = sampleIntervalSeconds; }
    public Double getTimeScaleFactor() { return timeScaleFactor; }
    public void setTimeScaleFactor(Double timeScaleFactor) { this.timeScaleFactor = timeScaleFactor; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
