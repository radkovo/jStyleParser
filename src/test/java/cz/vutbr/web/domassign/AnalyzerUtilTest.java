package cz.vutbr.web.domassign;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import cz.vutbr.web.css.CSSException;
import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.Declaration;
import cz.vutbr.web.css.ElementMatcher;
import cz.vutbr.web.css.MatchCondition;
import cz.vutbr.web.css.MediaSpec;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.css.TermColor;
import cz.vutbr.web.css.TermFactory;
import cz.vutbr.web.css.TermLength;
import cz.vutbr.web.domassign.Analyzer.Holder;
import cz.vutbr.web.domassign.Analyzer.HolderItem;
import cz.vutbr.web.domassign.Analyzer.OrderedRule;
import test.DOMSource;
import test.ElementMap;

public class AnalyzerUtilTest {

    private static final TermFactory tf = CSSFactory.getTermFactory();
    private static final MediaSpec SCREEN = new MediaSpec("screen");

    private static Document parseHtml(final String html) throws SAXException, IOException {
        return new DOMSource(new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8))).parse();
    }

    private static int countProperty(final List<Declaration> decls, final String property) {
        int count = 0;
        for (final Declaration d : decls) {
            if (property.equals(d.getProperty())) {
                count++;
            }
        }
        return count;
    }

    private static void assertNoDuplicateRuleSets(final OrderedRule[] applicable) {
        final Set<RuleSet> seen = Collections.newSetFromMap(new IdentityHashMap<RuleSet, Boolean>());
        for (final OrderedRule orule : applicable) {
            assertTrue("Duplicate RuleSet in applicable rules: " + orule.getRule(), seen.add(orule.getRule()));
        }
    }

    @Test
    public void testMultiWildcardRuleDeduplication() throws IOException, CSSException, SAXException {
        final StringBuilder css = new StringBuilder();
        css.append(".s0 * { color: red; }\n");
        for (int i = 0; i < 100; i++) {
            if (i > 0) {
                css.append(", ");
            }
            css.append(".s").append(i).append(".s").append(i)
               .append(", .s").append(i).append(" *");
        }
        css.append(" { color: green; font-weight: bold; }\n");
        css.append(".s1 * { color: purple; }\n");
        css.append("* { font-style: italic; }\n");

        final StyleSheet sheet = CSSFactory.parseString(css.toString(), null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, SCREEN);

        final List<OrderedRule> otherRules = holder.get(HolderItem.OTHER, null);
        assertEquals("OTHER should contain exactly one OrderedRule per wildcard RuleSet", 4, otherRules.size());

        final Document doc = parseHtml(
                "<!DOCTYPE html><html><body>"
                        + "<div class=\"s0\"><span id=\"in-s0\">a</span></div>"
                        + "<div class=\"s1\"><span id=\"in-s1\">b</span></div>"
                        + "<div><span id=\"outside\">c</span></div>"
                        + "</body></html>");
        final ElementMap elements = new ElementMap(doc);
        final Element inS0 = elements.getElementById("in-s0");
        final Element inS1 = elements.getElementById("in-s1");
        final Element outside = elements.getElementById("outside");
        assertNotNull(inS0);
        assertNotNull(inS1);
        assertNotNull(outside);

        final ElementMatcher matcher = CSSFactory.getElementMatcher();
        final MatchCondition matchCond = CSSFactory.getDefaultMatchCondition();

        final OrderedRule[] appS0 = AnalyzerUtil.getApplicableRules(inS0, holder, null);
        final OrderedRule[] appS1 = AnalyzerUtil.getApplicableRules(inS1, holder, null);
        final OrderedRule[] appOut = AnalyzerUtil.getApplicableRules(outside, holder, null);

        assertNoDuplicateRuleSets(appS0);
        assertNoDuplicateRuleSets(appS1);
        assertNoDuplicateRuleSets(appOut);

        final List<Declaration> declsS0 = AnalyzerUtil.computeDeclarations(inS0, null, appS0, matcher, matchCond);
        assertEquals("font-weight should be emitted exactly once", 1, countProperty(declsS0, "font-weight"));
        assertEquals("color should come from preceding and 200-selector rule once each", 2, countProperty(declsS0, "color"));

        final StyleMap map = new Analyzer(sheets).evaluateDOM(doc, SCREEN, false);

        // Element inside .s0: 200-selector rule overrides preceding .s0 *
        final NodeData utilS0 = AnalyzerUtil.getElementStyle(inS0, null, matcher, matchCond, appS0);
        final NodeData anaS0 = map.get(inS0);
        assertEquals(tf.createColor(0, 128, 0), utilS0.getValue(TermColor.class, "color"));
        assertEquals(tf.createColor(0, 128, 0), anaS0.getValue(TermColor.class, "color"));
        assertEquals("bold", utilS0.getProperty("font-weight").toString().toLowerCase());
        assertEquals("bold", anaS0.getProperty("font-weight").toString().toLowerCase());
        assertEquals("italic", utilS0.getProperty("font-style").toString().toLowerCase());
        assertEquals("italic", anaS0.getProperty("font-style").toString().toLowerCase());

        // Element inside .s1: following .s1 * overrides 200-selector rule
        final NodeData utilS1 = AnalyzerUtil.getElementStyle(inS1, null, matcher, matchCond, appS1);
        final NodeData anaS1 = map.get(inS1);
        assertEquals(tf.createColor(128, 0, 128), utilS1.getValue(TermColor.class, "color"));
        assertEquals(tf.createColor(128, 0, 128), anaS1.getValue(TermColor.class, "color"));
        assertEquals("bold", utilS1.getProperty("font-weight").toString().toLowerCase());
        assertEquals("bold", anaS1.getProperty("font-weight").toString().toLowerCase());
        assertEquals("italic", utilS1.getProperty("font-style").toString().toLowerCase());
        assertEquals("italic", anaS1.getProperty("font-style").toString().toLowerCase());
    }

    @Test
    public void testSharedBucketAndMultiBucketDeduplication() throws IOException, CSSException, SAXException {
        final String css = "div.a, div.b, div.c, div.d { color: #123456; }\n"
                + "div.shared#hero { margin-top: 5px; }\n";

        final StyleSheet sheet = CSSFactory.parseString(css, null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, SCREEN);

        final List<OrderedRule> divRules = holder.get(HolderItem.ELEMENT, "div");
        assertEquals("ELEMENT 'div' bucket should contain one OrderedRule per RuleSet", 2, divRules.size());

        final OrderedRule heroFromElement = divRules.get(1);
        final List<OrderedRule> sharedClassRules = holder.get(HolderItem.CLASS, "shared");
        final List<OrderedRule> heroIdRules = holder.get(HolderItem.ID, "hero");
        assertEquals(1, sharedClassRules.size());
        assertEquals(1, heroIdRules.size());
        assertSame(heroFromElement, sharedClassRules.get(0));
        assertSame(heroFromElement, heroIdRules.get(0));

        final Document doc = parseHtml(
                "<!DOCTYPE html><html><body><div id=\"hero\" class=\"shared a b\">x</div></body></html>");
        final Element heroDiv = new ElementMap(doc).getElementById("hero");
        assertNotNull(heroDiv);

        final OrderedRule[] applicable = AnalyzerUtil.getApplicableRules(heroDiv, holder, null);
        assertEquals(2, applicable.length);
        assertNoDuplicateRuleSets(applicable);

        final ElementMatcher matcher = CSSFactory.getElementMatcher();
        final MatchCondition matchCond = CSSFactory.getDefaultMatchCondition();
        final List<Declaration> decls = AnalyzerUtil.computeDeclarations(heroDiv, null, applicable, matcher, matchCond);
        // One color declaration per matching selector (div.a and div.b) in the single deduplicated RuleSet
        assertEquals(2, countProperty(decls, "color"));
        assertEquals(1, countProperty(decls, "margin-top"));

        final NodeData data = AnalyzerUtil.getElementStyle(heroDiv, null, matcher, matchCond, applicable);
        assertEquals(tf.createColor(0x12, 0x34, 0x56), data.getValue(TermColor.class, "color"));
        assertEquals(tf.createLength(5f, TermLength.Unit.px), data.getValue(TermLength.class, "margin-top"));
    }

    @Test
    public void testDeduplicationInsideMediaAndLayerBlocks() throws IOException, CSSException, SAXException {
        final String css = "@layer base, theme;\n"
                + "@layer base {\n"
                + "  .a *, .b *, .c * { color: red; background-color: yellow !important; }\n"
                + "}\n"
                + "@media screen {\n"
                + "  @layer theme {\n"
                + "    .a *, .b *, .c * { color: blue; background-color: orange !important; }\n"
                + "  }\n"
                + "}\n"
                + "@media print {\n"
                + "  @layer theme {\n"
                + "    .a *, .b *, .c * { color: black; }\n"
                + "  }\n"
                + "}\n"
                + ".a *, .b *, .c * { font-style: italic; }\n";

        final StyleSheet sheet = CSSFactory.parseString(css, null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, SCREEN);

        final List<OrderedRule> otherRules = holder.get(HolderItem.OTHER, null);
        assertEquals("OTHER should have 1 OrderedRule per matching wildcard RuleSet", 3, otherRules.size());

        final Document doc = parseHtml(
                "<!DOCTYPE html><html><body><div class=\"a\"><span id=\"target\">t</span></div></body></html>");
        final Element target = new ElementMap(doc).getElementById("target");
        assertNotNull(target);

        final OrderedRule[] applicable = AnalyzerUtil.getApplicableRules(target, holder, null);
        assertNoDuplicateRuleSets(applicable);

        final ElementMatcher matcher = CSSFactory.getElementMatcher();
        final MatchCondition matchCond = CSSFactory.getDefaultMatchCondition();
        final NodeData utilData = AnalyzerUtil.getElementStyle(target, null, matcher, matchCond, applicable);
        final NodeData anaData = new Analyzer(sheets).evaluateDOM(doc, SCREEN, false).get(target);

        // Normal: @layer theme beats @layer base
        assertEquals(tf.createColor(0, 0, 255), utilData.getValue(TermColor.class, "color"));
        assertEquals(tf.createColor(0, 0, 255), anaData.getValue(TermColor.class, "color"));
        // !important: @layer base beats @layer theme
        assertEquals(tf.createColor(255, 255, 0), utilData.getValue(TermColor.class, "background-color"));
        assertEquals(tf.createColor(255, 255, 0), anaData.getValue(TermColor.class, "background-color"));
        // Unlayered rule applies
        assertEquals("italic", utilData.getProperty("font-style").toString().toLowerCase());
        assertEquals("italic", anaData.getProperty("font-style").toString().toLowerCase());
    }
}
