package org.openmuc.framework.lib.rest1.domain.model;

import java.time.LocalDateTime;

public class DischargeSample {
    private Long id;
    private Long eventId;
    private String strId;
    private LocalDateTime sampleTime;
    private Double avgVoltageV;
    private Double currentA;
    private Double deltaSeconds;
    private Double usedAh;
    private Double temperatureC;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getEventId() { return eventId; }
    public void setEventId(Long eventId) { this.eventId = eventId; }
    public String getStrId() { return strId; }
    public void setStrId(String strId) { this.strId = strId; }
    public LocalDateTime getSampleTime() { return sampleTime; }
    public void setSampleTime(LocalDateTime sampleTime) { this.sampleTime = sampleTime; }
    public Double getAvgVoltageV() { return avgVoltageV; }
    public void setAvgVoltageV(Double avgVoltageV) { this.avgVoltageV = avgVoltageV; }
    public Double getCurrentA() { return currentA; }
    public void setCurrentA(Double currentA) { this.currentA = currentA; }
    public Double getDeltaSeconds() { return deltaSeconds; }
    public void setDeltaSeconds(Double deltaSeconds) { this.deltaSeconds = deltaSeconds; }
    public Double getUsedAh() { return usedAh; }
    public void setUsedAh(Double usedAh) { this.usedAh = usedAh; }
    public Double getTemperatureC() { return temperatureC; }
    public void setTemperatureC(Double temperatureC) { this.temperatureC = temperatureC; }
}
