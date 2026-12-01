import java.nio.charset.StandardCharsets;

import tech.charteon.export.raster.SvgRasterizer;
import tech.charteon.export.ssr.EChartsSvgRenderer;

/** Renders one chart to SVG and PNG with nothing but the shaded JAR and JasperReports. */
public class ShadedJarSmoke
{
	public static void main(String[] args)
	{
		String option = "{\"xAxis\":{\"type\":\"category\",\"data\":[\"A\",\"B\"]},"
			+ "\"yAxis\":{},\"series\":[{\"type\":\"bar\",\"data\":[1,2]}]}";
		String svg = EChartsSvgRenderer.renderSvg(option, 400, 300, null);
		if (!svg.startsWith("<svg"))
		{
			throw new IllegalStateException("not an SVG document");
		}
		byte[] png = SvgRasterizer.toPng(svg.getBytes(StandardCharsets.UTF_8), 400, 300);
		if (png.length < 8 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G')
		{
			throw new IllegalStateException("not a PNG image");
		}
		System.out.println("shaded JAR renders: " + svg.length() + " chars SVG, " + png.length + " bytes PNG");
		EChartsSvgRenderer.shutdown();
	}
}
