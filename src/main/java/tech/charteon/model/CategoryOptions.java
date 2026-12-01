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
import com.fasterxml.jackson.databind.node.TextNode;

import net.sf.jasperreports.engine.JRRuntimeException;

import tech.charteon.model.EChartsOptionBuilder.Settings;

import static tech.charteon.model.EChartsOptionBuilder.BAR_MAX_WIDTH;
import static tech.charteon.model.EChartsOptionBuilder.MAPPER;
import static tech.charteon.model.EChartsOptionBuilder.addDataItem;
import static tech.charteon.model.EChartsOptionBuilder.addNumber;
import static tech.charteon.model.EChartsOptionBuilder.addValueLabel;
import static tech.charteon.model.EChartsOptionBuilder.addVisualMap;
import static tech.charteon.model.EChartsOptionBuilder.firstSeries;
import static tech.charteon.model.EChartsOptionBuilder.putNumber;

/**
 * The category family: bar, line, pie, radar, gauge, funnel, heatmap, map,
 * parallel, theme river and pictorial bar.
 */
final class CategoryOptions
{
	private CategoryOptions()
	{
	}

	static void buildCategoryOption(
		ObjectNode option, Settings settings, CategoryChartData data)
	{
		switch (settings.type())
		{
			case BAR:
			case LINE:
				if (settings.polar())
				{
					buildPolarAxisOption(option, settings, data);
				}
				else
				{
					buildAxisOption(option, settings, data);
				}
				break;
			case PIE:
				buildPieOption(option, settings, data);
				break;
			case RADAR:
				buildRadarOption(option, settings, data);
				break;
			case GAUGE:
				buildGaugeOption(option, data);
				break;
			case FUNNEL:
				buildFunnelOption(option, settings, data);
				break;
			case HEATMAP:
				buildHeatmapOption(option, data);
				break;
			case MAP:
				buildMapOption(option, settings, data);
				break;
			case PARALLEL:
				buildParallelOption(option, data);
				break;
			case THEME_RIVER:
				buildThemeRiverOption(option, settings, data);
				break;
			case PICTORIAL_BAR:
				buildPictorialBarOption(option, settings, data);
				break;
			default:
				throw new JRRuntimeException(
					"Charteon: unsupported typed category chart type " + settings.type());
		}
	}

	private static void buildAxisOption(
		ObjectNode option, Settings settings, CategoryChartData data)
	{
		ObjectNode tooltip = option.putObject("tooltip");
		tooltip.put("trigger", "axis");
		ObjectNode grid = option.putObject("grid");
		grid.put("containLabel", true);

		ArrayNode categoriesNode = MAPPER.createArrayNode();
		data.getCategories().forEach(categoriesNode::add);

		boolean horizontal = settings.horizontal();
		String categoryAxisKey = horizontal ? "yAxis" : "xAxis";
		String valueAxisKey = horizontal ? "xAxis" : "yAxis";
		String valueAxisTitle = valueAxisKey.equals("yAxis") ? settings.yAxisTitle() : settings.xAxisTitle();
		String categoryAxisTitle = categoryAxisKey.equals("xAxis") ? settings.xAxisTitle() : settings.yAxisTitle();

		ObjectNode categoryAxis = option.putObject(categoryAxisKey);
		categoryAxis.put("type", "category");
		categoryAxis.set("data", categoriesNode);
		applyAxisTitle(categoryAxis, categoryAxisTitle, false);

		TextNode formatter = NumberFormatJs.numberFormatterJs(settings);
		if (data.hasSecondaryAxis())
		{
			// combo chart with a second value axis: bars on the primary, e.g. a
			// trend line on the secondary (opposite) side
			ArrayNode valueAxes = option.putArray(valueAxisKey);
			ObjectNode primary = valueAxes.addObject();
			primary.put("type", "value");
			applyAxisTitle(primary, valueAxisTitle, true);
			applyAxisFormatter(primary, formatter);
			ObjectNode secondary = valueAxes.addObject();
			secondary.put("type", "value");
			applyAxisTitle(secondary, settings.secondaryAxisTitle(), true);
			applyAxisFormatter(secondary, formatter);
		}
		else
		{
			ObjectNode valueAxis = option.putObject(valueAxisKey);
			valueAxis.put("type", "value");
			applyAxisTitle(valueAxis, valueAxisTitle, true);
			applyAxisFormatter(valueAxis, formatter);
		}
		if (formatter != null)
		{
			tooltip.set("valueFormatter", formatter);
		}

		String axisIndexKey = horizontal ? "xAxisIndex" : "yAxisIndex";

		ArrayNode seriesArray = option.putArray("series");
		for (Map.Entry<String, Map<String, Number>> series : data.getSeriesValues().entrySet())
		{
			CategoryChartData.SeriesStyle style = data.getStyle(series.getKey());
			ObjectNode seriesNode = seriesArray.addObject();
			seriesNode.put("name", series.getKey());
			// combo: a per-series type overrides the chart's base type
			seriesNode.put("type", style != null && style.type() != null
				? style.type()
				: settings.type().getEchartsSeriesType());
			if (style != null && style.secondaryAxis())
			{
				seriesNode.put(axisIndexKey, 1);
			}
			if (style != null && style.color() != null)
			{
				seriesNode.putObject("itemStyle").put("color", style.color());
			}
			if (settings.colorByCategory())
			{
				seriesNode.put("colorBy", "data");
			}
			applyLineBarVariants(seriesNode, settings);

			ArrayNode dataArray = seriesNode.putArray("data");
			for (String category : data.getCategories())
			{
				Number value = series.getValue().get(category);
				String label = data.getLabel(series.getKey(), category);
				addDataItem(dataArray, value, label);
			}
		}
	}

