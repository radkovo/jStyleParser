package cz.vutbr.web.domassign;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import cz.vutbr.web.css.CSSException;
import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.CustomProperties;
import cz.vutbr.web.css.Declaration;
import cz.vutbr.web.css.ElementMatcher;
import cz.vutbr.web.css.MatchCondition;
import cz.vutbr.web.css.MediaSpec;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.Selector;
import cz.vutbr.web.css.Selector.PseudoElementType;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.css.TermColor;
import cz.vutbr.web.css.TermFactory;
import cz.vutbr.web.css.TermLength;
import cz.vutbr.web.csskit.ElementMatcherSafeCI;
import cz.vutbr.web.csskit.ElementMatcherSafeCS;
import cz.vutbr.web.csskit.ElementMatcherSafeStd;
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
        final String css = "div.a, div.b, div.c, div.d, .x div, .y div { color: #123456; }\n"
                + "div.shared#hero, .x div, .y .shared { margin-top: 5px; }\n";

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
    public void testSingleMostSelectiveBucketClassification() throws IOException, CSSException, SAXException {
        final String css = "div.foo#bar { color: #111111; }\n"
                + "*.helper { color: #222222; }\n"
                + "div.rare { color: #333333; }\n"
                + "*#special { color: #444444; }\n"
                + "*.wrap * { font-style: italic; }\n"
                + ".multi-a.multi-b { font-weight: bold; }\n";

        final StyleSheet sheet = CSSFactory.parseString(css, null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, SCREEN);

        assertNull("Neither div.foo#bar nor div.rare should be indexed under ELEMENT 'div'",
                holder.get(HolderItem.ELEMENT, "div"));
        assertNull("div.foo#bar should be indexed only under ID 'bar', not CLASS 'foo'",
                holder.get(HolderItem.CLASS, "foo"));
        assertNull(".multi-a.multi-b should be indexed only under CLASS 'multi-b'",
                holder.get(HolderItem.CLASS, "multi-a"));

        assertEquals(1, holder.get(HolderItem.ID, "bar").size());
        assertEquals(1, holder.get(HolderItem.ID, "special").size());
        assertEquals(1, holder.get(HolderItem.CLASS, "helper").size());
        assertEquals(1, holder.get(HolderItem.CLASS, "rare").size());
        assertEquals(1, holder.get(HolderItem.CLASS, "multi-b").size());
        assertEquals("Only '*.wrap *' should be indexed in OTHER", 1, holder.get(HolderItem.OTHER, null).size());

        final Document doc = parseHtml(
                "<!DOCTYPE html><html><body>"
                        + "<div class=\"wrap\">"
                        + "<div id=\"bar\">bar</div>"
                        + "<div id=\"rare-el\">rare</div>"
                        + "<span id=\"helper-el\" class=\"helper\">helper</span>"
                        + "<p id=\"special\">special</p>"
                        + "<em id=\"multi-el\" class=\"multi-a multi-b\">multi</em>"
                        + "<div id=\"mixed-id\" class=\"Rare\">mixed</div>"
                        + "</div></body></html>");
        final ElementMap elements = new ElementMap(doc);
        final Element bar = elements.getElementById("bar");
        final Element rareEl = elements.getElementById("rare-el");
        final Element helperEl = elements.getElementById("helper-el");
        final Element special = elements.getElementById("special");
        final Element multiEl = elements.getElementById("multi-el");
        final Element mixedId = elements.getElementById("mixed-id");

        // Exercise tab-separated classes via DOM API
        bar.setAttribute("class", "alpha\tfoo");
        rareEl.setAttribute("class", "foo\trare");

        final ElementMatcher[] matchers = {
            new ElementMatcherSafeCS(),
            new ElementMatcherSafeStd(),
            new ElementMatcherSafeCI()
        };
        final ElementMatcher prevMatcher = CSSFactory.getElementMatcher();
        try {
            for (final ElementMatcher m : matchers) {
                CSSFactory.registerElementMatcher(m);
                final Analyzer analyzer = new Analyzer(sheets);
                analyzer.registerElementMatcher(m);
                final StyleMap map = analyzer.evaluateDOM(doc, SCREEN, false);
                final String name = m.getClass().getSimpleName();

                assertEquals(name + " div.foo#bar", tf.createColor(0x11, 0x11, 0x11),
                        map.get(bar).getValue(TermColor.class, "color"));
                assertEquals(name + " div.rare (tab-separated)", tf.createColor(0x33, 0x33, 0x33),
                        map.get(rareEl).getValue(TermColor.class, "color"));
                assertEquals(name + " *.helper", tf.createColor(0x22, 0x22, 0x22),
                        map.get(helperEl).getValue(TermColor.class, "color"));
                assertEquals(name + " *#special", tf.createColor(0x44, 0x44, 0x44),
                        map.get(special).getValue(TermColor.class, "color"));
                assertEquals(name + " .multi-a.multi-b", "bold",
                        map.get(multiEl).getProperty("font-weight").toString().toLowerCase());
                assertEquals(name + " *.wrap *", "italic",
                        map.get(bar).getProperty("font-style").toString().toLowerCase());

                if (m instanceof ElementMatcherSafeCI) {
                    assertEquals(name + " case-insensitive .Rare", tf.createColor(0x33, 0x33, 0x33),
                            map.get(mixedId).getValue(TermColor.class, "color"));
                } else {
                    assertNull(name + " case-sensitive .Rare",
                            map.get(mixedId).getValue(TermColor.class, "color"));
                }
            }
        } finally {
            CSSFactory.registerElementMatcher(prevMatcher);
        }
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

    @Test
    public void testPseudoElementEarlyFilterInComputeDeclarations() throws IOException, CSSException, SAXException {
        final String css = ".normal-only .child { color: red; }\n"
                + ".before-only .child::before { content: \"B\"; color: blue; }\n"
                + ".after-only .child::after { content: \"A\"; color: green; }\n"
                + ".parent .child { font-weight: bold; }\n"
                + ".parent .child::before { font-style: italic; }\n"
                + ".parent .child::after { text-decoration: underline; }\n";

        final StyleSheet sheet = CSSFactory.parseString(css, null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, SCREEN);

        final Document doc = parseHtml(
                "<!DOCTYPE html><html><body>"
                        + "<div class=\"parent normal-only before-only after-only\">"
                        + "<span id=\"child\" class=\"child\">hi</span>"
                        + "</div></body></html>");
        final Element child = new ElementMap(doc).getElementById("child");
        assertNotNull(child);

        final OrderedRule[] applicable = AnalyzerUtil.getApplicableRules(child, holder, null);
        final MatchCondition matchCond = CSSFactory.getDefaultMatchCondition();
        final RecordingElementMatcher matcher = new RecordingElementMatcher(CSSFactory.getElementMatcher());

        // 1. pseudo == null: skips ::before and ::after selectors before matchSelector()
        matcher.reset();
        final NodeData normalData = AnalyzerUtil.getElementStyle(child, null, matcher, matchCond, applicable);
        assertEquals(tf.createColor(255, 0, 0), normalData.getValue(TermColor.class, "color"));
        assertEquals("bold", normalData.getProperty("font-weight").toString().toLowerCase());
        assertNull(normalData.getProperty("content"));
        assertNull(normalData.getProperty("font-style"));
        assertNull(normalData.getProperty("text-decoration"));
        assertTrue(matcher.recordedClasses.contains("normal-only"));
        assertFalse(matcher.recordedClasses.contains("before-only"));
        assertFalse(matcher.recordedClasses.contains("after-only"));

        // 2. pseudo == BEFORE: skips normal and ::after selectors before matchSelector()
        matcher.reset();
        final NodeData beforeData = AnalyzerUtil.getElementStyle(child, PseudoElementType.BEFORE, matcher, matchCond, applicable);
        assertEquals(tf.createColor(0, 0, 255), beforeData.getValue(TermColor.class, "color"));
        assertEquals("italic", beforeData.getProperty("font-style").toString().toLowerCase());
        assertNotNull(beforeData.getProperty("content"));
        assertNull(beforeData.getProperty("font-weight"));
        assertNull(beforeData.getProperty("text-decoration"));
        assertTrue(matcher.recordedClasses.contains("before-only"));
        assertFalse(matcher.recordedClasses.contains("normal-only"));
        assertFalse(matcher.recordedClasses.contains("after-only"));

        // 3. pseudo == AFTER: skips normal and ::before selectors before matchSelector()
        matcher.reset();
        final NodeData afterData = AnalyzerUtil.getElementStyle(child, PseudoElementType.AFTER, matcher, matchCond, applicable);
        assertEquals(tf.createColor(0, 128, 0), afterData.getValue(TermColor.class, "color"));
        assertEquals("underline", afterData.getProperty("text-decoration").toString().toLowerCase());
        assertNotNull(afterData.getProperty("content"));
        assertNull(afterData.getProperty("font-weight"));
        assertNull(afterData.getProperty("font-style"));
        assertTrue(matcher.recordedClasses.contains("after-only"));
        assertFalse(matcher.recordedClasses.contains("normal-only"));
        assertFalse(matcher.recordedClasses.contains("before-only"));
    }

    @Test
    public void testGetApplicableRulesUsesProvidedElementMatcher() throws IOException, CSSException, SAXException {
        final String css = "#target { color: #111111; }\n"
                + ".cls { background-color: #222222; }\n"
                + "span { font-weight: bold; }\n"
                + "* { font-style: italic; }\n";

        final StyleSheet sheet = CSSFactory.parseString(css, null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, SCREEN);

        final Document doc = parseHtml(
                "<!DOCTYPE html><html><body>"
                        + "<div class=\"parent\"><span id=\"target\" class=\"cls\">hi</span></div>"
                        + "</body></html>");
        final Element target = new ElementMap(doc).getElementById("target");
        assertNotNull(target);

        final ElementMatcher prevMatcher = CSSFactory.getElementMatcher();
        final RecordingElementMatcher globalMatcher = new RecordingElementMatcher(prevMatcher);
        final RecordingElementMatcher customMatcher = new RecordingElementMatcher(prevMatcher);
        try {
            CSSFactory.registerElementMatcher(globalMatcher);

            // 1. 4-arg getApplicableRules(Element, Holder, RuleSet[], ElementMatcher)
            globalMatcher.reset();
            customMatcher.reset();
            final OrderedRule[] rules1 = AnalyzerUtil.getApplicableRules(target, holder, null, customMatcher);
            assertEquals(4, rules1.length);
            assertEquals(1, customMatcher.elementClassesCalls);
            assertEquals(1, customMatcher.elementIDCalls);
            assertEquals(1, customMatcher.elementNameCalls);
            assertEquals(0, globalMatcher.elementClassesCalls);
            assertEquals(0, globalMatcher.elementIDCalls);
            assertEquals(0, globalMatcher.elementNameCalls);

            // 2. 4-arg getApplicableRules(List<StyleSheet>, Element, MediaSpec, ElementMatcher)
            globalMatcher.reset();
            customMatcher.reset();
            final OrderedRule[] rules2 = AnalyzerUtil.getApplicableRules(sheets, target, SCREEN, customMatcher);
            assertEquals(4, rules2.length);
            assertEquals(1, customMatcher.elementClassesCalls);
            assertEquals(1, customMatcher.elementIDCalls);
            assertEquals(1, customMatcher.elementNameCalls);
            assertEquals(0, globalMatcher.elementClassesCalls);
            assertEquals(0, globalMatcher.elementIDCalls);
            assertEquals(0, globalMatcher.elementNameCalls);

            // 3. 4-arg getApplicableRules(..., null) falls back to CSSFactory.getElementMatcher()
            globalMatcher.reset();
            customMatcher.reset();
            final OrderedRule[] rules3 = AnalyzerUtil.getApplicableRules(target, holder, null, null);
            assertEquals(4, rules3.length);
            assertEquals(1, globalMatcher.elementClassesCalls);
            assertEquals(1, globalMatcher.elementIDCalls);
            assertEquals(1, globalMatcher.elementNameCalls);
            assertEquals(0, customMatcher.elementClassesCalls);
            assertEquals(0, customMatcher.elementIDCalls);
            assertEquals(0, customMatcher.elementNameCalls);

            // 4. 3-arg getApplicableRules(Element, Holder, RuleSet[]) delegates to CSSFactory.getElementMatcher()
            globalMatcher.reset();
            customMatcher.reset();
            final OrderedRule[] rules4 = AnalyzerUtil.getApplicableRules(target, holder, null);
            assertEquals(4, rules4.length);
            assertEquals(1, globalMatcher.elementClassesCalls);
            assertEquals(1, globalMatcher.elementIDCalls);
            assertEquals(1, globalMatcher.elementNameCalls);
            assertEquals(0, customMatcher.elementClassesCalls);
            assertEquals(0, customMatcher.elementIDCalls);
            assertEquals(0, customMatcher.elementNameCalls);

            // 5. DirectAnalyzer uses its registered ElementMatcher for getApplicableRules()
            final DirectAnalyzer direct = new DirectAnalyzer(sheets);
            direct.registerElementMatcher(customMatcher);

            globalMatcher.reset();
            customMatcher.reset();
            final NodeData d1 = direct.getElementStyle(target, null, SCREEN);
            assertEquals(tf.createColor(0x11, 0x11, 0x11), d1.getValue(TermColor.class, "color"));
            assertEquals(tf.createColor(0x22, 0x22, 0x22), d1.getValue(TermColor.class, "background-color"));
            assertEquals("bold", d1.getProperty("font-weight").toString().toLowerCase());
            assertEquals("italic", d1.getProperty("font-style").toString().toLowerCase());
            assertTrue(customMatcher.elementClassesCalls > 0);
            assertTrue(customMatcher.elementIDCalls > 0);
            assertTrue(customMatcher.elementNameCalls > 0);
            assertEquals(0, globalMatcher.elementClassesCalls);
            assertEquals(0, globalMatcher.elementIDCalls);
            assertEquals(0, globalMatcher.elementNameCalls);

            globalMatcher.reset();
            customMatcher.reset();
            final NodeData d2 = direct.getElementStyle(target, null, SCREEN, CustomProperties.EMPTY);
            assertEquals(tf.createColor(0x11, 0x11, 0x11), d2.getValue(TermColor.class, "color"));
            assertEquals(tf.createColor(0x22, 0x22, 0x22), d2.getValue(TermColor.class, "background-color"));
            assertEquals("bold", d2.getProperty("font-weight").toString().toLowerCase());
            assertEquals("italic", d2.getProperty("font-style").toString().toLowerCase());
            assertEquals(1, customMatcher.elementClassesCalls);
            assertEquals(1, customMatcher.elementIDCalls);
            assertEquals(1, customMatcher.elementNameCalls);
            assertEquals(0, globalMatcher.elementClassesCalls);
            assertEquals(0, globalMatcher.elementIDCalls);
            assertEquals(0, globalMatcher.elementNameCalls);
        } finally {
            CSSFactory.registerElementMatcher(prevMatcher);
        }
    }

    private static final class RecordingElementMatcher implements ElementMatcher {
        private final ElementMatcher delegate;
        final Set<String> recordedClasses = new HashSet<>();
        int elementClassesCalls;
        int elementIDCalls;
        int elementNameCalls;

        RecordingElementMatcher(final ElementMatcher delegate) {
            this.delegate = delegate;
        }

        void reset() {
            recordedClasses.clear();
            elementClassesCalls = 0;
            elementIDCalls = 0;
            elementNameCalls = 0;
        }

        @Override
        public String getAttribute(Element e, String name) {
            return delegate.getAttribute(e, name);
        }

        @Override
        public Collection<String> elementClasses(Element e) {
            elementClassesCalls++;
            return delegate.elementClasses(e);
        }

        @Override
        public boolean matchesClass(Element e, String className) {
            recordedClasses.add(className);
            return delegate.matchesClass(e, className);
        }

        @Override
        public String elementID(Element e) {
            elementIDCalls++;
            return delegate.elementID(e);
        }

        @Override
        public boolean matchesID(Element e, String id) {
            return delegate.matchesID(e, id);
        }

        @Override
        public String elementName(Element e) {
            elementNameCalls++;
            return delegate.elementName(e);
        }

        @Override
        public boolean matchesName(Element e, String name) {
            return delegate.matchesName(e, name);
        }

        @Override
        public boolean matchesAttribute(Element e, String name, String value, Selector.Operator o) {
            return delegate.matchesAttribute(e, name, value, o);
        }
    }
}
