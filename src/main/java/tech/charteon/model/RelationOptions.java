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

import java.util.Map;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import net.sf.jasperreports.engine.JRRuntimeException;

import tech.charteon.model.EChartsOptionBuilder.Settings;

import static tech.charteon.model.EChartsOptionBuilder.addNumber;
import static tech.charteon.model.EChartsOptionBuilder.putNumber;
import static tech.charteon.model.EChartsOptionBuilder.scaleSymbolSize;

/**
 * The relation family: graph, sankey, chord-like and lines charts.
 */
final class RelationOptions
{
	private RelationOptions()
	{
	}

	static void buildRelationOption(
		ObjectNode option, Settings settings, RelationChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", settings.type().getEchartsSeriesType());

		switch (settings.type())
		{
			case SANKEY:
			{
				ArrayNode nodes = seriesNode.putArray("data");
				for (String name : data.getNodeWeights().keySet())
				{
					nodes.addObject().put("name", name);
				}
				ArrayNode links = seriesNode.putArray("links");
				for (RelationChartData.Edge edge : data.getEdges())
				{
					ObjectNode link = links.addObject();
					link.put("source", edge.source());
					link.put("target", edge.target());
					putNumber(link, "value", edge.value() == null ? 0 : edge.value());
				}
				ObjectNode lineStyle = seriesNode.putObject("lineStyle");
				lineStyle.put("color", "gradient");
				lineStyle.put("curveness", 0.5);
				ObjectNode emphasis = seriesNode.putObject("emphasis");
				emphasis.put("focus", "adjacency");
				// SSR output inherits white as the text color; node labels sit
				// on pale flows and vanish without an explicit dark color
				ObjectNode label = seriesNode.putObject("label");
				label.put("color", settings.textColor());
				if (settings.showValues())
				{
					label.put("show", true);
					label.put("formatter", "{b}: {c}");
				}
				break;
			}
			case GRAPH:
			{
				// circular is the default layout: deterministic, so PDF (SSR)
				// and HTML render identically; force is available but needs
				// animation frames to settle, which server-side rendering
				// does not run (documented in architecture.md)
				seriesNode.put("layout", settings.graphLayout());
				Map<String, Double> nodeWeights = data.getNodeWeights();
				double minWeight = Double.MAX_VALUE;
				double maxWeight = -Double.MAX_VALUE;
				for (Double weight : nodeWeights.values())
				{
					minWeight = Math.min(minWeight, weight);
					maxWeight = Math.max(maxWeight, weight);
				}
				ArrayNode nodes = seriesNode.putArray("data");
				for (Map.Entry<String, Double> node : nodeWeights.entrySet())
				{
					ObjectNode nodeJson = nodes.addObject();
					nodeJson.put("name", node.getKey());
					nodeJson.put("value", node.getValue());
					nodeJson.put("symbolSize",
						scaleSymbolSize(node.getValue(), minWeight, maxWeight));
				}
				ArrayNode links = seriesNode.putArray("links");
				for (RelationChartData.Edge edge : data.getEdges())
				{
					ObjectNode link = links.addObject();
					link.put("source", edge.source());
					link.put("target", edge.target());
					if (edge.value() != null)
					{
						putNumber(link, "value", edge.value());
					}
				}
				ObjectNode label = seriesNode.putObject("label");
				label.put("show", true);
				if (settings.showValues())
				{
					label.put("formatter", "{b}: {c}");
				}
				if ("force".equals(settings.graphLayout()))
				{
					ObjectNode force = seriesNode.putObject("force");
					force.put("layoutAnimation", false);
					force.put("repulsion", 100);
				}
				if ("circular".equals(settings.graphLayout()))
				{
					ObjectNode circular = seriesNode.putObject("circular");
					circular.put("rotateLabel", true);
				}
				break;
			}
			case LINES:
			{
				seriesNode.put("coordinateSystem", "cartesian2d");
				seriesNode.put("polyline", false);
				ObjectNode lineStyle = seriesNode.putObject("lineStyle");
				lineStyle.put("width", 2);
				lineStyle.put("curveness", 0.2);
				if (settings.showValues())
				{
					ObjectNode label = seriesNode.putObject("label");
					label.put("show", true);
					label.put("position", "end");
					label.put("formatter", "{c}");
				}
				double minX = Double.MAX_VALUE;
				double maxX = -Double.MAX_VALUE;
				double minY = Double.MAX_VALUE;
				double maxY = -Double.MAX_VALUE;
				ArrayNode dataArray = seriesNode.putArray("data");
				for (RelationChartData.Edge edge : data.getEdges())
				{
					ObjectNode item = dataArray.addObject();
					item.put("name", edge.source() + " > " + edge.target());
					ArrayNode coords = item.putArray("coords");
					ArrayNode from = coords.addArray();
					addNumber(from, edge.sourceX());
					addNumber(from, edge.sourceY());
					ArrayNode to = coords.addArray();
					addNumber(to, edge.targetX());
					addNumber(to, edge.targetY());
					if (edge.value() != null)
					{
						putNumber(item, "value", edge.value());
					}
					for (Number x : new Number[] {edge.sourceX(), edge.targetX()})
					{
						if (x != null)
						{
							minX = Math.min(minX, x.doubleValue());
							maxX = Math.max(maxX, x.doubleValue());
						}
					}
					for (Number y : new Number[] {edge.sourceY(), edge.targetY()})
					{
						if (y != null)
						{
							minY = Math.min(minY, y.doubleValue());
							maxY = Math.max(maxY, y.doubleValue());
						}
					}
				}
				// a lines series does not size the axes by itself
				ObjectNode xAxis = option.putObject("xAxis");
				xAxis.put("type", "value");
				ObjectNode yAxis = option.putObject("yAxis");
				yAxis.put("type", "value");
				if (minX <= maxX)
				{
					double padX = (maxX - minX) * 0.1 + 1;
					double padY = (maxY - minY) * 0.1 + 1;
					xAxis.put("min", Math.floor(minX - padX));
					xAxis.put("max", Math.ceil(maxX + padX));
					yAxis.put("min", Math.floor(minY - padY));
					yAxis.put("max", Math.ceil(maxY + padY));
				}
				break;
			}
			default:
				throw new JRRuntimeException(
					"Charteon: unsupported relation chart type " + settings.type());
		}
	}
}
