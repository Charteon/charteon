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

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import tech.charteon.model.EChartsOptionBuilder.Settings;

import static tech.charteon.model.EChartsOptionBuilder.addNumber;
import static tech.charteon.model.EChartsOptionBuilder.scaleSymbolSize;

/**
 * The xy family: scatter, effect scatter and custom series.
 */
final class XyOptions
{
	private XyOptions()
	{
	}

	static void buildXyOption(
		ObjectNode option, Settings settings, XyChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");
		ObjectNode grid = option.putObject("grid");
		grid.put("containLabel", true);
		option.putObject("xAxis").put("type", "value");
		option.putObject("yAxis").put("type", "value");

		// normalize bubble sizes into a readable pixel range
		double minSize = Double.MAX_VALUE;
		double maxSize = -Double.MAX_VALUE;
		boolean hasSizes = false;
		for (List<XyChartData.Point> points : data.getSeriesPoints().values())
		{
			for (XyChartData.Point point : points)
			{
				if (point.size() != null)
				{
					hasSizes = true;
					minSize = Math.min(minSize, point.size().doubleValue());
					maxSize = Math.max(maxSize, point.size().doubleValue());
				}
			}
		}

		ArrayNode seriesArray = option.putArray("series");
		for (Map.Entry<String, List<XyChartData.Point>> series : data.getSeriesPoints().entrySet())
		{
			ObjectNode seriesNode = seriesArray.addObject();
			seriesNode.put("name", series.getKey());
			seriesNode.put("type", settings.type().getEchartsSeriesType());
			if (settings.symbol() != null)
			{
				seriesNode.put("symbol", settings.symbol());
			}
			if (settings.showValues())
			{
				ObjectNode label = seriesNode.putObject("label");
				label.put("show", true);
				label.put("position", "top");
				// the y value; {@[1]} addresses the second value dimension
				label.put("formatter", "{@[1]}");
				label.put("color", settings.textColor());
			}

			ArrayNode dataArray = seriesNode.putArray("data");
			for (XyChartData.Point point : series.getValue())
			{
				ObjectNode itemNode = dataArray.addObject();
				ArrayNode value = itemNode.putArray("value");
				addNumber(value, point.x());
				addNumber(value, point.y());
				if (hasSizes && point.size() != null)
				{
					itemNode.put("symbolSize", scaleSymbolSize(
						point.size().doubleValue(), minSize, maxSize));
				}
				if (point.label() != null)
				{
					ObjectNode labelNode = itemNode.putObject("label");
					labelNode.put("show", true);
					labelNode.put("formatter", point.label());
				}
			}
		}
	}
}
