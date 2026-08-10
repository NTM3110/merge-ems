package io.openems.edge.bms.platform.strings;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import io.openems.edge.bms.platform.strings.StringModels.Definition;

public interface StringRepository {
	List<Definition> list() throws SQLException;
	Optional<Definition> findByIndex(int stringIndex) throws SQLException;
	Definition create(StringModels.CreateRequest request, int assignedIndex) throws SQLException;
	void delete(Definition definition) throws SQLException;
}
