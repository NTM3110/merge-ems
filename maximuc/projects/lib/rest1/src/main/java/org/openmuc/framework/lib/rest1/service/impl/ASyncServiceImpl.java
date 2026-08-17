package org.openmuc.framework.lib.rest1.service.impl;

import org.openmuc.framework.lib.rest1.service.ASyncService;
import org.openmuc.framework.lib.rest1.domain.model.SoHSchedule;
import org.openmuc.framework.lib.rest1.common.enums.DischargeState;

import java.util.concurrent.CompletableFuture;
import java.time.LocalDateTime;

import org.openmuc.framework.lib.rest1.sql.SoHScheduleRepoImpl;
import org.openmuc.framework.lib.rest1.sql.LatestValueRepoImpl;
import org.openmuc.framework.lib.rest1.sql.EntityRepoImpl;
import org.openmuc.framework.lib.rest1.sql.DischargeCalibrationConfigRepoImpl;
import org.openmuc.framework.lib.rest1.sql.DischargeEventRepoImpl;
import org.openmuc.framework.lib.rest1.sql.DischargeSampleRepoImpl;
import org.openmuc.framework.lib.rest1.sql.SocVoltageCurveRepoImpl;
import org.openmuc.framework.lib.rest1.domain.model.LatestValue;
import org.openmuc.framework.lib.rest1.domain.model.DischargeCalibrationConfig;
import org.openmuc.framework.lib.rest1.domain.model.DischargeEvent;
import org.openmuc.framework.lib.rest1.domain.model.DischargeSample;
import org.openmuc.framework.lib.rest1.domain.model.SocVoltageCurvePoint;
import org.openmuc.framework.dataaccess.Channel;
import org.openmuc.framework.dataaccess.DataAccessService;
import org.openmuc.framework.data.Record;

import static org.openmuc.framework.lib.rest1.common.enums.Status.ACTIVE;
import static org.openmuc.framework.lib.rest1.common.enums.DischargeState.RUNNING;
import static org.openmuc.framework.lib.rest1.common.enums.DischargeState.STOPPED;
import org.openmuc.framework.lib.rest1.common.utils.TemperatureFactor;