	private static void applyAxisTitle(ObjectNode axis, String title, boolean valueAxis)
	{
		if (title == null)
		{
			return;
		}
		axis.put("name", title);
		if (!valueAxis)
		{
			// center the category-axis title under the axis; the value-axis title
			// keeps its default end position so it does not overlap the labels
			axis.put("nameLocation", "middle");
			axis.put("nameGap", 28);
		}
	}

	private static void applyAxisFormatter(ObjectNode axis, TextNode formatter)
	{
		if (formatter != null)
		{
			axis.putObject("axisLabel").set("formatter", formatter);
		}
	}

	private static void buildPolarAxisOption(
		ObjectNode option, Settings settings, CategoryChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");
		option.putObject("polar");

		ArrayNode categoriesNode = MAPPER.createArrayNode();
		data.getCategories().forEach(categoriesNode::add);
		ObjectNode angleAxis = option.putObject("angleAxis");
		angleAxis.put("type", "category");
		angleAxis.set("data", categoriesNode);
		option.putObject("radiusAxis");

		ArrayNode seriesArray = option.putArray("series");
		for (Map.Entry<String, Map<String, Number>> series : data.getSeriesValues().entrySet())
		{
			ObjectNode seriesNode = seriesArray.addObject();
			seriesNode.put("name", series.getKey());
			seriesNode.put("type", settings.type().getEchartsSeriesType());
			seriesNode.put("coordinateSystem", "polar");
			applyLineBarVariants(seriesNode, settings);

			ArrayNode dataArray = seriesNode.putArray("data");
			for (String category : data.getCategories())
			{
				addNumber(dataArray, series.getValue().get(category));
			}
		}
	}

	private static void applyLineBarVariants(ObjectNode seriesNode, Settings settings)
	{
		if ("bar".equals(seriesNode.path("type").asText()))
		{
			// ECharts sizes a bar to its share of the category band, so a chart
			// with two categories in a wide report element drew 450px-wide bars.
			// A cap keeps the bar a bar instead of a colour field.
			seriesNode.put("barMaxWidth", BAR_MAX_WIDTH);
		}
		if (settings.showValues())
		{
			addValueLabel(seriesNode, settings);
		}
		if (settings.stacked())
		{
			seriesNode.put("stack", "total");
		}
		if (settings.filled())
		{
			seriesNode.putObject("areaStyle");
		}
		if (settings.smooth())
		{
			seriesNode.put("smooth", true);
		}
		if (settings.step() != null)
		{
			seriesNode.put("step", settings.step());
		}
	}

