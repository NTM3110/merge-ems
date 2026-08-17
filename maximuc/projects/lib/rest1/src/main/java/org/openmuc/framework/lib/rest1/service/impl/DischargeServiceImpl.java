package org.openmuc.framework.lib.rest1.service.impl;

import java.time.LocalDateTime;
import java.util.List;

import org.openmuc.framework.lib.rest1.domain.model.DischargeEvent;
import org.openmuc.framework.lib.rest1.domain.model.DischargeCalibrationConfig;
import org.openmuc.framework.lib.rest1.domain.model.DischargeSample;
import org.openmuc.framework.lib.rest1.domain.model.SocVoltageCurvePoint;
import org.openmuc.framework.lib.rest1.sql.DischargeCalibrationConfigRepoImpl;
import org.openmuc.framework.lib.rest1.sql.DischargeEventRepoImpl;
import org.openmuc.framework.lib.rest1.sql.DischargeSampleRepoImpl;
import org.openmuc.framework.lib.rest1.sql.EntityRepoImpl;
import org.openmuc.framework.lib.rest1.sql.SocVoltageCurveRepoImpl;
import org.openmuc.framework.dataaccess.Channel;
import org.openmuc.framework.dataaccess.DataAccessService;
import org.openmuc.framework.data.Record;

public class DischargeServiceImpl {
    public static final String TYPE_BASELINE = "BASELINE_CALIBRATION";
    public static final String TYPE_SOH_CHECK = "SOH_CHECK";
    public static final String BASELINE_SOURCE_MEASURED = "MEASURED_AH";
    public static final String BASELINE_SOURCE_BASELINE_EVENT = "BASELINE_EVENT";
    public static final String BASELINE_SOURCE_NOMINAL = "NOMINAL_CAPACITY";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_STOPPED = "STOPPED";
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_CHARGE_DETECTED = "CHARGE_DETECTED";

    private final DischargeEventRepoImpl eventRepo = new DischargeEventRepoImpl();
    private final DischargeCalibrationConfigRepoImpl configRepo = new DischargeCalibrationConfigRepoImpl();
    private final DischargeSampleRepoImpl sampleRepo = new DischargeSampleRepoImpl();
    private final SocVoltageCurveRepoImpl curveRepo = new SocVoltageCurveRepoImpl();
    private final EntityRepoImpl entityRepo = new EntityRepoImpl();
    private volatile DataAccessService dataAccessService;

    public void setDataAccessService(DataAccessService dataAccessService) {
        this.dataAccessService = dataAccessService;
    }

    public DischargeEvent createEvent(String strId, LocalDateTime startTime, Double current, Boolean startedFull,
            Boolean automaticMode, Double automaticStartCurrentA, String eventType, String baselineCapacitySource) {
        DischargeEvent active = eventRepo.findRunningOrPendingByStrId(strId);
        if (active != null) {
            throw new RuntimeException("There is already a pending or running discharge event for string: " + strId);
        }

        RuntimeValues runtimeValues = readRuntimeValues(strId);
        if (!runtimeValues.isValid()) {
            throw new RuntimeException("Cannot schedule discharge event because live channel values are not available: "
                    + runtimeValues.missingFields());
        }

        String normalizedType = normalizeEventType(eventType, null);
        String normalizedCapacitySource = TYPE_BASELINE.equals(normalizedType)
                ? BASELINE_SOURCE_NOMINAL
                : normalizeBaselineCapacitySource(baselineCapacitySource, true);
        DischargeEvent baseline = TYPE_SOH_CHECK.equals(normalizedType)
                && BASELINE_SOURCE_BASELINE_EVENT.equals(normalizedCapacitySource)
                        ? findReferenceBaseline(strId)
                        : null;
        if (TYPE_SOH_CHECK.equals(normalizedType) && BASELINE_SOURCE_BASELINE_EVENT.equals(normalizedCapacitySource)
                && baseline == null) {
            throw new RuntimeException("No successful baseline is available for string: " + strId);
        }

        DischargeEvent event = new DischargeEvent();
        event.setStrId(strId);
        event.setEventType(normalizedType);
        event.setBaselineEventId(baseline == null ? null : baseline.getId());
        event.setBaselineCapacitySource(normalizedCapacitySource);
        event.setNominalCapacityAh(resolveEventNominalCapacity(strId, baseline));
        event.setCurrent(current);
        event.setUsedAh(0.0);
        event.setEndpointReached(false);
        event.setStartedFull(startedFull == null || startedFull);
        event.setActiveBaseline(false);
        event.setAutomaticMode(Boolean.TRUE.equals(automaticMode));
        DischargeCalibrationConfig config = getConfig();
        event.setAutomaticStartCurrentA(automaticStartCurrentA == null ? config.getAutomaticStartCurrentA()
                : Math.abs(automaticStartCurrentA));
        event.setSampleIntervalSeconds(config.getSampleIntervalSeconds());
        event.setTimeScaleFactor(config.getTimeScaleFactor());
        event.setStatus(STATUS_PENDING);
        event.setStartTime(startTime);
        eventRepo.save(event);
        return event;
    }

