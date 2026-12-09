package test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import cz.vutbr.web.csskit.Color;
import java.io.IOException;

import org.junit.Test;

import cz.vutbr.web.css.CSSException;
import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.CSSProperty;
import cz.vutbr.web.css.Declaration;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.css.TermColor;

/**
 * Color functions: legacy and CSS Color 4 syntax.
 */
public class ColorFunctionTest
{
    private static Declaration parse(String value) throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString("p { color: " + value + "; }", null);
        RuleSet rule = (RuleSet) ss.get(0);
        return rule.isEmpty() ? null : rule.get(0);
    }

    private static Color color(String value) throws IOException, CSSException
    {
        Declaration d = parse(value);
        if (d == null || !(d.get(0) instanceof TermColor))
            return null;
        return ((TermColor) d.get(0)).getValue();
    }

    private static void assertColor(String value, int r, int g, int b, int a, int tolerance) throws Exception
    {
        Color c = color(value);
        assertNotNull(value + " parsed", c);
        String msg = value + " -> " + c;
        assertTrue(msg, Math.abs(c.getRed() - r) <= tolerance);
        assertTrue(msg, Math.abs(c.getGreen() - g) <= tolerance);
        assertTrue(msg, Math.abs(c.getBlue() - b) <= tolerance);
        assertEquals(msg, a, c.getAlpha());
    }

    @Test
    public void legacySyntax() throws Exception
    {
        assertColor("rgb(10, 20, 30)", 10, 20, 30, 255, 0);
        assertColor("rgba(10, 20, 30, 0.5)", 10, 20, 30, 128, 0);
        assertColor("rgb(10, 20, 30, 0.5)", 10, 20, 30, 128, 0); // rgb == rgba in CSS Color 4
        assertColor("rgba(10, 20, 30)", 10, 20, 30, 255, 0);
        assertColor("hsl(120, 100%, 50%)", 0, 255, 0, 255, 0);
    }

    @Test
    public void spaceSeparatedSyntax() throws Exception
    {
        assertColor("rgb(255 0 0)", 255, 0, 0, 255, 0);
        assertColor("rgb(0 0 0 / 50%)", 0, 0, 0, 128, 0);
        assertColor("rgba(100% 0% 50% / 0.2)", 255, 0, 128, 51, 0);
        assertColor("rgb(none 255 none)", 0, 255, 0, 255, 0);
        assertColor("hsl(120deg 100% 50%)", 0, 255, 0, 255, 0);
        assertColor("hsl(0.5turn 100 50 / 1)", 0, 255, 255, 255, 0);
        assertColor("hwb(0 0% 0%)", 255, 0, 0, 255, 0);
        assertColor("hwb(0 50% 50%)", 128, 128, 128, 255, 0);
    }

    @Test
    public void colorFunction() throws Exception
    {
        // the value Chrome computes for rgb(from white r g b / 0.6) (FitLayout issue F20)
        assertColor("color(srgb 1 1 1 / 0.6)", 255, 255, 255, 153, 0);
        assertColor("color(srgb 100% 0% 0%)", 255, 0, 0, 255, 0);
        assertColor("color(srgb-linear 0.5 0.5 0.5)", 188, 188, 188, 255, 0);
        assertColor("color(display-p3 1 0 0)", 255, 0, 0, 255, 0); // clipped
        assertColor("color(xyz-d65 0.9505 1 1.089)", 255, 255, 255, 255, 1);
        assertNull(color("color(rec2020 1 0 0)")); // unsupported space
        assertNull(color("color(srgb 1 1)"));
        assertNull(color("color(1 1 1)"));
    }

    @Test
    public void labFunctions() throws Exception
    {
        assertColor("lab(100 0 0)", 255, 255, 255, 255, 1);
        assertColor("lab(0% 0 0)", 0, 0, 0, 255, 0);
        assertColor("lab(54.29 80.8 69.89)", 255, 0, 0, 255, 2);
        assertColor("lch(54.29 106.84 40.85 / 0.5)", 255, 0, 0, 128, 2);
        assertColor("oklab(1 0 0)", 255, 255, 255, 255, 1);
        assertColor("oklch(0.62796 0.25768 29.234)", 255, 0, 0, 255, 2);
        assertColor("oklch(62.796% 0.25768 29.234deg / 25%)", 255, 0, 0, 64, 2);
    }

    @Test
    public void invalidValues() throws Exception
    {
        assertNull(color("rgb(1 2)"));
        assertNull(color("rgb(1 2 3 4)"));
        assertNull(color("rgb(1 2 3 /)"));
        assertNull(color("rgb(1 2 / 3 4)"));
        assertNull(color("foo(1 2 3)"));
    }

    @Test
    public void borderShorthand() throws Exception
    {
        // a border shorthand with a CSS Color 4 color must not be dropped
        StyleSheet ss = CSSFactory.parseString(
                "* { border-top: 0px none color(srgb 1 1 1 / 0.6); border-left: 2px solid oklch(0.62796 0.25768 29.234); }", null);
        NodeData nd = CSSFactory.createNodeData();
        for (Declaration d : (RuleSet) ss.get(0))
            nd.push(d);
        assertEquals(CSSProperty.BorderStyle.NONE, nd.getProperty("border-top-style"));
        assertEquals(new Color(255, 255, 255, 153), nd.getValue(TermColor.class, "border-top-color").getValue());
        assertEquals(CSSProperty.BorderStyle.SOLID, nd.getProperty("border-left-style"));
        assertNotNull(nd.getValue(TermColor.class, "border-left-color"));
    }
}
