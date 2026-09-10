package io.openems.edge.bms.contracts.strings;

import io.openems.edge.bms.controllers.strings.lifecycle.BmsStringLifecycle;
import io.openems.edge.bms.model.strings.BmsStringModels;

import java.util.List;

import io.openems.edge.bms.model.strings.BmsStringModels.Definition;

/**
 * Coordinates the authoritative string component lifecycle with required
 * business persistence supplied by another bundle.
 *
 * <p>The interface lives in core so API callers do not depend on a persistence
 * implementation. {@link BmsStringLifecycle} remains the only owner of TA, TC
 * and calculator configurations.</p>
 */
public interface BmsStringManager {

	Definition create(Definition request) throws Exception;

	Definition update(Definition request) throws Exception;

	List<Definition> list() throws Exception;

	Definition get(int stringIndex) throws Exception;

	void reconcile() throws Exception;

	void delete(int stringIndex) throws Exception;

	void reconcileCalculator(Definition definition) throws Exception;
}
