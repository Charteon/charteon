/*
 * Charteon - Modern, interactive charts for JasperReports, powered by Apache ECharts.
 * Copyright (C) 2026 The Charteon Authors.
 *
 * Charteon is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Charteon is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Charteon. If not, see <https://www.gnu.org/licenses/>.
 */
package tech.charteon.model;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import tech.charteon.model.EChartsOptionBuilder.Settings;

import static tech.charteon.model.EChartsOptionBuilder.MAPPER;
import static tech.charteon.model.EChartsOptionBuilder.addNumber;

/**
 * The statistics family: boxplot and candlestick.
 */
final class StatisticsOptions
{
	private StatisticsOptions()
	{
	}

	static void buildBoxplotOption(
		ObjectNode option, Settings settings, BoxplotChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");
		ObjectNode grid = option.putObject("grid");
		grid.put("containLabel", true);

		ArrayNode categoriesNode = MAPPER.createArrayNode();
		data.getBoxes().forEach(box -> categoriesNode.add(box.category()));
		boolean horizontal = settings.horizontal();
		ObjectNode categoryAxis = option.putObject(horizontal ? "yAxis" : "xAxis");
		categoryAxis.put("type", "category");
		categoryAxis.set("data", categoriesNode);
		ObjectNode valueAxis = option.putObject(horizontal ? "xAxis" : "yAxis");
		valueAxis.put("type", "value");
		valueAxis.put("scale", true);

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", "boxplot");
		ArrayNode dataArray = seriesNode.putArray("data");
		for (BoxplotChartData.Box box : data.getBoxes())
		{
			ArrayNode values = dataArray.addArray();
			addNumber(values, box.min());
			addNumber(values, box.q1());
			addNumber(values, box.median());
			addNumber(values, box.q3());
			addNumber(values, box.max());
		}
	}

	static void buildCandlestickOption(
		ObjectNode option, CandlestickChartData data)
	{
		option.putObject("tooltip").put("trigger", "axis");
		ObjectNode grid = option.putObject("grid");
		grid.put("containLabel", true);

		ArrayNode categoriesNode = MAPPER.createArrayNode();
		data.getCandles().forEach(candle -> categoriesNode.add(candle.category()));
		ObjectNode categoryAxis = option.putObject("xAxis");
		categoryAxis.put("type", "category");
		categoryAxis.set("data", categoriesNode);
		ObjectNode valueAxis = option.putObject("yAxis");
		valueAxis.put("type", "value");
		valueAxis.put("scale", true);

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", "candlestick");
		ArrayNode dataArray = seriesNode.putArray("data");
		for (CandlestickChartData.Candle candle : data.getCandles())
		{
			// ECharts candlestick order: [open, close, lowest, highest]
			ArrayNode values = dataArray.addArray();
			addNumber(values, candle.open());
			addNumber(values, candle.close());
			addNumber(values, candle.low());
			addNumber(values, candle.high());
		}
	}
}
