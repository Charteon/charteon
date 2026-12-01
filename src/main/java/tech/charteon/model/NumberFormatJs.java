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

import com.fasterxml.jackson.databind.node.TextNode;

import tech.charteon.model.EChartsOptionBuilder.Settings;

/**
 * Compiles a {@code valueFormat} pattern into an ECharts formatter callback.
 */
final class NumberFormatJs
{
	private NumberFormatJs()
	{
	}

	/**
	 * The {@code valueFormat} pattern compiled into a revived ("js:") ECharts
	 * formatter callback, or {@code null} when no format is configured. The
	 * callback accepts either a raw value (axis label) or a params object with a
	 * {@code .value} (series label / tooltip), so it works in all three roles.
	 */
	static TextNode numberFormatterJs(Settings settings)
	{
		String expr = numberFormatterExpr(settings);
		return expr == null ? null : OptionText.code(expr);
	}

	/**
	 * The bare {@code function(x){…}} expression for {@link #numberFormatterJs},
	 * reusable where it must be invoked from another callback (e.g. pie labels).
	 */
	static String numberFormatterExpr(Settings settings)
	{
		String pattern = settings.valueFormat();
		if (pattern == null)
		{
			return null;
		}
		int first = -1;
		int last = -1;
		for (int i = 0; i < pattern.length(); i++)
		{
			char c = pattern.charAt(i);
			if (c == '#' || c == '0')
			{
				if (first < 0)
				{
					first = i;
				}
				last = i;
			}
		}
		String prefix;
		String suffix;
		boolean grouping;
		int decimals = 0;
		if (first < 0)
		{
			prefix = "";
			suffix = pattern;
			grouping = false;
		}
		else
		{
			prefix = pattern.substring(0, first);
			String mask = pattern.substring(first, last + 1);
			suffix = pattern.substring(last + 1);
			grouping = mask.indexOf(',') >= 0;
			int dot = mask.indexOf('.');
			if (dot >= 0)
			{
				for (int i = dot + 1; i < mask.length(); i++)
				{
					char c = mask.charAt(i);
					if (c == '#' || c == '0')
					{
						decimals++;
					}
				}
			}
		}

		String gsep = jsEscape(settings.groupingSeparator());
		String dsep = jsEscape(settings.decimalSeparator());
		StringBuilder js = new StringBuilder();
		js.append("function(x){var n=(x&&typeof x==='object')?x.value:x;")
			.append("n=Number(n);if(!isFinite(n)){return x;}")
			.append("var g=n<0;n=Math.abs(n);var s=n.toFixed(").append(decimals).append(");")
			.append("var i=s.indexOf('.');var a=i<0?s:s.substring(0,i);var b=i<0?'':s.substring(i+1);");
		if (grouping)
		{
			js.append("a=a.replace(/\\B(?=(\\d{3})+(?!\\d))/g,'").append(gsep).append("');");
		}
		js.append("var o=a+(b?'").append(dsep).append("'+b:'');")
			.append("return '").append(jsEscape(prefix)).append("'+(g?'-':'')+o+'")
			.append(jsEscape(suffix)).append("';}");
		return js.toString();
	}

	/** Escapes a literal for embedding inside a single-quoted JS string. */
	private static String jsEscape(String s)
	{
		return s == null ? "" : s.replace("\\", "\\\\").replace("'", "\\'");
	}
}
