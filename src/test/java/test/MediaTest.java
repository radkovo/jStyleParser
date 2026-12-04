/**
 * Media.java
 *
 * Created on 9. 7. 2014, 10:24:02 by burgetr
 */
package test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.Date;
import java.util.List;

import cz.vutbr.web.css.*;

import org.junit.BeforeClass;
import org.junit.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 *
 * @author burgetr
 */
public class MediaTest
{
    private static final Logger log = LoggerFactory.getLogger(MediaTest.class);

    public static final TermFactory tf = CSSFactory.getTermFactory();

    public static final String TEST_SIMPLE_MEDIA = "p { color: red; } @media screen, print { p { color: blue; } } em { color: green; }";
    public static final String TEST_MEDIA_EXPR = "p { color: red; } @media screen AND (min-width: 100px) AND (max-width: 500px), print { p { color: blue; } } em { color: green; }";
    public static final String TEST_MEDIA_EXPR_NO_VALUE = "@media (transform-3d) { p { color: blue; } } em { color: green; }";
    public static final String TEST_MEDIA_EXPR_NO_PROPERTY = "@media (395px) { p { color: blue; } } em { color: green; }";
    public static final String TEST_NO_QUERY = "p { color: red; } @media { p { color: blue; } } em { color: green; }";

    //Malformed media queries from http://www.w3.org/TR/css3-mediaqueries/#error-handling
    public static final String TEST_MALFORMED1 = "p { color: red; } @media (example, all,), speech { p { color: blue; } } em { color: green; }";
    public static final String TEST_MALFORMED2 = "p { color: red; } @media &test, screen { p { color: blue; } } em { color: green; }";
    public static final String TEST_MALFORMED3 = "p { color: red; } @media all and(color) { p { color: blue; } } em { color: green; }";
    public static final String TEST_MALFORMED4 = "p { color: red; } @media test;,all { p { color: blue; } } em { color: green; }";

    @BeforeClass
    public static void init() {
        log.info("\n\n\n == GrammarRecovery1 test at {} == \n\n\n", new Date());
    }

    @Test
    public void simpleMedia() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString(TEST_SIMPLE_MEDIA, null);
        assertEquals("There are three rules", 3, ss.size());
        assertEquals("There is one rule in media", 1, ss.get(1).size());