import java.util.Objects;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ASyncServiceImpl implements ASyncService {
    private final SoHScheduleRepoImpl sohScheduleRepoImpl = new SoHScheduleRepoImpl();
    private final DischargeCalibrationConfigRepoImpl dischargeConfigRepo = new DischargeCalibrationConfigRepoImpl();
    private final DischargeEventRepoImpl dischargeEventRepo = new DischargeEventRepoImpl();
    private final DischargeSampleRepoImpl dischargeSampleRepo = new DischargeSampleRepoImpl();
    private final SocVoltageCurveRepoImpl socVoltageCurveRepo = new SocVoltageCurveRepoImpl();
    private volatile DataAccessService dataAccessService;
    // private LatestValueRepoImpl latestValueRepoImpl;
    private final EntityRepoImpl entityRepoImpl = new EntityRepoImpl();
    public static final int INTERVAL = 1;
    private static final Logger logger = LoggerFactory.getLogger(ASyncServiceImpl.class);
    private static final int MAX_CURVES_PER_STRING = 3;

    public void setDataAccessService(DataAccessService dataAccessService) {
        this.dataAccessService = dataAccessService;
    }
    
    @Override
    public CompletableFuture<String> calculateSoh(Long id, String strId) {
        // TODO Auto-generated method stub
        return CompletableFuture.runAsync(() -> {
            boolean shouldContinue = true;
            try{
                while (shouldContinue) {
                    // System.out.println("JUST DUMP messagesa\n");
                    System.out.println("Calculating SoH for SoH Schedule ID: " + id + ", String ID: " + strId);
                    SoHSchedule sohSchedule = sohScheduleRepoImpl.findByIdAndStateInAndStatus(id, Arrays.asList(RUNNING,STOPPED),ACTIVE);
                    System.out.println("SoH Schedule found here: " + sohSchedule);
                    if(sohSchedule == null){
                        System.out.println("No SoH Schedule found with ID: " + id + " in RUNNING or STOPPED state.");
                        // Thread.currentThread().interrupt();
                        shouldContinue = false;
                        break;
                    }
                    if (sohSchedule.getState().equals(DischargeState.STOPPED)) {
                        System.out.println("SoH Schedule with ID: " + id + " has been STOPPED. Finalizing as SUCCESS.");
                        try {
                            stopThreadSuccess(sohSchedule);
                            System.out.println("SoH Schedule with ID: " + id + " finalized as SUCCESS.");
                        } catch (Exception stopEx) {
                            System.out.println("ERROR finalizing schedule " + id + " as SUCCESS: " + stopEx);
                            stopEx.printStackTrace();
                        }
                        shouldContinue = false;
                        break;
                    }

                    LatestValue CnominalValue = LatestValueRepoImpl.findLatestValueByChannelId(strId + "_Cnominal");
                    if (CnominalValue == null) {
                        System.out.println("Cnominal value not found for String ID: " + strId);
                        stopThreadFail(sohSchedule);
                        shouldContinue = false;
                        break;
                    }
                    if (Objects.isNull(CnominalValue.getValueDouble())) {
                        System.out.println("Cnominal value is null for String ID: " + strId);
                        stopThreadFail(sohSchedule);
                        shouldContinue = false;
                        break;
                    }
                    double cNominal = CnominalValue.getValueDouble();

                    Double socValueAfter = entityRepoImpl.getSocValue(sohSchedule.getStrId());
                    if (Objects.isNull(socValueAfter)) {
                        System.out.println("SoC value is null for String ID: " + strId);
                        stopThreadFail(sohSchedule);
                        shouldContinue = false;
                        break;
                    }

                    double cNominalAs = cNominal * 3600;
                    double usedQ  = sohSchedule.getUsedQ();
                    double current = entityRepoImpl.getCurrentValue(sohSchedule.getStrId());
                    double temperature = entityRepoImpl.getTemperatureValue(sohSchedule.getStrId());
                    usedQ += Math.abs(current) * INTERVAL * TemperatureFactor.getFactor(temperature);
                    double socDropFraction = (sohSchedule.getSocBefore() - socValueAfter) / 100.0;
                    double soh;
                    if (socDropFraction <= 0) {
                        soh = sohSchedule.getSoh() != null ? sohSchedule.getSoh() : 100d;
                    } else {
                        soh = Math.abs(usedQ) / socDropFraction / cNominalAs * 100.0;
                    }
                    if (soh > 100) {
                        soh = 100d;
                    }
                    sohSchedule.setSoh(soh);
                    sohSchedule.setUsedQ(usedQ);
                    sohSchedule.setSocAfter(socValueAfter);
                    sohSchedule.setUpdateDatetime(LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
                    sohScheduleRepoImpl.save(sohSchedule);

                    Thread.sleep(INTERVAL * 1000);
                }
            } catch (Exception e) {
                System.out.println("Error in calculateSoh: " + e);
                e.printStackTrace();
                Thread.currentThread().interrupt();
            }
        }).thenApply(v -> "Task completed");
    }

    @Override
    public CompletableFuture<String> calculateDischarge(Long id, String strId) {
        return CompletableFuture.runAsync(() -> {
            LocalDateTime previousSampleTime = null;
            double usedAh = 0.0;
            int invalidSampleStreak = 0;
            int risingVoltageStreak = 0;
            Double previousAvgVoltage = null;
            RuntimeValues lastValidValues = null;
            try {
                while (true) {
                    DischargeEvent event = dischargeEventRepo.findById(id);
                    if (event == null) {
                        break;
                    }
                    if (DischargeServiceImpl.STATUS_STOPPED.equals(event.getStatus())) {
                        finalizeStoppedEvent(event, strId, previousSampleTime);
                        break;
                    }
                    if (!DischargeServiceImpl.STATUS_RUNNING.equals(event.getStatus())) {
                        break;
                    }

                    LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
                    double realDeltaSeconds = previousSampleTime == null
                            ? 0.0
                            : java.time.Duration.between(previousSampleTime, now).toMillis() / 1000.0;
                    previousSampleTime = now;

                    DischargeCalibrationConfig dischargeConfig = dischargeConfigRepo.find();
                    RuntimeValues values = readRuntimeValues(strId);
                    if (!values.isValid()) {
                        invalidSampleStreak++;
                        int invalidLimit = invalidSampleLimit(dischargeConfig);
                        if (invalidSampleStreak > invalidLimit) {
                            failEvent(event, "Live channel values were invalid for more than "
                                    + invalidLimit + " consecutive samples.");
                            break;
                        }
                        if (lastValidValues == null) {
                            Thread.sleep(Math.max(1, event.getSampleIntervalSeconds() == null
                                    ? 60 : event.getSampleIntervalSeconds()) * 1000L);
                            continue;
                        }
                        values = lastValidValues;
                    }
                    else {
                        invalidSampleStreak = 0;
                        lastValidValues = values;
                    }
                    Double current = values.current;
                    Double avgVoltage = values.avgVoltage;
                    Double minVoltage = values.minVoltage;
                    Double temperature = values.temperature;
                    Double vcutoff = values.vcutoff;
                    Double cnominal = values.cnominal;

                    double dischargeMagnitude = DischargeServiceImpl.dischargeMagnitude(current, dischargeConfig);
                    double deltaSeconds = scaleDeltaSeconds(realDeltaSeconds, event);

                    usedAh = event.getUsedAh() == null ? usedAh : event.getUsedAh();
                    usedAh = addUsedAh(usedAh, dischargeMagnitude, deltaSeconds, temperature);

                    saveDischargeSample(id, strId, now, avgVoltage, current, deltaSeconds, usedAh, temperature);

                    event.setUsedAh(usedAh);
                    event.setCurrent(current);
                    dischargeEventRepo.save(event);

                    risingVoltageStreak = updateRisingVoltageStreak(previousAvgVoltage, avgVoltage, risingVoltageStreak);
                    previousAvgVoltage = avgVoltage;
                    int risingLimit = risingVoltageSampleLimit(dischargeConfig);
                    if (risingVoltageStreak >= risingLimit) {
                        markChargeDetected(event, "Average voltage rose for " + risingVoltageStreak
                                + " consecutive samples during discharge.");
                        break;
                    }

                    if (hasReachedVcutoff(minVoltage, vcutoff, usedAh)) {
                        completeDischargeEvent(event, cnominal);
                        break;
                    }
                    if (isManualChargeDetected(event, current, dischargeConfig)) {
                        markChargeDetected(event, "Charge current was detected during manual discharge.");
                        break;
                    }
                    if (isAutomaticStopCurrent(event, dischargeMagnitude, dischargeConfig)) {
                        failEvent(event, "Discharge current reached the stop threshold before Vcutoff.");
                        break;
                    }

                    int sampleInterval = event.getSampleIntervalSeconds() == null ? 60 : event.getSampleIntervalSeconds();
                    if (waitForNextSampleOrAutomaticStop(id, strId, sampleInterval, now)) {
                        break;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                logger.error("Error in calculateDischarge for event {} / {}", id, strId, e);
                DischargeEvent event = dischargeEventRepo.findById(id);
                if (event != null) {
                    failEvent(event, "Unexpected error during discharge calculation: " + e.getMessage());
                }
            }
        }).thenApply(v -> "Task completed");
    }

    private boolean waitForNextSampleOrAutomaticStop(Long id, String strId, int sampleInterval,
            LocalDateTime previousSampleTime) throws InterruptedException {
        long deadline = System.currentTimeMillis() + Math.max(1, sampleInterval) * 1000L;
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(Math.min(1000L, Math.max(1L, deadline - System.currentTimeMillis())));

            DischargeEvent event = dischargeEventRepo.findById(id);
            if (event == null) {
                return true;
            }
            if (DischargeServiceImpl.STATUS_STOPPED.equals(event.getStatus())) {
                finalizeStoppedEvent(event, strId, previousSampleTime);
                return true;
            }
            if (!DischargeServiceImpl.STATUS_RUNNING.equals(event.getStatus())) {
                return true;
            }

            DischargeCalibrationConfig dischargeConfig = dischargeConfigRepo.find();
            RuntimeValues values = readRuntimeValues(strId);
            Double current = values.current;
            if (!isUsable(current)) {
                continue;
            }
            event.setCurrent(current);
            dischargeEventRepo.save(event);
            double dischargeMagnitude = DischargeServiceImpl.dischargeMagnitude(current, dischargeConfig);
            Double avgVoltage = values.avgVoltage;
            Double minVoltage = values.minVoltage;
            Double vcutoff = values.vcutoff;
            boolean voltageStop = isPositiveUsable(minVoltage) && isPositiveUsable(vcutoff) && minVoltage <= vcutoff;
            boolean manualChargeStop = isManualChargeDetected(event, current, dischargeConfig);
            boolean automaticCurrentStop = isAutomaticStopCurrent(event, dischargeMagnitude, dischargeConfig);
            if (!voltageStop && !manualChargeStop && !automaticCurrentStop) {
                continue;
            }

            LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
            double realDeltaSeconds = previousSampleTime == null
                    ? 0.0
                    : java.time.Duration.between(previousSampleTime, now).toMillis() / 1000.0;
            double deltaSeconds = scaleDeltaSeconds(realDeltaSeconds, event);
            Double temperature = values.temperature;
            Double cnominal = values.cnominal;

            if (!isPositiveUsable(avgVoltage) || !isPositiveUsable(minVoltage) || !isPositiveUsable(vcutoff)
                    || !isPositiveUsable(cnominal)) {
                continue;
            }

            double usedAh = event.getUsedAh() == null ? 0.0 : event.getUsedAh();
            usedAh = addUsedAh(usedAh, dischargeMagnitude, deltaSeconds, temperature);
            saveDischargeSample(id, strId, now, avgVoltage, current, deltaSeconds, usedAh, temperature);
            event.setUsedAh(usedAh);
            event.setCurrent(current);
            dischargeEventRepo.save(event);

            if (hasReachedVcutoff(minVoltage, vcutoff, usedAh)) {
                completeDischargeEvent(event, cnominal);
            }
            else if (manualChargeStop) {
                markChargeDetected(event, "Charge current was detected during manual discharge.");
            }
            else {
                failEvent(event, "Discharge current reached the stop threshold before Vcutoff.");
            }
            return true;
        }
        return false;
    }

    private void saveDischargeSample(Long id, String strId, LocalDateTime sampleTime, Double avgVoltage,
            Double current, double deltaSeconds, double usedAh, Double temperature) {
        DischargeSample sample = new DischargeSample();
        sample.setEventId(id);
        sample.setStrId(strId);
        sample.setSampleTime(sampleTime);
        sample.setAvgVoltageV(avgVoltage);
        sample.setCurrentA(current);
        sample.setDeltaSeconds(deltaSeconds);
        sample.setUsedAh(usedAh);
        sample.setTemperatureC(temperature);
        dischargeSampleRepo.save(sample);
    }

    private boolean isAutomaticStopCurrent(DischargeEvent event, double dischargeMagnitude,
            DischargeCalibrationConfig config) {
        double stopThreshold = config == null || config.getAutomaticStopCurrentA() == null
                ? 0.0
                : config.getAutomaticStopCurrentA();
        return Boolean.TRUE.equals(event.getAutomaticMode()) && dischargeMagnitude <= stopThreshold;
    }

    private boolean isManualChargeDetected(DischargeEvent event, Double current, DischargeCalibrationConfig config) {
        return !Boolean.TRUE.equals(event.getAutomaticMode())
                && DischargeServiceImpl.isChargeCurrent(current, config);
    }

    private double scaleDeltaSeconds(double realDeltaSeconds, DischargeEvent event) {
        double factor = event == null || event.getTimeScaleFactor() == null ? 1.0 : event.getTimeScaleFactor();
        return realDeltaSeconds * Math.max(0.000001, factor);
    }

    private int updateRisingVoltageStreak(Double previousAvgVoltage, Double avgVoltage, int currentStreak) {
        if (!isPositiveUsable(previousAvgVoltage) || !isPositiveUsable(avgVoltage)) {
            return 0;
        }
        return avgVoltage > previousAvgVoltage + 0.001 ? currentStreak + 1 : 0;
    }

    private int risingVoltageSampleLimit(DischargeCalibrationConfig config) {
        Integer limit = config == null ? null : config.getRisingVoltageSampleLimit();
        return limit == null || limit < 1 ? 5 : limit;
    }

    private void markChargeDetected(DischargeEvent event, String reason) {
        event.setStatus(DischargeServiceImpl.STATUS_CHARGE_DETECTED);
        event.setFailureReason(reason);
        event.setEndTime(LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        dischargeEventRepo.save(event);
    }

    private void finalizeStoppedEvent(DischargeEvent event, String strId, LocalDateTime previousSampleTime) {
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        DischargeEvent latest = dischargeEventRepo.findById(event.getId());
        if (latest != null) {
            event = latest;
        }

        RuntimeValues values = readRuntimeValues(strId);
        Double current = values.current;
        Double avgVoltage = values.avgVoltage;
        Double minVoltage = values.minVoltage;
        Double temperature = values.temperature;
        Double vcutoff = values.vcutoff;
        Double cnominal = values.cnominal;
        if (!isUsable(current) || !isPositiveUsable(avgVoltage) || !isPositiveUsable(minVoltage)
                || !isPositiveUsable(vcutoff) || !isPositiveUsable(cnominal)) {
            failEvent(event, "Required live channel values were invalid while finalizing manual stop.");
            return;
        }

        double realDeltaSeconds = previousSampleTime == null
                ? 0.0
                : java.time.Duration.between(previousSampleTime, now).toMillis() / 1000.0;
        double deltaSeconds = scaleDeltaSeconds(realDeltaSeconds, event);
        double usedAh = event.getUsedAh() == null ? 0.0 : event.getUsedAh();
        DischargeCalibrationConfig dischargeConfig = dischargeConfigRepo.find();
        double dischargeMagnitude = DischargeServiceImpl.dischargeMagnitude(current, dischargeConfig);
        usedAh = addUsedAh(usedAh, dischargeMagnitude, deltaSeconds, temperature);

        saveDischargeSample(event.getId(), strId, now, avgVoltage, current, deltaSeconds, usedAh, temperature);
        event.setUsedAh(usedAh);
        event.setCurrent(current);
        dischargeEventRepo.save(event);

        if (hasReachedVcutoff(minVoltage, vcutoff, usedAh)) {
            completeDischargeEvent(event, cnominal);
        }
        else {
            failEvent(event, "Discharge stopped before Vcutoff was reached.");
        }
    }

    private double addUsedAh(double usedAh, double dischargeMagnitude, double deltaSeconds, Double temperature) {
        if (deltaSeconds <= 0 || dischargeMagnitude <= 0) {
            return usedAh;
        }
        return usedAh + dischargeMagnitude * deltaSeconds * temperatureFactor(temperature) / 3600.0;
    }

    private double temperatureFactor(Double temperature) {
        return isUsable(temperature) ? TemperatureFactor.getFactor(temperature) : 1.0;
    }

    private int invalidSampleLimit(DischargeCalibrationConfig config) {
        Integer limit = config == null ? null : config.getInvalidSampleLimit();
        return limit == null || limit < 0 ? 5 : limit;
    }

    private boolean hasReachedVcutoff(Double minVoltage, Double vcutoff, double usedAh) {
        return isPositiveUsable(minVoltage) && isPositiveUsable(vcutoff) && minVoltage <= vcutoff && usedAh > 0;
    }

    private RuntimeValues readRuntimeValues(String strId) {
        RuntimeValues values = new RuntimeValues();
        values.current = readCurrentFromChannel(strId);
        values.avgVoltage = readNormalizedVoltageFromChannel(strId + "_average_vol");
        values.minVoltage = readNormalizedVoltageFromChannel(strId + "_min_voltage_value");
        values.temperature = readTemperatureFromChannel(strId + "_ambient_T");
        values.vcutoff = readDoubleFromChannel(strId + "_Vcutoff");
        values.cnominal = readDoubleFromChannel(strId + "_Cnominal");

        if (values.current == null) {
            values.current = entityRepoImpl.getCurrentValue(strId);
        }
        if (values.avgVoltage == null) {
            values.avgVoltage = entityRepoImpl.getAverageVoltageValue(strId);
        }
        if (values.minVoltage == null) {
            values.minVoltage = entityRepoImpl.getMinVoltageValue(strId);
        }
        if (values.temperature == null) {
            values.temperature = entityRepoImpl.getTemperatureValue(strId);
        }
        if (values.vcutoff == null) {
            values.vcutoff = entityRepoImpl.getVcutoffValue(strId);
        }
        if (values.cnominal == null) {
            values.cnominal = entityRepoImpl.getCnominalValue(strId);
        }
        return values;
    }

    private Double readCurrentFromChannel(String strId) {
        Double raw = readDoubleFromChannel(strId + "_total_I");
        return raw == null ? null : decodeCurrentAmps(raw);
    }

    private Double readNormalizedVoltageFromChannel(String channelId) {
        Double value = readDoubleFromChannel(channelId);
        return value == null ? null : normalizeVoltage(value);
    }

    private Double readTemperatureFromChannel(String channelId) {
        Double value = readDoubleFromChannel(channelId);
        if (value == null) {
            return null;
        }
        return Math.abs(value) > 100.0 ? value / 10.0 : value;
    }

    private Double readDoubleFromChannel(String channelId) {
        DataAccessService service = dataAccessService;
        if (service == null) {
            return null;
        }
        try {
            Channel channel = service.getChannel(channelId);
            if (channel == null) {
                return null;
            }
            Record record = channel.getLatestRecord();
            if (record == null || record.getValue() == null) {
                return null;
            }
            return record.getValue().asDouble();
        } catch (Exception e) {
            logger.warn("Could not read channel {} from DataAccessService: {}", channelId, e.toString());
            return null;
        }
    }

    private double normalizeVoltage(double value) {
        return Math.abs(value) > 10.0 ? value / 1000.0 : value;
    }

    private double decodeCurrentAmps(double rawValue) {
        int rawWord = ((int) rawValue) & 0xFFFF;
        double magnitudeAmps = (rawWord & 0x7FFF) / 10.0;
        return (rawWord & 0x8000) != 0 ? -magnitudeAmps : magnitudeAmps;
    }

    private static class RuntimeValues {
        Double current;
        Double avgVoltage;
        Double minVoltage;
        Double temperature;
        Double vcutoff;
        Double cnominal;

        boolean isValid() {
            return isUsable(current)
                    && isPositiveUsable(avgVoltage)
                    && isPositiveUsable(minVoltage)
                    && isPositiveUsable(vcutoff)
                    && isPositiveUsable(cnominal);
        }
    }

    private void completeDischargeEvent(DischargeEvent event, double cnominal) {
        DischargeEvent latest = dischargeEventRepo.findById(event.getId());
        if (latest != null) {
            event = latest;
        }
        double usedAh = event.getUsedAh() == null ? 0.0 : event.getUsedAh();
        boolean isBaseline = DischargeServiceImpl.TYPE_BASELINE.equals(event.getEventType());
        boolean useRatedCapacity = DischargeServiceImpl.BASELINE_SOURCE_NOMINAL.equals(event.getBaselineCapacitySource());
        DischargeEvent baseline = isBaseline ? event : useRatedCapacity ? null : dischargeEventRepo.findById(event.getBaselineEventId());
        if (!isBaseline && !useRatedCapacity && baseline == null) {
            failEvent(event, "Baseline event is missing.");
            return;
        }

        double eventNominalAh = positiveOr(event.getNominalCapacityAh(), cnominal);
        double baselineReferenceAh = isBaseline
                ? baselineReferenceForCompletedBaseline(event, usedAh, eventNominalAh)
                : useRatedCapacity
                        ? eventNominalAh
                        : positiveOr(baseline.getBaselineReferenceAh(), positiveOr(baseline.getBaselineUsedAh(), baseline.getUsedAh()));
        if (baselineReferenceAh <= 0) {
            failEvent(event, "Baseline used Ah is not available.");
            return;
        }

        double referenceAh = baselineReferenceAh;
        double vcutoffSocPct = clamp(100.0 - (usedAh / referenceAh * 100.0), 0.0, 100.0);
        double computedSoh = isBaseline ? 100.0 : clamp(usedAh / baselineReferenceAh * 100.0, 0.0, 100.0);

        event.setEndpointReached(true);
        event.setFailureReason(null);
        event.setEndTime(LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        event.setNominalCapacityAh(eventNominalAh);
        event.setBaselineReferenceAh(baselineReferenceAh);
        event.setBaselineUsedAh(baselineReferenceAh);
        event.setComputedSoh(computedSoh);
        event.setVcutoffSocPct(vcutoffSocPct);
        event.setStatus(DischargeServiceImpl.STATUS_SUCCESS);
        dischargeEventRepo.save(event);
        if (isBaseline && !dischargeEventRepo.hasSuccessfulSohCheckEvents(event.getStrId())) {
            dischargeEventRepo.activateBaseline(event.getStrId(), event.getId());
        }

        List<SocVoltageCurvePoint> points = buildCurvePoints(event, referenceAh);
        if (!points.isEmpty()) {
            boolean active = !socVoltageCurveRepo.hasAnyCurve(event.getStrId());
            socVoltageCurveRepo.insertCurve(event.getStrId(), event.getId(), points, active);
            socVoltageCurveRepo.enforceRetention(event.getStrId(), MAX_CURVES_PER_STRING);
        }
    }

    private double baselineReferenceForCompletedBaseline(DischargeEvent event, double usedAh, double nominalAh) {
        if (DischargeServiceImpl.BASELINE_SOURCE_NOMINAL.equals(event.getBaselineCapacitySource())) {
            return nominalAh > 0 ? nominalAh : usedAh;
        }
        return usedAh;
    }

    private List<SocVoltageCurvePoint> buildCurvePoints(DischargeEvent event, double referenceAh) {
        List<DischargeSample> samples = dischargeSampleRepo.findByEventId(event.getId());
        Map<Integer, Bucket> buckets = new TreeMap<>();
        for (DischargeSample sample : samples) {
            if (!isUsable(sample.getUsedAh()) || !isUsable(sample.getAvgVoltageV())) {
                continue;
            }
            double soc = clamp(100.0 - (sample.getUsedAh() / referenceAh * 100.0), 0.0, 100.0);
            int bucketKey = (int) Math.round(soc);
            Bucket bucket = buckets.computeIfAbsent(bucketKey, k -> new Bucket());
            bucket.voltageSum += sample.getAvgVoltageV();
            bucket.count++;
        }

        List<SocVoltageCurvePoint> points = new ArrayList<>();
        for (Map.Entry<Integer, Bucket> entry : buckets.entrySet()) {
            Bucket bucket = entry.getValue();
            if (bucket.count <= 0) {
                continue;
            }
            SocVoltageCurvePoint point = new SocVoltageCurvePoint();
            point.setStrId(event.getStrId());
            point.setSourceEventId(event.getId());
            point.setSocPct(entry.getKey().doubleValue());
            point.setVoltageV(bucket.voltageSum / bucket.count);
            point.setSampleCount(bucket.count);
            point.setActive(false);
            points.add(point);
        }
        return points;
    }

    private void failEvent(DischargeEvent event) {
        failEvent(event, null);
    }

    private void failEvent(DischargeEvent event, String reason) {
        event.setStatus(DischargeServiceImpl.STATUS_FAILED);
        event.setFailureReason(reason);
        event.setEndTime(LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        dischargeEventRepo.save(event);
    }

    private static boolean isUsable(Double value) {
        return value != null && !Double.isNaN(value) && !Double.isInfinite(value);
    }

    private static boolean isPositiveUsable(Double value) {
        return isUsable(value) && value > 0;
    }

    private static double safe(Double preferred, Double fallback) {
        return preferred == null ? (fallback == null ? 0.0 : fallback) : preferred;
    }

    private static double positiveOr(Double preferred, double fallback) {
        return preferred != null && preferred > 0 ? preferred : fallback;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static class Bucket {
        double voltageSum;
        int count;
    }

    private void stopThreadSuccess(SoHSchedule sohSchedule){
        sohSchedule.setState(DischargeState.SUCCESS);
        sohSchedule.setEndDatetime(LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        sohScheduleRepoImpl.save(sohSchedule);
        // Thread.currentThread().interrupt();
        // return CompletableFuture.completedFuture("Task completed successfully");
    }

    private void stopThreadFail(SoHSchedule sohSchedule){
        sohSchedule.setState(DischargeState.FAILED);
        sohSchedule.setEndDatetime(LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        sohScheduleRepoImpl.save(sohSchedule);
        // Thread.currentThread().interrupt();
        // return CompletableFuture.completedFuture("Task completed failed");
    }
}
