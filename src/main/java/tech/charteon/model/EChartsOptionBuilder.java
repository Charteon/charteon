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

import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import net.sf.jasperreports.engine.JRRuntimeException;

import tech.charteon.component.ChartComponent;
import tech.charteon.component.ChartTypeEnum;

/**
 * Builds the Apache ECharts option object (as a JSON string) from the
 * evaluated dataset data. The generated option follows the public ECharts
 * option API exclusively.
 *
 * <p>
 * Presentation variants (stacked, horizontal, area fill, smooth/step,
 * doughnut/rose, polar) are read from the component properties; the pre-v2
 * variant type aliases are normalized to base type + implied property first.
 *
 * <p>
 * If a raw option (from {@code optionExpression}) is present, it is
 * deep-merged over the generated option; values from the raw option win,
 * arrays are replaced as a whole.
 */
public final class EChartsOptionBuilder
{
	private static final Log log = LogFactory.getLog(EChartsOptionBuilder.class);

	static final ObjectMapper MAPPER = new ObjectMapper();

	/**
	 * The label colour used where server-side rendering would otherwise inherit
	 * white. Overridable per chart via the {@code textColor} attribute; the
	 * literal used to be repeated at every one of those sites.
	 */
	private static final String DEFAULT_TEXT_COLOR = "#333";

	/**
	 * The default categorical palette, used when the report sets neither
	 * {@code colors} nor a {@code theme}.
	 *
	 * <p>
	 * The ECharts stock palette is tuned for screens on a white page and does
	 * not survive the trip a report makes: five of its nine hues stay below a
	 * 3:1 contrast ratio against the paper, its yellow/green pair is barely
	 * separable even with full colour vision, and its orange/green pair
	 * collapses under the most common form of colour blindness. Reports get
	 * printed, photocopied and archived in greyscale, so the default is a
	 * palette whose slots keep a lightness spread and stay distinguishable
	 * under simulated protanopia/deuteranopia/tritanopia.
	 *
	 * <p>
	 * Hues are assigned to series in this fixed order and never re-generated:
	 * a chart with more series than slots cycles, which is why more than eight
	 * series should be grouped instead (see the chart reference).
	 */
	/**
	 * Cap on a single bar's thickness, in pixels. Without it a chart with few
	 * categories in a wide element renders bars several hundred pixels wide.
	 */
	static final int BAR_MAX_WIDTH = 72;

	/** Vertical room the bottom legend strip occupies, in pixels. */
	private static final int LEGEND_STRIP_HEIGHT = 26;

	/**
	 * The default sequential ramp for magnitude scales (heatmap, map), light to
	 * dark in a single hue anchored on palette slot 1.
	 *
	 * <p>
	 * The ECharts default ramp starts at {@code #d4dcf7}, which is 1.37:1
	 * against white paper - the bottom third of the scale is invisible once the
	 * report is printed. It is also a different blue from the categorical slot,
	 * so a report showing a bar chart next to a heatmap showed two blues. This
	 * ramp starts at 2.11:1 and ends at 8.10:1, and its lightness decreases
	 * monotonically, which is what makes a sequential scale readable.
	 */
	private static final String[] SEQUENTIAL_RAMP = {
		"#86b6ef",
		"#2a78d6",
		"#184f95",
	};

	private static final String[] DEFAULT_PALETTE = {
		"#2a78d6", // blue
		"#eb6834", // orange
		"#1baf7a", // aqua
		"#eda100", // yellow
		"#e87ba4", // magenta
		"#008300", // green
		"#4a3aa7", // violet
		"#e34948", // red
	};

	/**
	 * The effective, alias-normalized chart settings.
	 */
	record Settings(
		ChartTypeEnum type,
		boolean showValues,
		boolean stacked,
		boolean horizontal,
		boolean filled,
		boolean smooth,
		String step,
		String innerRadius,
		String roseType,
		boolean polar,
		String symbol,
		String mapName,
		String graphLayout,
		String valueFormat,
		String groupingSeparator,
		String decimalSeparator,
		String xAxisTitle,
		String yAxisTitle,
		String secondaryAxisTitle,
		String colors,
		boolean colorByCategory,
		String theme,
		boolean decal,
		String textColor,
		String fontName,
		Float fontSize)
	{
	}

	/**
	 * What the surrounding report contributes to the chart: its locale (number
	 * separators) and the font of the chart element's style. Both are defaults
	 * only - an explicit component attribute always wins.
	 *
	 * @param locale   the report locale, or {@code null} for the JVM default
	 * @param fontName the element style's font name, or {@code null}
	 * @param fontSize the element style's font size, or {@code null}
	 */
	public record ReportEnvironment(Locale locale, String fontName, Float fontSize)
	{
		public static final ReportEnvironment NONE = new ReportEnvironment(null, null, null);
	}