        List<MediaQuery> queries = ((RuleMedia) ss.get(1)).getMediaQueries();
        assertEquals("There are two media queries", 2, queries.size());
        assertEquals("The first media query is for screen", "screen", queries.get(0).getType());
        assertEquals("The second media query is for print", "print", queries.get(1).getType());
    }

    @Test
    public void mediaWithExpressions() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString(TEST_MEDIA_EXPR, null);
        assertEquals("There are three rules", 3, ss.size());
        assertEquals("There is one rule in media", 1, ss.get(1).size());

        List<MediaQuery> queries = ((RuleMedia) ss.get(1)).getMediaQueries();
        assertEquals("There are two media queries", 2, queries.size());
        assertEquals("The first media query is for screen", "screen", queries.get(0).getType());
        assertEquals("There are two expressions", 2, queries.get(0).size());
        assertEquals("The first expression is for min-width", "min-width", queries.get(0).get(0).getFeature());
        assertEquals("The first expression has one term", 1, queries.get(0).get(0).size());
    }

    @Test
    public void expressionWithNoValue() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString(TEST_MEDIA_EXPR_NO_VALUE, null);
        assertEquals("There are two rules", 2, ss.size());
        assertEquals("There is one rule in media", 1, ss.get(0).size());

        List<MediaQuery> queries = ((RuleMedia) ss.get(0)).getMediaQueries();
        assertEquals("There is one media query", 1, queries.size());
        assertEquals("There is one expression", 1, queries.get(0).size());
        assertEquals("The expression is for transform-3d", "transform-3d", queries.get(0).get(0).getFeature());
        assertEquals("The expression has no terms", 0, queries.get(0).get(0).size());
    }

    @Test
    public void expressionWithNoProperty() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString(TEST_MEDIA_EXPR_NO_PROPERTY, null);
        assertEquals("There are two rules", 2, ss.size());
        assertEquals("There is one rule in media", 1, ss.get(0).size());

        List<MediaQuery> queries = ((RuleMedia) ss.get(0)).getMediaQueries();
        assertEquals("There is one media query", 1, queries.size());
        assertEquals("There is no valid media expression", 0, queries.get(0).size());
    }

    @Test
    public void missingQuery() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString(TEST_NO_QUERY, null);
        assertEquals("There are three rules", 3, ss.size());
        assertEquals("There is one rule in media", 1, ss.get(1).size());

        List<MediaQuery> queries = ((RuleMedia) ss.get(1)).getMediaQueries();
        assertEquals("There are no media queries", 0, queries.size());
    }

    @Test
    public void malformedQueries1() throws IOException, CSSException
    {
        StyleSheet ss;
        List<MediaQuery> queries;

        ss = CSSFactory.parseString(TEST_MALFORMED1, null);
        assertEquals("There are three rules", 3, ss.size());
        assertEquals("There is one rule in media", 1, ss.get(1).size());

        queries = ((RuleMedia) ss.get(1)).getMediaQueries();
        assertEquals("There are two media queries", 2, queries.size());
        assertEquals("First of them is NOT all", true, queries.get(0).isNegative());
        assertEquals("First of them is NOT ALL", "all", queries.get(0).getType());
    }

    @Test
    public void malformedQueries2() throws IOException, CSSException
    {
        StyleSheet ss;
        List<MediaQuery> queries;

        ss = CSSFactory.parseString(TEST_MALFORMED2, null);
        assertEquals("There are three rules", 3, ss.size());
        assertEquals("There is one rule in media", 1, ss.get(1).size());

        queries = ((RuleMedia) ss.get(1)).getMediaQueries();
        assertEquals("There are two media queries", 2, queries.size());
        assertEquals("First of them is NOT all", true, queries.get(0).isNegative());
        assertEquals("First of them is NOT ALL", "all", queries.get(0).getType());
    }

    @Test
    public void malformedQueries3() throws IOException, CSSException
    {
        StyleSheet ss;
        List<MediaQuery> queries;

        ss = CSSFactory.parseString(TEST_MALFORMED3, null);
        assertEquals("There are three rules", 3, ss.size());
        assertEquals("There is one rule in media", 1, ss.get(1).size());

        queries = ((RuleMedia) ss.get(1)).getMediaQueries();
        assertEquals("There is one media query", 1, queries.size());
        assertEquals("First of them is NOT all", true, queries.get(0).isNegative());
        assertEquals("First of them is NOT ALL", "all", queries.get(0).getType());
    }

    @Test
    public void malformedQueries4() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString(TEST_MALFORMED4, null);
        assertEquals("There are two rules", 2, ss.size());
        RuleSet rule = (RuleSet) ss.get(0);
        assertEquals("First rule contains one declaration { color: red;}",
                DeclarationsUtil.appendDeclaration(null, "color", tf
                        .createColor(255, 0, 0)), rule.asList());
        rule = (RuleSet) ss.get(1);

        assertEquals("Second rule contains one declaration { color: red;}",
                DeclarationsUtil.appendDeclaration(null, "color", tf
                        .createColor(0,0x80, 0)), rule.asList());
    }

    @Test
    public void matchesEmpty()
    {
        assertTrue("MediaSpecAll matches the empty media query", (new MediaSpecAll()).matchesEmpty());
        assertFalse("MediaSpecNone does not match the empty media query", (new MediaSpecNone()).matchesEmpty());
    }

    @Test
    public void calcLengthMediaQuery() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString("@media (min-width : calc(768px)) { div {color: red} }", null);
        assertEquals("There is one media rule", 1, ss.size());
        List<MediaQuery> queries = ((RuleMedia) ss.get(0)).getMediaQueries();

        MediaSpec spec = new MediaSpec("screen"); // default width is 1100px
        assertTrue("Default desktop width (1100px) matches min-width: calc(768px)", spec.matchesOneOf(queries));

        spec.setWidth(768f);
        assertTrue("Width 768px matches min-width: calc(768px)", spec.matchesOneOf(queries));

        spec.setWidth(767f);
        assertFalse("Width 767px does not match min-width: calc(768px)", spec.matchesOneOf(queries));
    }

    @Test
    public void calcLengthExpressions() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString(
                "@media (min-width: calc(40em + 128px)) { div { color: red; } } "
                + "@media (max-width: calc(400px * 2 - 32px)) { div { color: blue; } } "
                + "@media (min-width: calc((1000px + 536px) / 2)) { div { color: green; } }", null);
        assertEquals("There are three media rules", 3, ss.size());

        List<MediaQuery> minExpr = ((RuleMedia) ss.get(0)).getMediaQueries(); // 40 * 16 + 128 = 768px
        List<MediaQuery> maxExpr = ((RuleMedia) ss.get(1)).getMediaQueries(); // 400 * 2 - 32 = 768px
        List<MediaQuery> parenExpr = ((RuleMedia) ss.get(2)).getMediaQueries(); // (1000 + 536) / 2 = 768px

        MediaSpec spec = new MediaSpec("screen");
        spec.setWidth(768f);
        assertTrue("768px matches min-width: calc(40em + 128px)", spec.matchesOneOf(minExpr));
        assertTrue("768px matches max-width: calc(400px * 2 - 32px)", spec.matchesOneOf(maxExpr));
        assertTrue("768px matches min-width: calc((1000px + 536px) / 2)", spec.matchesOneOf(parenExpr));

        spec.setWidth(767f);
        assertFalse("767px does not match min-width: calc(40em + 128px)", spec.matchesOneOf(minExpr));
        assertTrue("767px matches max-width: calc(400px * 2 - 32px)", spec.matchesOneOf(maxExpr));
        assertFalse("767px does not match min-width: calc((1000px + 536px) / 2)", spec.matchesOneOf(parenExpr));

        spec.setWidth(769f);
        assertTrue("769px matches min-width: calc(40em + 128px)", spec.matchesOneOf(minExpr));
        assertFalse("769px does not match max-width: calc(400px * 2 - 32px)", spec.matchesOneOf(maxExpr));
    }

    @Test
    public void calcInvalidLengthAndNullUnit() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString(
                "@media (min-width: calc(50% + 10px)) { div { color: red; } } "
                + "@media (min-width: calc(768)) { div { color: red; } } "
                + "@media (min-width: calc(768px + 10)) { div { color: red; } } "
                + "@media (min-width: calc(768px / 0)) { div { color: red; } } "
                + "@media (min-width: calc(50vw)) { div { color: red; } }", null);
        assertEquals("There are five media rules", 5, ss.size());

        MediaSpec spec = new MediaSpec("screen");
        for (int i = 0; i < ss.size(); i++)
        {
            List<MediaQuery> queries = ((RuleMedia) ss.get(i)).getMediaQueries();
            assertFalse("Invalid calc media query [" + i + "] must not match", spec.matchesOneOf(queries));
        }

        // Programmatically constructed terms with null unit must not throw NPE
        MediaExpression lenExpr = CSSFactory.getRuleFactory().createMediaExpression();
        lenExpr.setFeature("min-width");
        lenExpr.unlock();
        lenExpr.add(tf.createLength(100f));
        assertFalse("Length with null unit must not match", spec.matches(lenExpr));

        MediaExpression resExpr = CSSFactory.getRuleFactory().createMediaExpression();
        resExpr.setFeature("min-resolution");
        resExpr.unlock();
        resExpr.add(tf.createResolution(96f));
        assertFalse("Resolution with null unit must not match", spec.matches(resExpr));
    }

    @Test
    public void calcResolutionIntegerAndRatio() throws IOException, CSSException
    {
        StyleSheet ss = CSSFactory.parseString(
                "@media (min-resolution: calc(96dpi * 2)) { div { color: red; } } "
                + "@media (min-color: calc(4 + 4)) { div { color: blue; } } "
                + "@media (aspect-ratio: calc(8 * 2) / calc(4 * 2)) { div { color: green; } }", null);
        assertEquals("There are three media rules", 3, ss.size());

        MediaSpec spec = new MediaSpec("screen"); // resolution=96dpi, color=8, width=1100, height=850
        assertFalse("96dpi does not match min-resolution: calc(96dpi * 2)",
                spec.matchesOneOf(((RuleMedia) ss.get(0)).getMediaQueries()));
        spec.setResolution(192f);
        assertTrue("192dpi matches min-resolution: calc(96dpi * 2)",
                spec.matchesOneOf(((RuleMedia) ss.get(0)).getMediaQueries()));

        assertTrue("color=8 matches min-color: calc(4 + 4)",
                spec.matchesOneOf(((RuleMedia) ss.get(1)).getMediaQueries()));
        spec.setColor(7);
        assertFalse("color=7 does not match min-color: calc(4 + 4)",
                spec.matchesOneOf(((RuleMedia) ss.get(1)).getMediaQueries()));

        spec.setDimensions(1600f, 800f);
        assertTrue("1600x800 matches aspect-ratio: calc(8 * 2) / calc(4 * 2)",
                spec.matchesOneOf(((RuleMedia) ss.get(2)).getMediaQueries()));
        spec.setDimensions(1000f, 800f);
        assertFalse("1000x800 does not match aspect-ratio: calc(8 * 2) / calc(4 * 2)",
                spec.matchesOneOf(((RuleMedia) ss.get(2)).getMediaQueries()));
    }
}
