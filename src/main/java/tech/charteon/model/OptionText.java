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

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

/**
 * Keeps text apart from code in the option.
 *
 * <p>
 * The option travels as JSON, so a function is a string starting with
 * {@value #CODE}. A category or title from the database may start with the same
 * characters. Every generated string is therefore text unless it was created
 * through {@link #code}; text that would be mistaken for code carries the
 * {@value #TEXT} prefix, which the renderers remove again. Strings from
 * {@code optionExpression} are the report author's and are left as they are.
 */
public final class OptionText
{
	static final String CODE = "js:";
	static final String TEXT = "jstext:";

	private static final class CodeNode extends TextNode
	{
		private static final long serialVersionUID = 1L;

		CodeNode(String text)
		{
			super(text);
		}
	}

	private OptionText()
	{
	}

	/** A function the builder itself wrote. */
	static TextNode code(String function)
	{
		return new CodeNode(CODE + function);
	}

	/** Marks every string below {@code node} that is not code but looks like it. */
	static void protect(JsonNode node)
	{
		if (node instanceof ObjectNode object)
		{
			List<String> names = new ArrayList<>();
			object.fieldNames().forEachRemaining(names::add);
			for (String name : names)
			{
				JsonNode child = object.get(name);
				if (isAmbiguous(child))
				{
					object.put(name, TEXT + child.textValue());
				}
				else
				{
					protect(child);
				}
			}
		}
		else if (node instanceof ArrayNode array)
		{
			for (int i = 0; i < array.size(); i++)
			{
				JsonNode child = array.get(i);
				if (isAmbiguous(child))
				{
					array.set(i, TextNode.valueOf(TEXT + child.textValue()));
				}
				else
				{
					protect(child);
				}
			}
		}
	}

	private static boolean isAmbiguous(JsonNode node)
	{
		return node.isTextual() && !(node instanceof CodeNode)
			&& (node.textValue().startsWith(CODE) || node.textValue().startsWith(TEXT));
	}

	/** The text as the report author meant it, for exports that do not run the option. */
	public static String plain(String text)
	{
		return text.startsWith(TEXT) ? text.substring(TEXT.length()) : text;
	}
}