	private static void buildPieOption(
		ObjectNode option, Settings settings, CategoryChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");

		ArrayNode seriesArray = option.putArray("series");
		// a pie chart uses the first series of the dataset; the category
		// becomes the slice name
		Map.Entry<String, Map<String, Number>> firstSeries = firstSeries(data);
		ObjectNode seriesNode = seriesArray.addObject();
		if (firstSeries != null)
		{
			seriesNode.put("name", firstSeries.getKey());
		}
		seriesNode.put("type", "pie");
		// A slightly reduced outer radius leaves room for the outside labels and
		// their leader lines, so headings are not clipped at the canvas edge
		// (especially once the chart is scaled to a non-wide element).
		if (settings.innerRadius() != null)
		{
			ArrayNode radius = seriesNode.putArray("radius");
			radius.add(settings.innerRadius());
			radius.add("62%");
		}
		else
		{
			seriesNode.put("radius", "62%");
		}
		if (settings.roseType() != null)
		{
			seriesNode.put("roseType", settings.roseType());
		}
		// Always label the slices with their name (the category), and value too
		// when "show values" is on. Making this explicit — rather than relying on
		// the ECharts default — guarantees the heading appears at the leader line.
		ObjectNode label = seriesNode.putObject("label");
		label.put("show", true);
		String pieExpr = NumberFormatJs.numberFormatterExpr(settings);
		if (settings.showValues() && pieExpr != null)
		{
			// format the slice value with valueFormat, keeping "name: value"
			label.set("formatter",
				OptionText.code("function(p){return p.name+': '+(" + pieExpr + ")(p);}"));
		}
		else
		{
			label.put("formatter", settings.showValues() ? "{b}: {c}" : "{b}");
		}
		label.put("color", settings.textColor());
		seriesNode.putObject("labelLine").put("show", true);
		ArrayNode dataArray = seriesNode.putArray("data");
		if (firstSeries != null)
		{
			for (Map.Entry<String, Number> item : firstSeries.getValue().entrySet())
			{
				ObjectNode itemNode = dataArray.addObject();
				itemNode.put("name", item.getKey());
				putNumber(itemNode, "value", item.getValue());
			}
		}
	}

	private static void buildRadarOption(ObjectNode option, Settings settings, CategoryChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");

		double max = 0;
		for (Map<String, Number> values : data.getSeriesValues().values())
		{
			for (Number value : values.values())
			{
				if (value != null && value.doubleValue() > max)
				{
					max = value.doubleValue();
				}
			}
		}
		double indicatorMax = max > 0 ? max * 1.1 : 1;

		ObjectNode radar = option.putObject("radar");
		ArrayNode indicators = radar.putArray("indicator");
		for (String category : data.getCategories())
		{
			ObjectNode indicator = indicators.addObject();
			indicator.put("name", category);
			indicator.put("max", indicatorMax);
		}

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", "radar");
		if (settings.showValues())
		{
			ObjectNode label = seriesNode.putObject("label");
			label.put("show", true);
		}
		ArrayNode dataArray = seriesNode.putArray("data");
		for (Map.Entry<String, Map<String, Number>> series : data.getSeriesValues().entrySet())
		{
			ObjectNode itemNode = dataArray.addObject();
			itemNode.put("name", series.getKey());
			ArrayNode values = itemNode.putArray("value");
			for (String category : data.getCategories())
			{
				Number value = series.getValue().get(category);
				if (value == null)
				{
					values.addNull();
				}
				else
				{
					values.add(value.doubleValue());
				}
			}
		}
	}

	private static void buildGaugeOption(ObjectNode option, CategoryChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", "gauge");
		ObjectNode detail = seriesNode.putObject("detail");
		detail.put("valueAnimation", false);

		ArrayNode dataArray = seriesNode.putArray("data");
		Map.Entry<String, Map<String, Number>> firstSeries = firstSeries(data);
		if (firstSeries != null)
		{
			for (Map.Entry<String, Number> item : firstSeries.getValue().entrySet())
			{
				ObjectNode itemNode = dataArray.addObject();
				itemNode.put("name", item.getKey());
				putNumber(itemNode, "value", item.getValue());
			}
		}
	}