	private EChartsOptionBuilder()
	{
	}

	public static String buildOption(
		ChartComponent component,
		String title,
		String subtitle,
		ChartData data,
		String rawOptionJson)
	{
		return buildOption(component, title, subtitle, data, rawOptionJson,
			ReportEnvironment.NONE);
	}

	/**
	 * Builds the option for a chart embedded in {@code environment}. The report
	 * locale supplies the number separators the component does not set
	 * explicitly, so a chart in a German report formats its axis labels and
	 * tooltips as {@code 1.234,56} like the rest of the report; the element
	 * style's font is inherited so the chart's text matches the report's text
	 * instead of falling back to the ECharts default face.
	 *
	 * @param environment what the report contributes; never {@code null}
	 */
	public static String buildOption(
		ChartComponent component,
		String title,
		String subtitle,
		ChartData data,
		String rawOptionJson,
		ReportEnvironment environment)
	{
		try
		{
			ObjectNode option = MAPPER.createObjectNode();
			Settings settings = normalize(component, environment);
			if (data == null)
			{
				data = ChartData.EMPTY;
			}

			if (settings.type() != null)
			{
				switch (settings.type().getDatasetKind())
				{
					case CATEGORY:
						CategoryOptions.buildCategoryOption(option, settings,
							data.category() == null ? new CategoryChartData() : data.category());
						break;
					case XY:
						XyOptions.buildXyOption(option, settings,
							data.xy() == null ? new XyChartData() : data.xy());
						break;
					case HIERARCHY:
						HierarchyOptions.buildHierarchyOption(option, settings,
							data.hierarchy() == null ? new HierarchyChartData() : data.hierarchy());
						break;
					case RELATION:
						RelationOptions.buildRelationOption(option, settings,
							data.relation() == null ? new RelationChartData() : data.relation());
						break;
					case BOXPLOT:
						StatisticsOptions.buildBoxplotOption(option, settings,
							data.boxplot() == null ? new BoxplotChartData() : data.boxplot());
						break;
					case CANDLESTICK:
						StatisticsOptions.buildCandlestickOption(option,
							data.candlestick() == null ? new CandlestickChartData() : data.candlestick());
						break;
				}
			}

			addTitle(option, title, subtitle);
			if (title != null || subtitle != null)
			{
				clearTitleOverlap(option, subtitle != null);
			}
			addLegend(option, settings.type(), component.getShowLegend());
			addColorPalette(option, settings);
			addTextStyle(option, settings);
			addAria(option, settings);

			// before the merge: only optionExpression may contribute functions
			OptionText.protect(option);

			if (rawOptionJson != null && !rawOptionJson.isBlank())
			{
				JsonNode rawOption = MAPPER.readTree(rawOptionJson);
				if (!(rawOption instanceof ObjectNode))
				{
					throw new JRRuntimeException(
						"Charteon: optionExpression must produce a JSON object, but got: "
							+ rawOption.getNodeType());
				}
				deepMerge(option, (ObjectNode) rawOption);
			}

			return MAPPER.writeValueAsString(option);
		}
		catch (JsonProcessingException e)
		{
			throw new JRRuntimeException(e);
		}
	}

	/**
	 * Resolves the pre-v2 variant type aliases into base type + implied
	 * property and applies the component's variant properties.
	 */
	private static Settings normalize(ChartComponent component, ReportEnvironment environment)
	{
		ChartTypeEnum declared = component.getChartType();
		ChartTypeEnum base = declared == null ? null : declared.getBaseType();
		ReportEnvironment env = environment == null ? ReportEnvironment.NONE : environment;

		boolean stacked = Boolean.TRUE.equals(component.getStacked())
			|| declared == ChartTypeEnum.STACKED_BAR;
		boolean horizontal = Boolean.TRUE.equals(component.getHorizontal())
			|| declared == ChartTypeEnum.HORIZONTAL_BAR;
		boolean filled = Boolean.TRUE.equals(component.getFilled())
			|| declared == ChartTypeEnum.AREA;
		String innerRadius = component.getInnerRadius() != null
			? component.getInnerRadius()
			: (declared == ChartTypeEnum.DOUGHNUT ? "40%" : null);

		return new Settings(
			base,
			Boolean.TRUE.equals(component.getShowValues()),
			stacked,
			horizontal,
			filled,
			Boolean.TRUE.equals(component.getSmooth()),
			component.getStep(),
			innerRadius,
			component.getRoseType(),
			Boolean.TRUE.equals(component.getPolar()),
			component.getSymbol(),
			component.getMapName() == null ? "world" : component.getMapName(),
			component.getGraphLayout() == null ? "circular" : component.getGraphLayout(),
			blankToNull(component.getValueFormat()),
			component.getGroupingSeparator() == null
				? localeGroupingSeparator(env.locale()) : component.getGroupingSeparator(),
			component.getDecimalSeparator() == null
				? localeDecimalSeparator(env.locale()) : component.getDecimalSeparator(),
			blankToNull(component.getXAxisTitle()),
			blankToNull(component.getYAxisTitle()),
			blankToNull(component.getSecondaryAxisTitle()),
			blankToNull(component.getColors()),
			Boolean.TRUE.equals(component.getColorByCategory()),
			blankToNull(component.getTheme()),
			Boolean.TRUE.equals(component.getDecal()),
			blankToNull(component.getTextColor()) == null
				? DEFAULT_TEXT_COLOR : component.getTextColor().trim(),
			blankToNull(component.getFontName()) == null
				? env.fontName() : component.getFontName().trim(),
			component.getFontSize() == null ? env.fontSize() : component.getFontSize());
	}