    private DischargeEvent findReferenceBaseline(String strId) {
        DischargeEvent baseline = eventRepo.findActiveBaseline(strId);
        if (baseline != null) {
            return baseline;
        }
        baseline = eventRepo.findLatestBaseline(strId);
        if (baseline != null) {
            eventRepo.activateBaseline(strId, baseline.getId());
            return eventRepo.findById(baseline.getId());
        }
        return null;
    }

    private String normalizeEventType(String eventType, DischargeEvent activeBaseline) {
        if (TYPE_BASELINE.equals(eventType)) {
            return TYPE_BASELINE;
        }
        if (TYPE_SOH_CHECK.equals(eventType)) {
            return TYPE_SOH_CHECK;
        }
        return activeBaseline == null ? TYPE_BASELINE : TYPE_SOH_CHECK;
    }

    private String normalizeBaselineCapacitySource(String baselineCapacitySource, boolean sohCheck) {
        if (BASELINE_SOURCE_NOMINAL.equals(baselineCapacitySource)) {
            return BASELINE_SOURCE_NOMINAL;
        }
        if (sohCheck) {
            return BASELINE_SOURCE_BASELINE_EVENT;
        }
        return BASELINE_SOURCE_NOMINAL;
    }

    private Double resolveEventNominalCapacity(String strId, DischargeEvent baseline) {
        if (baseline != null && baseline.getNominalCapacityAh() != null && baseline.getNominalCapacityAh() > 0) {
            return baseline.getNominalCapacityAh();
        }
        Double nominal = entityRepo.getCnominalValue(strId);
        if (nominal != null && !Double.isNaN(nominal) && !Double.isInfinite(nominal) && nominal > 0) {
            return nominal;
        }
        return baseline == null ? null : baseline.getBaselineReferenceAh();
    }

