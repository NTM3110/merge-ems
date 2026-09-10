package io.openems.edge.bms.controllers.calibration;

import java.util.Map;
import java.util.Optional;

import org.osgi.service.component.annotations.Component;

import io.openems.edge.bms.contracts.reference.ActiveCalibrationEstimatorContextProvider;
import io.openems.edge.bms.model.calibration.ActiveCalibrationEstimatorContext;

/** Atomic in-memory bridge from the calibration worker to realtime calculators. */
@Component(name = "Bms.ActiveCalibrationEstimatorContextCache",
		service = { ActiveCalibrationEstimatorContextCache.class, ActiveCalibrationEstimatorContextProvider.class })
public class ActiveCalibrationEstimatorContextCache implements ActiveCalibrationEstimatorContextProvider {

	private volatile Map<String, ActiveCalibrationEstimatorContext> byStringKey = Map.of();

	@Override
	public Optional<ActiveCalibrationEstimatorContext> activeByStringKey(String stringKey) {
		return Optional.ofNullable(this.byStringKey.get(stringKey));
	}

	void publish(Map<String, ActiveCalibrationEstimatorContext> contexts) {
		this.byStringKey = Map.copyOf(contexts);
	}
}