	private static String blankToNull(String value)
	{
		return value == null || value.isBlank() ? null : value;
	}

	/**
	 * The grouping separator of {@code locale} (JVM default when {@code null}),
	 * as a string. A non-breaking space - which several locales, French among
	 * them, use - is kept as-is; it is what the rest of the report prints too.
	 */
	private static String localeGroupingSeparator(Locale locale)
	{
		DecimalFormatSymbols symbols = locale == null
			? DecimalFormatSymbols.getInstance()
			: DecimalFormatSymbols.getInstance(locale);
		return String.valueOf(symbols.getGroupingSeparator());
	}

	/** The decimal separator of {@code locale} (JVM default when {@code null}). */
	private static String localeDecimalSeparator(Locale locale)
	{
		DecimalFormatSymbols symbols = locale == null
			? DecimalFormatSymbols.getInstance()
			: DecimalFormatSymbols.getInstance(locale);
		return String.valueOf(symbols.getDecimalSeparator());
	}

	private static void addTitle(ObjectNode option, String title, String subtitle)
	{
		if (title != null || subtitle != null)
		{
			ObjectNode titleNode = option.putObject("title");
			if (title != null)
			{
				titleNode.put("text", title);
			}
			if (subtitle != null)
			{
				titleNode.put("subtext", subtitle);
			}
			titleNode.put("left", "center");
		}
	}

	/**
	 * Layouts that fill the canvas from the exact center or start right at the
	 * top edge (sunburst, polar coordinates, circular graph, sankey, parallel
	 * axes) would extend into a top-centered title; shrink or lower them so
	 * the title keeps its own band. Applied before the rawOption merge, so
	 * user-supplied geometry still wins.
	 */
	private static void clearTitleOverlap(ObjectNode option, boolean hasSubtitle)
	{
		String centerY = hasSubtitle ? "57%" : "55%";
		if (option.get("polar") instanceof ObjectNode polar)
		{
			ArrayNode polarCenter = polar.putArray("center");
			polarCenter.add("50%");
			polarCenter.add(centerY);
			polar.put("radius", hasSubtitle ? "58%" : "62%");
		}
		if (option.has("parallelAxis"))
		{
			// axis names render ~25px above the layout box; the box must sit
			// below the title band plus that offset (default top is 60px)
			option.putObject("parallel").put("top", hasSubtitle ? "30%" : "24%");
		}
		JsonNode series = option.get("series");
		if (!(series instanceof ArrayNode seriesArray))
		{
			return;
		}
		for (JsonNode entry : seriesArray)
		{
			if (!(entry instanceof ObjectNode seriesNode))
			{
				continue;
			}
			switch (seriesNode.path("type").asText())
			{
				case "sunburst":
				{
					seriesNode.put("radius", hasSubtitle ? "62%" : "68%");
					ArrayNode center = seriesNode.putArray("center");
					center.add("50%");
					center.add(centerY);
					break;
				}
				case "graph":
				{
					ArrayNode center = seriesNode.putArray("center");
					center.add("50%");
					center.add(centerY);
					seriesNode.put("zoom", hasSubtitle ? 0.8 : 0.85);
					break;
				}
				case "sankey":
				{
					seriesNode.put("top", hasSubtitle ? "18%" : "14%");
					break;
				}
				default:
					break;
			}
		}
	}

