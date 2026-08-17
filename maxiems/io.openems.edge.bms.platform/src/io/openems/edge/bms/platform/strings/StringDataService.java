package io.openems.edge.bms.platform.strings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.edge.bms.platform.strings.StringModels.CellData;
import io.openems.edge.bms.platform.strings.StringModels.Definition;
import io.openems.edge.bms.platform.strings.StringModels.Detail;
import io.openems.edge.bms.platform.strings.StringModels.StringData;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;

/** Reads Huasu TA/TC channels and calculates a Svelte-ready string summary. */
@Component(service = StringDataService.class)
public class StringDataService {

	@Reference
	private ComponentManager componentManager;

	public Detail read(Definition definition) {
		var cells = new ArrayList<CellData>();
		Integer rawCurrent = null;
		Double ambient = null;
		Double tcSoc = null;
		Double tcSoh = null;
		try {
			var tc = this.componentManager.<OpenemsComponent>getComponent("bmsHuasuTc-str" + definition.stringKey());
			rawCurrent = integer(tc, "StringCurrent");
			ambient = scaled(tc, "AmbientTemperature", 10d);
			tcSoc = decimal(tc, "StringSoc");
			tcSoh = decimal(tc, "StringSoh");
		} catch (Exception ignored) { }

		for (var index = 1; index <= definition.cellCount(); index++) {
			try {
				var ta = this.componentManager.<OpenemsComponent>getComponent("bmsHuasuTa-str" + definition.stringKey() + "-cell" + index);
				var resistance = integer(ta, "BatteryInternalResistance");
				var ir = resistance == null || rawCurrent == null ? null : resistance * rawCurrent / 10_000_000d;
				cells.add(new CellData(index, scaled(ta, "BatteryVoltage", 1000d), scaled(ta, "BatteryTemperature", 10d), resistance,
						decimal(ta, "BatterySoc"), decimal(ta, "BatterySoh"), ir));
			} catch (Exception ignored) {
				cells.add(new CellData(index, null, null, null, null, null, null));
			}
		}

		var summary = calculate(cells, rawCurrent, ambient, tcSoc, tcSoh);
		var active = cells.stream().anyMatch(cell -> cell.voltage() != null);
		return new Detail(definition, summary, List.copyOf(cells), active, active ? "ACTIVE" : "Waiting for TA/TC channel values");
	}

	private static StringData calculate(List<CellData> cells, Integer rawCurrent, Double ambient, Double tcSoc, Double tcSoh) {
		var voltage = numbers(cells, CellData::voltage); var temperature = numbers(cells, CellData::temperature); var resistance = integers(cells, CellData::internalResistance);
		var soc = numbers(cells, CellData::soc); var soh = numbers(cells, CellData::soh);
		var maxV = cellMax(cells, CellData::voltage); var minV = cellMin(cells, CellData::voltage);
		var maxT = cellMax(cells, CellData::temperature); var minT = cellMin(cells, CellData::temperature);
		var maxR = cellMaxInt(cells, CellData::internalResistance); var minR = cellMinInt(cells, CellData::internalResistance);
		return new StringData(ambient, rawCurrent == null ? null : rawCurrent / 1000d, soc.isEmpty() ? tcSoc : average(soc), soh.isEmpty() ? tcSoh : average(soh),
				sum(voltage), average(voltage), average(temperature), averageInt(resistance), value(maxV, CellData::voltage), index(maxV), value(minV, CellData::voltage), index(minV),
				value(maxT, CellData::temperature), index(maxT), value(minT, CellData::temperature), index(minT), intValue(maxR), index(maxR), intValue(minR), index(minR));
	}

	private static Double decimal(OpenemsComponent component, String channel) { var value = value(component, channel); return value instanceof Number number ? number.doubleValue() : null; }
	private static Integer integer(OpenemsComponent component, String channel) { var value = value(component, channel); return value instanceof Number number ? number.intValue() : null; }
	private static Double scaled(OpenemsComponent component, String channel, double divisor) { var value = integer(component, channel); return value == null ? null : value / divisor; }
	private static Object value(OpenemsComponent component, String channel) { try { return component.channel(channel).value().get(); } catch (Exception e) { return null; } }
	private static List<Double> numbers(List<CellData> cells, java.util.function.Function<CellData, Double> mapper) { return cells.stream().map(mapper).filter(java.util.Objects::nonNull).toList(); }
	private static List<Integer> integers(List<CellData> cells, java.util.function.Function<CellData, Integer> mapper) { return cells.stream().map(mapper).filter(java.util.Objects::nonNull).toList(); }
	private static Double average(List<Double> values) { return values.isEmpty() ? null : values.stream().mapToDouble(Double::doubleValue).average().orElseThrow(); }
	private static Double averageInt(List<Integer> values) { return values.isEmpty() ? null : values.stream().mapToInt(Integer::intValue).average().orElseThrow(); }
	private static Double sum(List<Double> values) { return values.isEmpty() ? null : values.stream().mapToDouble(Double::doubleValue).sum(); }
	private static <T extends Comparable<T>> CellData cellMax(List<CellData> cells, java.util.function.Function<CellData, T> mapper) { return cells.stream().filter(cell -> mapper.apply(cell) != null).max(Comparator.comparing(mapper)).orElse(null); }
	private static <T extends Comparable<T>> CellData cellMin(List<CellData> cells, java.util.function.Function<CellData, T> mapper) { return cells.stream().filter(cell -> mapper.apply(cell) != null).min(Comparator.comparing(mapper)).orElse(null); }
	private static CellData cellMaxInt(List<CellData> cells, java.util.function.Function<CellData, Integer> mapper) { return cellMax(cells, mapper); }
	private static CellData cellMinInt(List<CellData> cells, java.util.function.Function<CellData, Integer> mapper) { return cellMin(cells, mapper); }
	private static Integer index(CellData cell) { return cell == null ? null : cell.cellId(); }
	private static Double value(CellData cell, java.util.function.Function<CellData, Double> mapper) { return cell == null ? null : mapper.apply(cell); }
	private static Integer intValue(CellData cell) { return cell == null ? null : cell.internalResistance(); }
}
