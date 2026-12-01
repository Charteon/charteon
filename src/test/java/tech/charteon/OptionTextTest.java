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
package tech.charteon;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import net.sf.jasperreports.engine.JRRuntimeException;

import tech.charteon.component.ChartComponent;
import tech.charteon.component.ChartTypeEnum;
import tech.charteon.export.ssr.EChartsSvgRenderer;
import tech.charteon.model.CategoryChartData;
import tech.charteon.model.ChartData;
import tech.charteon.model.EChartsOptionBuilder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Report data is text, whatever it looks like; only the template writes code.
 */
class OptionTextTest
{
	private static final String PAYLOAD = "js:'ran'+(6*7)";

	private static ChartData data(String name)
	{
		CategoryChartData category = new CategoryChartData();
		category.addValue(name, name, 1, name);
		category.addValue(name, "b", 2, null);
		return new ChartData(category, null, null, null, null, null);
	}

	private static String option(ChartTypeEnum type, String text, String raw)
	{
		ChartComponent component = new ChartComponent();
		component.setChartType(type);
		return EChartsOptionBuilder.buildOption(component, text, text, data(text), raw);
	}

	@ParameterizedTest
	@EnumSource(value = ChartTypeEnum.class, names = { "BAR", "LINE", "PIE", "FUNNEL", "RADAR",
		"GAUGE", "HEATMAP", "PARALLEL", "THEME_RIVER", "PICTORIAL_BAR" })
	void dataIsNeverEvaluated(ChartTypeEnum type)
	{
		String svg = EChartsSvgRenderer.renderSvg(option(type, PAYLOAD, null), 600, 400, null);
		assertFalse(svg.contains("ran42"), "data must not run");
		assertTrue(svg.contains("js:"), "and must be shown as written");
		assertFalse(svg.contains("jstext:"), "without the marker");
	}

	@Test
	void textThatCarriesTheMarkerItselfSurvives()
	{
		String svg = EChartsSvgRenderer.renderSvg(
			option(ChartTypeEnum.BAR, "jstext:js:x", null), 600, 400, null);
		assertTrue(svg.contains("jstext:js:x"));
	}

	@Test
	void optionExpressionStillContributesFunctions()
	{
		String svg = EChartsSvgRenderer.renderSvg(option(ChartTypeEnum.BAR, "t",
			"{\"xAxis\":{\"axisLabel\":{\"formatter\":\"js:function(v){return 'ran'+(6*7);}\"}}}"),
			600, 400, null);
		assertTrue(svg.contains("ran42"));
	}

	@Test
	void generatedFormattersStillRun()
	{
		ChartComponent component = new ChartComponent();
		component.setChartType(ChartTypeEnum.BAR);
		component.setShowValues(true);
		component.setValueFormat("#,##0.00 EUR");
		String svg = EChartsSvgRenderer.renderSvg(EChartsOptionBuilder.buildOption(
			component, null, null, data("a"), null), 600, 400, null);
		assertTrue(svg.contains("EUR"));
	}

	@Test
	void codeFromOneChartDoesNotReachTheNext()
	{
		EChartsSvgRenderer.renderSvg(
			"{\"title\":{\"text\":\"js:(globalThis.left='behind')\"}}", 300, 200, null);
		for (int i = 0; i < 8; i++)
		{
			String svg = EChartsSvgRenderer.renderSvg(
				"{\"title\":{\"text\":\"js:'state='+globalThis.left\"}}", 300, 200, null);
			assertTrue(svg.contains("state=undefined"), svg);
		}
	}

	@Test
	@Timeout(value = 60, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void aHangingChartIsCancelledAndTheRendererSurvives()
	{
		System.setProperty(EChartsSvgRenderer.PROPERTY_RENDER_TIMEOUT, "2");
		try
		{
			// more often than there are contexts, so a leaked permit would show
			for (int i = 0; i < 5; i++)
			{
				JRRuntimeException e = assertThrows(JRRuntimeException.class,
					() -> EChartsSvgRenderer.renderSvg(
						"{\"title\":{\"text\":\"js:(function(){while(true){}})()\"}}", 300, 200, null));
				assertTrue(e.getMessage().contains("cancelled"), e.getMessage());
			}
		}
		finally
		{
			System.clearProperty(EChartsSvgRenderer.PROPERTY_RENDER_TIMEOUT);
		}
		assertTrue(EChartsSvgRenderer.renderSvg("{\"title\":{\"text\":\"ok\"}}", 300, 200, null)
			.contains("ok"));
	}
}