	private static void addLegend(ObjectNode option, ChartTypeEnum chartType, Boolean showLegend)
	{
		int seriesCount = option.has("series") ? option.get("series").size() : 0;
		boolean show = showLegend != null
			? showLegend
			: (seriesCount > 1
				|| chartType == ChartTypeEnum.PIE
				|| chartType == ChartTypeEnum.FUNNEL);
		ObjectNode legend = option.putObject("legend");
		legend.put("show", show);
		legend.put("bottom", 0);
		// A report element has a fixed height: a legend that grows upwards eats
		// the plot and is then clipped, with no way for the reader to scroll.
		// Paging keeps it to one strip whatever the series count.
		legend.put("type", "scroll");

		if (show && option.has("visualMap"))
		{
			// Both used to sit at bottom 0 and drew on top of each other; the
			// legend keeps the edge, the colour scale moves up by its height.
			((ObjectNode) option.get("visualMap")).put("bottom", LEGEND_STRIP_HEIGHT);
		}
	}

	/**
	 * Applies the component's {@code colors} palette (comma-separated) to the
	 * option root, so it cycles across series (or categories when
	 * {@code colorByCategory} is set). A raw {@code optionExpression} colour
	 * still wins, as it is merged afterwards.
	 */
	private static void addColorPalette(ObjectNode option, Settings settings)
	{
		if (settings.colors() == null)
		{
			warnIfPaletteCycles(option, DEFAULT_PALETTE.length);
			// A theme brings its own palette - overriding it here would make
			// the theme attribute pointless. Only the un-themed default is ours.
			if (settings.theme() == null)
			{
				ArrayNode palette = option.putArray("color");
				for (String color : DEFAULT_PALETTE)
				{
					palette.add(color);
				}
			}
			return;
		}
		ArrayNode palette = option.putArray("color");
		for (String color : settings.colors().split(","))
		{
			String trimmed = color.trim();
			if (!trimmed.isEmpty())
			{
				palette.add(trimmed);
			}
		}
		warnIfPaletteCycles(option, palette.size());
	}

	/**
	 * Warns when the chart has more series than the palette has slots. ECharts
	 * then reuses hue 1 for series {@code slots + 1}, so two series carry the
	 * same colour while the legend claims they differ - a chart that quietly
	 * lies. Nothing can be fixed at render time (the report decides how many
	 * series there are), but whoever builds the report should hear about it.
	 */
	private static void warnIfPaletteCycles(ObjectNode option, int slots)
	{
		int seriesCount = option.has("series") ? option.get("series").size() : 0;
		if (slots > 0 && seriesCount > slots && log.isWarnEnabled())
		{
			log.warn("Charteon: chart has " + seriesCount + " series but the palette has only "
				+ slots + " colours - series " + (slots + 1) + " onwards repeat the earlier"
				+ " hues and cannot be told apart. Group the smaller series into an \"other\""
				+ " series, split the chart, or extend the 'colors' attribute.");
		}
	}

	/**
	 * Applies the chart-wide text style: the label colour, and the font the
	 * report element's style carries (or the {@code fontName}/{@code fontSize}
	 * attributes, which win over it).
	 *
	 * <p>
	 * Without this the chart drew its text in the ECharts default face while
	 * the report around it used its own - visibly two typefaces in one page.
	 * The colour is only written to the root when it differs from the default,
	 * so an un-configured chart keeps the ECharts axis/legend greys it always
	 * had and only the series labels are forced dark (which SSR requires).
	 */
	private static void addTextStyle(ObjectNode option, Settings settings)
	{
		ObjectNode textStyle = MAPPER.createObjectNode();
		if (settings.fontName() != null)
		{
			textStyle.put("fontFamily", settings.fontName());
		}
		if (settings.fontSize() != null)
		{
			textStyle.put("fontSize", settings.fontSize());
		}
		if (!DEFAULT_TEXT_COLOR.equals(settings.textColor()))
		{
			textStyle.put("color", settings.textColor());
		}
		if (!textStyle.isEmpty())
		{
			option.set("textStyle", textStyle);
		}
	}

	/**
	 * Enables the ECharts accessibility layer: a generated description of the
	 * chart (which ends up in the SVG and therefore in the exported document),
	 * and - when {@code decal} is set - a texture per series.
	 *
	 * <p>
	 * Decals are the second encoding that makes a chart survive the two things
	 * a report routinely goes through and a dashboard does not: being read by
	 * someone who cannot separate the hues, and being printed or photocopied in
	 * black and white. They are opt-in because they visibly change the fill of
	 * every existing chart.
	 */
	private static void addAria(ObjectNode option, Settings settings)
	{
		ObjectNode aria = option.putObject("aria");
		aria.put("enabled", true);
		aria.putObject("decal").put("show", settings.decal());
	}