    public void stopEvent(Long id) {
        DischargeEvent event = eventRepo.findById(id);
        if (event == null || !(STATUS_RUNNING.equals(event.getStatus()) || STATUS_PENDING.equals(event.getStatus()))) {
            throw new RuntimeException("No pending or running discharge event found with id: " + id);
        }
        if (STATUS_PENDING.equals(event.getStatus())) {
            event.setStatus(STATUS_FAILED);
            event.setFailureReason("Pending event was stopped by the user before the automatic start condition was reached.");
            event.setEndTime(LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
            eventRepo.save(event);
            return;
        }
        event.setStatus(STATUS_STOPPED);
        event.setEndTime(LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        eventRepo.save(event);
    }

    public boolean shouldStartEvent(DischargeEvent event) {
        if (event == null || !STATUS_PENDING.equals(event.getStatus())) {
            return false;
        }

        RuntimeValues runtimeValues = readRuntimeValues(event.getStrId());
        if (isUsable(runtimeValues.current)) {
            event.setCurrent(runtimeValues.current);
        }
        if (!runtimeValues.isValid()) {
            event.setFailureReason("Waiting to start: live channel values are not valid yet ("
                    + runtimeValues.missingFields() + ").");
            eventRepo.save(event);
            return false;
        }

        if (!Boolean.TRUE.equals(event.getAutomaticMode())) {
            event.setFailureReason(null);
            eventRepo.save(event);
            return true;
        }

        DischargeCalibrationConfig config = getConfig();
        Double threshold = event.getAutomaticStartCurrentA();
        double startThreshold = threshold == null ? config.getAutomaticStartCurrentA() : threshold;
        double dischargeMagnitude = dischargeMagnitude(runtimeValues.current, config);
        boolean startCurrentReached = dischargeMagnitude >= startThreshold;
        event.setFailureReason(startCurrentReached
                ? null
                : String.format("Waiting to start: discharge current must reach at least %.2f A. Current is %.2f A.",
                        startThreshold, runtimeValues.current));
        eventRepo.save(event);
        return startCurrentReached;
    }

    private Double getCurrentValue(String strId) {
        Double raw = readDoubleFromChannel(strId + "_total_I");
        return raw == null ? entityRepo.getCurrentValue(strId) : decodeCurrentAmps(raw);
    }

    private RuntimeValues readRuntimeValues(String strId) {
        RuntimeValues values = new RuntimeValues();
        values.current = getCurrentValue(strId);
        values.avgVoltage = readNormalizedVoltageFromChannel(strId + "_average_vol");
        values.minVoltage = readNormalizedVoltageFromChannel(strId + "_min_voltage_value");
        values.vcutoff = readDoubleFromChannel(strId + "_Vcutoff");
        values.cnominal = readDoubleFromChannel(strId + "_Cnominal");

        if (values.avgVoltage == null) {
            values.avgVoltage = entityRepo.getAverageVoltageValue(strId);
        }
        if (values.minVoltage == null) {
            values.minVoltage = entityRepo.getMinVoltageValue(strId);
        }
        if (values.vcutoff == null) {
            values.vcutoff = entityRepo.getVcutoffValue(strId);
        }
        if (values.cnominal == null) {
            values.cnominal = entityRepo.getCnominalValue(strId);
        }
        return values;
    }

    private Double readNormalizedVoltageFromChannel(String channelId) {
        Double value = readDoubleFromChannel(channelId);
        return value == null ? null : normalizeVoltage(value);
    }

    private double normalizeVoltage(double value) {
        return Math.abs(value) > 10.0 ? value / 1000.0 : value;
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
            return null;
        }
    }

    private double decodeCurrentAmps(double rawValue) {
        int rawWord = ((int) rawValue) & 0xFFFF;
        double magnitudeAmps = (rawWord & 0x7FFF) / 10.0;
        return (rawWord & 0x8000) != 0 ? -magnitudeAmps : magnitudeAmps;
    }

    public DischargeCalibrationConfig getConfig() {
        return configRepo.find();
    }

    public DischargeCalibrationConfig saveConfig(String dischargeCurrentDirection, Boolean automaticMode,
            Double automaticStartCurrentA, Double automaticStopCurrentA, Integer sampleIntervalSeconds,
            Double timeScaleFactor, Integer invalidSampleLimit, Integer risingVoltageSampleLimit) {
        DischargeCalibrationConfig config = new DischargeCalibrationConfig();
        config.setDischargeCurrentDirection(dischargeCurrentDirection);
        config.setAutomaticMode(automaticMode);
        config.setAutomaticStartCurrentA(automaticStartCurrentA);
        config.setAutomaticStopCurrentA(automaticStopCurrentA);
        config.setSampleIntervalSeconds(sampleIntervalSeconds);
        config.setTimeScaleFactor(timeScaleFactor);
        config.setInvalidSampleLimit(invalidSampleLimit);
        config.setRisingVoltageSampleLimit(risingVoltageSampleLimit);
        configRepo.save(config);
        return configRepo.find();
    }

    public static double dischargeMagnitude(Double rawCurrent, DischargeCalibrationConfig config) {
        if (rawCurrent == null || config == null) {
            return 0.0;
        }
        double multiplier = DischargeCalibrationConfig.DIRECTION_POSITIVE.equals(config.getDischargeCurrentDirection())
                ? 1.0
                : -1.0;
        return rawCurrent * multiplier;
    }

    public static boolean isChargeCurrent(Double rawCurrent, DischargeCalibrationConfig config) {
        return dischargeMagnitude(rawCurrent, config) < 0;
    }

    public void startEvent(DischargeEvent event) {
        if (event == null || !STATUS_PENDING.equals(event.getStatus())) {
            return;
        }
        event.setStatus(STATUS_RUNNING);
        event.setFailureReason(null);
        event.setUsedAh(event.getUsedAh() == null ? 0.0 : event.getUsedAh());
        eventRepo.save(event);
    }

    public List<DischargeEvent> getEvents() {
        return eventRepo.findAll();
    }

    public void deleteEvent(Long id) {
        DischargeEvent event = eventRepo.findById(id);
        if (event == null) {
            throw new RuntimeException("Discharge event not found with id: " + id);
        }
        if (STATUS_PENDING.equals(event.getStatus()) || STATUS_RUNNING.equals(event.getStatus())) {
            throw new RuntimeException("Stop the pending or running discharge event before deleting it.");
        }
        if (eventRepo.hasDependentEvents(id)) {
            throw new RuntimeException("This event is referenced by another discharge event and cannot be deleted.");
        }
        eventRepo.deleteById(id);
    }

    public List<DischargeEvent> findPendingBefore(LocalDateTime now) {
        return eventRepo.findPendingBefore(now);
    }

    public DischargeEvent findEvent(Long id) {
        return eventRepo.findById(id);
    }

    public List<DischargeSample> getSamples(Long eventId) {
        return sampleRepo.findByEventId(eventId);
    }

    public List<SocVoltageCurvePoint> getCurve(String strId) {
        return curveRepo.findByStrId(strId);
    }

    public List<SocVoltageCurvePoint> getActiveCurve(String strId) {
        return curveRepo.findActiveByStrId(strId);
    }

    public void promoteCurve(String strId, Long sourceEventId) {
        curveRepo.promote(strId, sourceEventId);
    }

    public void activateBaseline(String strId, Long eventId) {
        eventRepo.activateBaseline(strId, eventId);
    }

    private static boolean isUsable(Double value) {
        return value != null && !Double.isNaN(value) && !Double.isInfinite(value);
    }

    private static boolean isPositiveUsable(Double value) {
        return isUsable(value) && value > 0;
    }

    private static class RuntimeValues {
        Double current;
        Double avgVoltage;
        Double minVoltage;
        Double vcutoff;
        Double cnominal;

        boolean isValid() {
            return isUsable(current)
                    && isPositiveUsable(avgVoltage)
                    && isPositiveUsable(minVoltage)
                    && isPositiveUsable(vcutoff)
                    && isPositiveUsable(cnominal);
        }

        String missingFields() {
            StringBuilder sb = new StringBuilder();
            appendMissing(sb, "current", isUsable(current));
            appendMissing(sb, "average voltage", isPositiveUsable(avgVoltage));
            appendMissing(sb, "minimum voltage", isPositiveUsable(minVoltage));
            appendMissing(sb, "Vcutoff", isPositiveUsable(vcutoff));
            appendMissing(sb, "nominal capacity", isPositiveUsable(cnominal));
            return sb.length() == 0 ? "none" : sb.toString();
        }

        private static void appendMissing(StringBuilder sb, String label, boolean ok) {
            if (ok) {
                return;
            }
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(label);
        }
    }
}
