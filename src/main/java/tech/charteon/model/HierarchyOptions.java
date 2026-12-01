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

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import net.sf.jasperreports.engine.JRRuntimeException;

import tech.charteon.model.EChartsOptionBuilder.Settings;

import static tech.charteon.model.EChartsOptionBuilder.MAPPER;
import static tech.charteon.model.EChartsOptionBuilder.putNumber;

/**
 * The hierarchy family: tree, treemap and sunburst.
 */
final class HierarchyOptions
{
	private HierarchyOptions()
	{
	}

	static void buildHierarchyOption(
		ObjectNode option, Settings settings, HierarchyChartData data)
	{
		option.putObject("tooltip").put("trigger", "item");

		List<HierarchyChartData.TreeNode> forest = data.buildForest();

		ArrayNode seriesArray = option.putArray("series");
		ObjectNode seriesNode = seriesArray.addObject();
		seriesNode.put("type", settings.type().getEchartsSeriesType());

		switch (settings.type())
		{
			case TREE:
			{
				// a tree series needs a single root; wrap forests
				ArrayNode dataArray = seriesNode.putArray("data");
				if (forest.size() == 1)
				{
					dataArray.add(toTreeNode(forest.get(0)));
				}
				else if (!forest.isEmpty())
				{
					ObjectNode root = dataArray.addObject();
					root.put("name", "");
					ArrayNode children = root.putArray("children");
					forest.forEach(node -> children.add(toTreeNode(node)));
				}
				seriesNode.put("symbolSize", 8);
				ObjectNode label = seriesNode.putObject("label");
				label.put("position", "left");
				label.put("verticalAlign", "middle");
				label.put("color", settings.textColor());
				ObjectNode leaves = seriesNode.putObject("leaves");
				ObjectNode leavesLabel = leaves.putObject("label");
				leavesLabel.put("position", "right");
				leavesLabel.put("verticalAlign", "middle");
				leavesLabel.put("color", settings.textColor());
				break;
			}
			case TREEMAP:
			{
				ArrayNode dataArray = seriesNode.putArray("data");
				forest.forEach(node -> dataArray.add(toTreeNode(node)));
				// keep the treemap static and fully visible in paged output
				seriesNode.put("roam", false);
				seriesNode.put("nodeClick", false);
				ObjectNode breadcrumb = seriesNode.putObject("breadcrumb");
				breadcrumb.put("show", false);
				if (settings.showValues())
				{
					ObjectNode label = seriesNode.putObject("label");
					label.put("formatter", "{b}: {c}");
				}
				break;
			}
			case SUNBURST:
			{
				ArrayNode dataArray = seriesNode.putArray("data");
				forest.forEach(node -> dataArray.add(toTreeNode(node)));
				seriesNode.put("radius", "90%");
				if (settings.showValues())
				{
					ObjectNode label = seriesNode.putObject("label");
					label.put("formatter", "{b}: {c}");
				}
				break;
			}
			default:
				throw new JRRuntimeException(
					"Charteon: unsupported hierarchy chart type " + settings.type());
		}
	}

	private static ObjectNode toTreeNode(HierarchyChartData.TreeNode node)
	{
		ObjectNode nodeJson = MAPPER.createObjectNode();
		nodeJson.put("name", node.name());
		if (node.value() != null)
		{
			putNumber(nodeJson, "value", node.value());
		}
		if (!node.children().isEmpty())
		{
			ArrayNode children = nodeJson.putArray("children");
			node.children().forEach(child -> children.add(toTreeNode(child)));
		}
		return nodeJson;
	}
}