	private static void buildFunnelOption(ObjectNode option, Settings settings, CategoryChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", "funnel");
		if (settings.showValues())
		{
			ObjectNode label = seriesNode.putObject("label");
			label.put("show", true);
			label.put("formatter", "{b}: {c}");
		}
		Map.Entry<String, Map<String, Number>> firstSeries = firstSeries(data);
		if (firstSeries != null)
		{
			seriesNode.put("name", firstSeries.getKey());
		}
		ArrayNode dataArray = seriesNode.putArray("data");
		if (firstSeries != null)
		{
			for (Map.Entry<String, Number> item : firstSeries.getValue().entrySet())
			{
				ObjectNode itemNode = dataArray.addObject();
				itemNode.put("name", item.getKey());
				putNumber(itemNode, "value", item.getValue());
			}
		}
	}

	/**
	 * Cartesian heatmap: the categories form the x axis, the series names the
	 * y axis, each value one colored cell.
	 */
	private static void buildHeatmapOption(ObjectNode option, CategoryChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");
		ObjectNode grid = option.putObject("grid");
		grid.put("containLabel", true);

		List<String> categories = List.copyOf(data.getCategories());
		List<String> seriesNames = List.copyOf(data.getSeriesValues().keySet());

		ArrayNode categoriesNode = MAPPER.createArrayNode();
		categories.forEach(categoriesNode::add);
		ObjectNode xAxis = option.putObject("xAxis");
		xAxis.put("type", "category");
		xAxis.set("data", categoriesNode);

		ArrayNode seriesNamesNode = MAPPER.createArrayNode();
		seriesNames.forEach(seriesNamesNode::add);
		ObjectNode yAxis = option.putObject("yAxis");
		yAxis.put("type", "category");
		yAxis.set("data", seriesNamesNode);

		double min = Double.MAX_VALUE;
		double max = -Double.MAX_VALUE;

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", "heatmap");
		ObjectNode label = seriesNode.putObject("label");
		label.put("show", true);
		ArrayNode dataArray = seriesNode.putArray("data");
		for (int y = 0; y < seriesNames.size(); y++)
		{
			Map<String, Number> values = data.getSeriesValues().get(seriesNames.get(y));
			for (int x = 0; x < categories.size(); x++)
			{
				Number value = values.get(categories.get(x));
				if (value != null)
				{
					ArrayNode cell = dataArray.addArray();
					cell.add(x);
					cell.add(y);
					cell.add(value.doubleValue());
					min = Math.min(min, value.doubleValue());
					max = Math.max(max, value.doubleValue());
				}
			}
		}

		addVisualMap(option, min, max);
	}

	/**
	 * Choropleth map: the categories are region names of the registered geo
	 * map, the values drive the color scale.
	 */
	private static void buildMapOption(ObjectNode option, Settings settings, CategoryChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");

		double min = Double.MAX_VALUE;
		double max = -Double.MAX_VALUE;

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", "map");
		seriesNode.put("map", settings.mapName());
		if (settings.showValues())
		{
			ObjectNode label = seriesNode.putObject("label");
			label.put("show", true);
			label.put("formatter", "{c}");
		}
		Map.Entry<String, Map<String, Number>> firstSeries = firstSeries(data);
		if (firstSeries != null)
		{
			seriesNode.put("name", firstSeries.getKey());
		}
		ArrayNode dataArray = seriesNode.putArray("data");
		if (firstSeries != null)
		{
			for (Map.Entry<String, Number> item : firstSeries.getValue().entrySet())
			{
				ObjectNode itemNode = dataArray.addObject();
				itemNode.put("name", item.getKey());
				putNumber(itemNode, "value", item.getValue());
				if (item.getValue() != null)
				{
					min = Math.min(min, item.getValue().doubleValue());
					max = Math.max(max, item.getValue().doubleValue());
				}
			}
		}

		addVisualMap(option, min, max);
	}

