package org.openmuc.framework.lib.rest1.domain.model;

import java.time.LocalDateTime;

public class DischargeCalibrationConfig {
    public static final String DIRECTION_NEGATIVE = "NEGATIVE";
    public static final String DIRECTION_POSITIVE = "POSITIVE";

    private Long id;
    private String dischargeCurrentDirection;
    private Boolean automaticMode;
    private Double automaticStartCurrentA;
    private Double automaticStopCurrentA;
    private Integer sampleIntervalSeconds;
    private Double timeScaleFactor;
    private Integer invalidSampleLimit;
    private Integer risingVoltageSampleLimit;
    private LocalDateTime updatedAt;

    public static DischargeCalibrationConfig defaults() {
        DischargeCalibrationConfig config = new DischargeCalibrationConfig();
        config.setId(1L);
        config.setDischargeCurrentDirection(DIRECTION_NEGATIVE);
        config.setAutomaticMode(true);
        config.setAutomaticStartCurrentA(6.0);
        config.setAutomaticStopCurrentA(0.0);
        config.setSampleIntervalSeconds(60);
        config.setTimeScaleFactor(1.0);
        config.setInvalidSampleLimit(5);
        config.setRisingVoltageSampleLimit(5);
        return config;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getDischargeCurrentDirection() { return dischargeCurrentDirection; }
    public void setDischargeCurrentDirection(String dischargeCurrentDirection) { this.dischargeCurrentDirection = dischargeCurrentDirection; }
    public Boolean getAutomaticMode() { return automaticMode; }
    public void setAutomaticMode(Boolean automaticMode) { this.automaticMode = automaticMode; }
    public Double getAutomaticStartCurrentA() { return automaticStartCurrentA; }
    public void setAutomaticStartCurrentA(Double automaticStartCurrentA) { this.automaticStartCurrentA = automaticStartCurrentA; }
    public Double getAutomaticStopCurrentA() { return automaticStopCurrentA; }
    public void setAutomaticStopCurrentA(Double automaticStopCurrentA) { this.automaticStopCurrentA = automaticStopCurrentA; }
    public Integer getSampleIntervalSeconds() { return sampleIntervalSeconds; }
    public void setSampleIntervalSeconds(Integer sampleIntervalSeconds) { this.sampleIntervalSeconds = sampleIntervalSeconds; }
    public Double getTimeScaleFactor() { return timeScaleFactor; }
    public void setTimeScaleFactor(Double timeScaleFactor) { this.timeScaleFactor = timeScaleFactor; }
    public Integer getInvalidSampleLimit() { return invalidSampleLimit; }
    public void setInvalidSampleLimit(Integer invalidSampleLimit) { this.invalidSampleLimit = invalidSampleLimit; }
    public Integer getRisingVoltageSampleLimit() { return risingVoltageSampleLimit; }
    public void setRisingVoltageSampleLimit(Integer risingVoltageSampleLimit) { this.risingVoltageSampleLimit = risingVoltageSampleLimit; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
