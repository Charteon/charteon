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

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.sf.jasperreports.engine.JRGenericPrintElement;
import net.sf.jasperreports.engine.export.JRHtmlExporterContext;

import tech.charteon.component.ChartComponent;
import tech.charteon.export.html.ChartElementHtmlHandler;
import tech.charteon.util.CharteonMaps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Nothing a report contains may open, close or extend the emitted script blocks. */
class HtmlEscapingTest
{
	private static final String HOSTILE = "</script><!--<script>&'\"\\\u2028";

	private static String fragment(Map<String, Object> parameters)
	{
		JRGenericPrintElement element = (JRGenericPrintElement) Proxy.newProxyInstance(
			HtmlEscapingTest.class.getClassLoader(), new Class<?>[] { JRGenericPrintElement.class },
			(proxy, method, args) -> switch (method.getName())
			{
				case "getParameterValue" -> parameters.get(args[0]);
				case "getUUID" -> new UUID(1, 2);
				case "getWidth", "getHeight" -> 100;
				default -> null;
			});
		JRHtmlExporterContext context = (JRHtmlExporterContext) Proxy.newProxyInstance(
			HtmlEscapingTest.class.getClassLoader(), new Class<?>[] { JRHtmlExporterContext.class },
			(proxy, method, args) -> switch (method.getName())
			{
				case "hashCode" -> System.identityHashCode(proxy);
				case "equals" -> proxy == args[0];
				default -> null;
			});
		String html = ChartElementHtmlHandler.getInstance().getHtmlFragment(context, element);
		// the library itself is ours and may contain anything
		return html.substring(html.indexOf("</script>") + "</script>".length());
	}

	private static int count(String text, String token)
	{
		return text.split(java.util.regex.Pattern.quote(token), -1).length - 1;
	}

	@Test
	void optionThemeAndMapNameStayInsideTheirStrings()
	{
		CharteonMaps.register(HOSTILE, "{\"type\":\"FeatureCollection\",\"features\":[]}");
		String html = fragment(Map.of(
			ChartComponent.PARAMETER_OPTION,
			"{\"title\":{\"text\":\"</script><!--<script>\"}}",
			ChartComponent.PARAMETER_THEME, HOSTILE,
			ChartComponent.PARAMETER_MAP_NAME, HOSTILE));

		assertEquals(2, count(html, "<script"), html);
		assertEquals(2, count(html, "</script"), html);
		assertEquals(1, count(html, "<!--"), html);
		assertFalse(html.contains("\u2028"));
		assertTrue(html.contains("\\u003c/script\\u003e"), html);
	}
}