	/**
	 * Labels every data point with its value; stacked segments are labeled
	 * inside, plain bars/lines above (or to the right when horizontal).
	 */
	static void addValueLabel(ObjectNode seriesNode, Settings settings)
	{
		ObjectNode label = seriesNode.putObject("label");
		label.put("show", true);
		label.put("position",
			settings.stacked() ? "inside" : (settings.horizontal() ? "right" : "top"));
		// outside labels inherit no usable color in SSR output; fix it
		label.put("color", settings.stacked() ? "#fff" : settings.textColor());
		TextNode formatter = NumberFormatJs.numberFormatterJs(settings);
		if (formatter != null)
		{
			label.set("formatter", formatter);
		}
		// With many categories the value labels would collide into an unreadable
		// mess; hideOverlap drops colliding ones (all show when there is room,
		// thinned out automatically when tight). Not for stacked (inside) labels.
		if (!settings.stacked())
		{
			seriesNode.putObject("labelLayout").put("hideOverlap", true);
		}
	}

	static void addVisualMap(ObjectNode option, double min, double max)
	{
		ObjectNode visualMap = option.putObject("visualMap");
		if (min <= max)
		{
			visualMap.put("min", Math.floor(min));
			visualMap.put("max", Math.ceil(max));
		}
		else
		{
			visualMap.put("min", 0);
			visualMap.put("max", 1);
		}
		ArrayNode inRange = visualMap.putObject("inRange").putArray("color");
		for (String step : SEQUENTIAL_RAMP)
		{
			inRange.add(step);
		}
		visualMap.put("calculable", false);
		visualMap.put("orient", "horizontal");
		visualMap.put("left", "center");
		visualMap.put("bottom", 0);
	}

	static double scaleSymbolSize(double size, double min, double max)
	{
		final double minPixels = 8;
		final double maxPixels = 40;
		if (max <= min)
		{
			return (minPixels + maxPixels) / 2;
		}
		return minPixels + (size - min) / (max - min) * (maxPixels - minPixels);
	}

	static Map.Entry<String, Map<String, Number>> firstSeries(CategoryChartData data)
	{
		var iterator = data.getSeriesValues().entrySet().iterator();
		return iterator.hasNext() ? iterator.next() : null;
	}

	static void addDataItem(ArrayNode dataArray, Number value, String label)
	{
		if (label == null)
		{
			addNumber(dataArray, value);
		}
		else
		{
			ObjectNode itemNode = dataArray.addObject();
			putNumber(itemNode, "value", value);
			ObjectNode labelNode = itemNode.putObject("label");
			labelNode.put("show", true);
			labelNode.put("formatter", label);
		}
	}

	static void addNumber(ArrayNode array, Number value)
	{
		if (value == null)
		{
			array.addNull();
		}
		else if (value instanceof Integer || value instanceof Long
			|| value instanceof Short || value instanceof Byte)
		{
			array.add(value.longValue());
		}
		else
		{
			array.add(value.doubleValue());
		}
	}

	static void putNumber(ObjectNode node, String field, Number value)
	{
		if (value == null)
		{
			node.putNull(field);
		}
		else if (value instanceof Integer || value instanceof Long
			|| value instanceof Short || value instanceof Byte)
		{
			node.put(field, value.longValue());
		}
		else
		{
			node.put(field, value.doubleValue());
		}
	}

	/**
	 * Deep-merges {@code source} into {@code target}; object nodes are merged
	 * recursively, everything else (including arrays) is replaced. As a
	 * convenience, an object merged over an existing array of objects (e.g. a
	 * raw option {@code "series": {...}} over the generated series array) is
	 * merged into every element, so per-series options like {@code renderItem}
	 * can be set without replacing the generated data.
	 */
	static void deepMerge(ObjectNode target, ObjectNode source)
	{
		var fields = source.fields();
		while (fields.hasNext())
		{
			var entry = fields.next();
			JsonNode existing = target.get(entry.getKey());
			if (existing instanceof ObjectNode existingObject
				&& entry.getValue() instanceof ObjectNode sourceObject)
			{
				deepMerge(existingObject, sourceObject);
			}
			else if (existing instanceof ArrayNode existingArray
				&& entry.getValue() instanceof ObjectNode sourceObject)
			{
				for (JsonNode element : existingArray)
				{
					if (element instanceof ObjectNode elementObject)
					{
						deepMerge(elementObject, sourceObject);
					}
				}
			}
			else
			{
				target.set(entry.getKey(), entry.getValue());
			}
		}
	}
}
