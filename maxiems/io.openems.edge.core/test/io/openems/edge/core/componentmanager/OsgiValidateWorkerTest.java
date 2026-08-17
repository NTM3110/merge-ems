package io.openems.edge.core.componentmanager;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

import io.openems.edge.core.componentmanager.OsgiValidateWorker.RestartCandidate;

public class OsgiValidateWorkerTest {

	private static final String COMPONENT_ID = "component0";

	@Test
	public void rapidRepeatedObservationsDoNotBecomeEligible() {
		Map<String, RestartCandidate> candidates = new HashMap<>();

		for (var i = 0; i < 10; i++) {
			OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), i);
		}

		assertFalse(candidates.get(COMPONENT_ID).isEligible(9));
	}

	@Test
	public void countAndElapsedGraceAreBothRequired() {
		Map<String, RestartCandidate> candidates = new HashMap<>();
		final var grace = OsgiValidateWorker.RESTART_COMPONENTS_GRACE_NANOS;

		OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), 0);
		OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), 1);
		OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), 2);
		assertFalse(candidates.get(COMPONENT_ID).isEligible(grace));

		OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), 3);
		assertFalse(candidates.get(COMPONENT_ID).isEligible(grace - 1));
		assertTrue(candidates.get(COMPONENT_ID).isEligible(grace));
	}

	@Test
	public void fifteenSecondsDoesNotExpireTheActivationGrace() {
		Map<String, RestartCandidate> candidates = new HashMap<>();

		for (var i = 0; i < 10; i++) {
			OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), i);
		}

		assertFalse(candidates.get(COMPONENT_ID).isEligible(TimeUnit.SECONDS.toNanos(15)));
	}

	@Test
	public void elapsedCheckHandlesNanoTimeWraparound() {
		Map<String, RestartCandidate> candidates = new HashMap<>();
		final var grace = OsgiValidateWorker.RESTART_COMPONENTS_GRACE_NANOS;
		final var firstObservedAt = Long.MAX_VALUE - grace / 2;

		for (var i = 0; i <= 3; i++) {
			OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), firstObservedAt + i);
		}

		assertFalse(candidates.get(COMPONENT_ID).isEligible(firstObservedAt + grace - 1));
		assertTrue(candidates.get(COMPONENT_ID).isEligible(firstObservedAt + grace));
	}

	@Test
	public void disappearingCandidateLosesItsPreviousObservationsAndGrace() {
		Map<String, RestartCandidate> candidates = new HashMap<>();
		final var grace = OsgiValidateWorker.RESTART_COMPONENTS_GRACE_NANOS;

		OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), 0);
		var firstCandidate = candidates.get(COMPONENT_ID);
		OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), 1);
		OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(), 2);
		OsgiValidateWorker.updateRestartCandidates(candidates, Set.of(COMPONENT_ID), grace);

		var replacementCandidate = candidates.get(COMPONENT_ID);
		assertNotSame(firstCandidate, replacementCandidate);
		assertFalse(replacementCandidate.isEligible(grace));
	}
}