	/**
	 * Parallel coordinates: the categories become the parallel axes, each
	 * series one line across them.
	 */
	private static void buildParallelOption(ObjectNode option, CategoryChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");

		List<String> categories = List.copyOf(data.getCategories());
		ArrayNode axes = option.putArray("parallelAxis");
		for (int dim = 0; dim < categories.size(); dim++)
		{
			ObjectNode axis = axes.addObject();
			axis.put("dim", dim);
			axis.put("name", categories.get(dim));
		}

		ArrayNode seriesArray = option.putArray("series");
		for (Map.Entry<String, Map<String, Number>> series : data.getSeriesValues().entrySet())
		{
			ObjectNode seriesNode = seriesArray.addObject();
			seriesNode.put("name", series.getKey());
			seriesNode.put("type", "parallel");
			ObjectNode lineStyle = seriesNode.putObject("lineStyle");
			lineStyle.put("width", 2);
			ArrayNode dataArray = seriesNode.putArray("data");
			ArrayNode lineValues = dataArray.addArray();
			for (String category : categories)
			{
				addNumber(lineValues, series.getValue().get(category));
			}
		}
	}

	/**
	 * Theme river: the categories are the x positions, each series one
	 * stream; the data triples are (x, value, series name). The themeRiver
	 * layout does not support a category axis, so the categories are mapped
	 * to numeric indices and shown through a revived label formatter.
	 */
	private static void buildThemeRiverOption(
		ObjectNode option, Settings settings, CategoryChartData data)
	{
		ObjectNode tooltip = option.putObject("tooltip");
		tooltip.put("trigger", "axis");

		List<String> categories = List.copyOf(data.getCategories());
		ArrayNode categoriesJson = MAPPER.createArrayNode();
		categories.forEach(categoriesJson::add);

		ObjectNode singleAxis = option.putObject("singleAxis");
		singleAxis.put("type", "value");
		singleAxis.put("min", 0);
		singleAxis.put("max", Math.max(categories.size() - 1, 1));
		singleAxis.put("interval", 1);
		singleAxis.put("bottom", 40);
		ObjectNode axisLabel = singleAxis.putObject("axisLabel");
		axisLabel.set("formatter", OptionText.code("function(v){var c=" + categoriesJson.toString()
			+ ";return c[Math.round(v)]||'';}"));

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", "themeRiver");
		ObjectNode label = seriesNode.putObject("label");
		label.put("color", settings.textColor());
		ArrayNode dataArray = seriesNode.putArray("data");
		for (Map.Entry<String, Map<String, Number>> series : data.getSeriesValues().entrySet())
		{
			for (int x = 0; x < categories.size(); x++)
			{
				Number value = series.getValue().get(categories.get(x));
				ArrayNode triple = dataArray.addArray();
				triple.add(x);
				triple.add(value == null ? 0 : value.doubleValue());
				triple.add(series.getKey());
			}
		}
	}

	private static void buildPictorialBarOption(
		ObjectNode option, Settings settings, CategoryChartData data)
	{
		option.putObject("tooltip").put("trigger", "axis");
		ObjectNode grid = option.putObject("grid");
		grid.put("containLabel", true);

		ArrayNode categoriesNode = MAPPER.createArrayNode();
		data.getCategories().forEach(categoriesNode::add);
		boolean horizontal = settings.horizontal();
		ObjectNode categoryAxis = option.putObject(horizontal ? "yAxis" : "xAxis");
		categoryAxis.put("type", "category");
		categoryAxis.set("data", categoriesNode);
		option.putObject(horizontal ? "xAxis" : "yAxis").put("type", "value");

		ArrayNode seriesArray = option.putArray("series");
		for (Map.Entry<String, Map<String, Number>> series : data.getSeriesValues().entrySet())
		{
			ObjectNode seriesNode = seriesArray.addObject();
			seriesNode.put("name", series.getKey());
			seriesNode.put("type", "pictorialBar");
			if (settings.showValues())
			{
				addValueLabel(seriesNode, settings);
			}
			seriesNode.put("symbol", settings.symbol() == null ? "circle" : settings.symbol());
			seriesNode.put("symbolRepeat", true);
			seriesNode.put("symbolClip", true);
			seriesNode.put("symbolMargin", 2);
			ArrayNode symbolSize = seriesNode.putArray("symbolSize");
			if (horizontal)
			{
				symbolSize.add(10);
				symbolSize.add("70%");
			}
			else
			{
				symbolSize.add("70%");
				symbolSize.add(10);
			}
			ArrayNode dataArray = seriesNode.putArray("data");
			for (String category : data.getCategories())
			{
				addNumber(dataArray, series.getValue().get(category));
			}
		}
	}
}
