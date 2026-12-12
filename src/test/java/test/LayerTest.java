package test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import cz.vutbr.web.css.CSSException;
import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.MediaSpec;
import cz.vutbr.web.css.MediaSpecAll;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.RuleFontFace;
import cz.vutbr.web.css.RuleKeyframes;
import cz.vutbr.web.css.RuleLayer;
import cz.vutbr.web.css.RuleMedia;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.css.TermColor;
import cz.vutbr.web.css.TermFactory;
import cz.vutbr.web.css.TermLength;
import cz.vutbr.web.domassign.Analyzer;
import cz.vutbr.web.domassign.DirectAnalyzer;
import cz.vutbr.web.domassign.StyleMap;

public class LayerTest {

    private static final TermFactory tf = CSSFactory.getTermFactory();

    private static Document parseHtml(String html) throws SAXException, IOException {
        DOMSource ds = new DOMSource(new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
        return ds.parse();
    }

    private static void assertColorBothAnalyzers(StyleSheet ss, Document doc, String id, int r, int g, int b) {
        assertColorBothAnalyzers(Collections.singletonList(ss), doc, new MediaSpec("screen"), id, r, g, b);
    }

    private static void assertColorBothAnalyzers(List<StyleSheet> sheets, Document doc, MediaSpec media,
            String id, int r, int g, int b) {
        ElementMap elements = new ElementMap(doc);
        Element el = elements.getElementById(id);
        assertNotNull("Element #" + id + " must exist", el);

        Analyzer analyzer = new Analyzer(sheets);
        StyleMap map = analyzer.evaluateDOM(doc, media, true);
        NodeData data = map.get(el);
        assertNotNull("Analyzer NodeData for #" + id, data);
        assertEquals("Analyzer color for #" + id, tf.createColor(r, g, b), data.getValue(TermColor.class, "color"));

        DirectAnalyzer direct = new DirectAnalyzer(sheets);
        NodeData directData = direct.getElementStyle(el, null, media);
        assertNotNull("DirectAnalyzer NodeData for #" + id, directData);
        assertEquals("DirectAnalyzer color for #" + id, tf.createColor(r, g, b),
                directData.getValue(TermColor.class, "color"));
    }

    // -------------------------------------------------------------------------
    // Parsing & AST Tests
    // -------------------------------------------------------------------------

    @Test
    public void testLayerStatementAndBlocksAst() throws IOException, CSSException {
        String css = "@layer theme, base, components, utilities;\n"
                + "@layer utilities { .p-4 { padding: 16px; } }\n"
                + "@layer empty {}\n"
                + "@layer { p { color: gray; } }\n";

        StyleSheet ss = CSSFactory.parseString(css, null);
        assertEquals(4, ss.size());

        RuleLayer stmt = (RuleLayer) ss.get(0);
        assertTrue(stmt.isStatement());
        assertFalse(stmt.isAnonymous());
        assertNull(stmt.getName());
        assertEquals(Arrays.asList("theme", "base", "components", "utilities"), stmt.getNames());
        assertEquals(0, stmt.size());

        RuleLayer util = (RuleLayer) ss.get(1);
        assertFalse(util.isStatement());
        assertFalse(util.isAnonymous());
        assertEquals("utilities", util.getName());
        assertEquals(Collections.singletonList("utilities"), util.getNames());
        assertEquals(1, util.size());
        assertTrue(util.get(0) instanceof RuleSet);
        assertEquals(ss, util.get(0).getStyleSheet());

        RuleLayer empty = (RuleLayer) ss.get(2);
        assertFalse(empty.isStatement());
        assertFalse(empty.isAnonymous());
        assertEquals("empty", empty.getName());
        assertEquals(0, empty.size());

        RuleLayer anon = (RuleLayer) ss.get(3);
        assertFalse(anon.isStatement());
        assertTrue(anon.isAnonymous());
        assertNull(anon.getName());
        assertTrue(anon.getNames().isEmpty());
        assertEquals(1, anon.size());
    }

    @Test
    public void testDotNotationEscapedDotAndNestedBlocks() throws IOException, CSSException {
        String css = "@layer framework.utilities { .a { color: red; } }\n"
                + "@layer foo\\.bar { .b { color: blue; } }\n"
                + "@layer outer { @layer inner { .c { color: green; } } }\n";

        StyleSheet ss = CSSFactory.parseString(css, null);
        assertEquals(3, ss.size());

        RuleLayer dotted = (RuleLayer) ss.get(0);
        assertEquals("framework.utilities", dotted.getName());
        assertEquals(Collections.singletonList(Arrays.asList("framework", "utilities")),
                dotted.getLayerNameSegments());

        RuleLayer escaped = (RuleLayer) ss.get(1);
        assertEquals(1, escaped.getLayerNameSegments().size());
        assertEquals(Collections.singletonList("foo.bar"), escaped.getLayerNameSegments().get(0));

        RuleLayer outer = (RuleLayer) ss.get(2);
        assertEquals("outer", outer.getName());
        assertEquals(1, outer.size());
        assertTrue(outer.get(0) instanceof RuleLayer);
        RuleLayer inner = (RuleLayer) outer.get(0);
        assertEquals("inner", inner.getName());
        assertEquals(1, inner.size());
        assertEquals(ss, inner.get(0).getStyleSheet());
    }

    @Test
    public void testMediaAndAtRulesInsideAndAroundLayer() throws IOException, CSSException {
        String css = "@layer utilities {\n"
                + "  @media (min-width: 768px) { .md\\:p-4 { color: red; } }\n"
                + "  @keyframes spin { from { opacity: 0; } to { opacity: 1; } }\n"
                + "  @font-face { font-family: 'TestFont'; src: url('test.woff2'); }\n"
                + "  @supports (display: grid) { .grid { display: grid; } }\n"
                + "  p { color: blue; }\n"
                + "}\n"
                + "@media screen {\n"
                + "  @layer base { span { color: green; } }\n"
                + "  @media (min-width: 500px) { em { color: black; } }\n"
                + "}\n";

        StyleSheet ss = CSSFactory.parseString(css, null);
        assertEquals(2, ss.size());

        RuleLayer utils = (RuleLayer) ss.get(0);
        assertEquals(4, utils.size());
        assertTrue(utils.get(0) instanceof RuleMedia);
        assertTrue(utils.get(1) instanceof RuleKeyframes);
        assertTrue(utils.get(2) instanceof RuleFontFace);
        assertTrue(utils.get(3) instanceof RuleSet);

        RuleMedia screen = (RuleMedia) ss.get(1);
        assertEquals(2, screen.size());
        assertTrue(screen.get(0) instanceof RuleLayer);
        assertTrue(screen.get(1) instanceof RuleMedia);
        RuleLayer innerBase = (RuleLayer) screen.get(0);
        assertEquals("base", innerBase.getName());
        assertEquals(ss, innerBase.get(0).getStyleSheet());
    }

    @Test
    public void testPrettyOutput() throws IOException, CSSException {
        String css = "@layer base, utilities;\n"
                + "@layer utilities { p { color: red; } }\n"
                + "@layer { div { color: blue; } }\n";
        StyleSheet ss = CSSFactory.parseString(css, null);
        assertEquals(3, ss.size());

        assertEquals("@layer base, utilities;\n", ss.get(0).toString());
        String namedOut = ss.get(1).toString();
        assertTrue(namedOut.startsWith("@layer utilities {\n"));
        assertTrue(namedOut.contains("\tp {\n"));
        assertTrue(namedOut.endsWith("}\n"));

        String anonOut = ss.get(2).toString();
        assertTrue(anonOut.startsWith("@layer {\n"));
        assertTrue(anonOut.contains("\tdiv {\n"));
        assertTrue(anonOut.endsWith("}\n"));
    }

    // -------------------------------------------------------------------------
    // Invalid Syntax & Error Recovery
    // -------------------------------------------------------------------------

    @Test
    public void testInvalidLayerSyntaxAndRecovery() throws IOException, CSSException {
        // Empty statement
        assertEquals(0, CSSFactory.parseString("@layer;", null).size());
        // Comma-separated block
        assertEquals(0, CSSFactory.parseString("@layer a, b { p { color: red; } }", null).size());
        // CSS-wide keywords disallowed in layer names
        assertEquals(0, CSSFactory.parseString("@layer initial { p { color: red; } }", null).size());
        assertEquals(0, CSSFactory.parseString("@layer a, unset, b;", null).size());
        assertEquals(0, CSSFactory.parseString("@layer revert-layer { p { color: red; } }", null).size());
        assertEquals(0, CSSFactory.parseString("@layer foo.inherit { p { color: red; } }", null).size());

        // Recovery before valid rule
        StyleSheet ss1 = CSSFactory.parseString("@layer 123 { p { color: red; } } div { color: green; }", null);
        assertEquals(1, ss1.size());
        assertTrue(ss1.get(0) instanceof RuleSet);

        StyleSheet ss2 = CSSFactory.parseString("@layer a .b { p { color: red; } } div { color: green; }", null);
        assertEquals(1, ss2.size());
        assertTrue(ss2.get(0) instanceof RuleSet);

        // Nested invalid @layer inside valid @layer and inside @media
        StyleSheet ss3 = CSSFactory.parseString(
                "@layer outer { @layer 123 { p { color: red; } } div { color: green; } }", null);
        assertEquals(1, ss3.size());
        RuleLayer outer = (RuleLayer) ss3.get(0);
        assertEquals(1, outer.size());
        assertTrue(outer.get(0) instanceof RuleSet);

        StyleSheet ss4 = CSSFactory.parseString(
                "@media screen { @layer 123 { p { color: red; } } div { color: green; } }", null);
        assertEquals(1, ss4.size());
        RuleMedia rm = (RuleMedia) ss4.get(0);
        assertEquals(1, rm.size());
        assertTrue(rm.get(0) instanceof RuleSet);

        // @import inside @layer or after @layer block must be ignored
        StyleSheet ss5 = CSSFactory.parseString(
                "@layer utilities { @import 'data:text/css,p{color:red}'; div { color: green; } }\n"
                        + "@import 'data:text/css,span{color:blue}';",
                new URL("https://example.com/"));
        assertEquals(1, ss5.size());
        RuleLayer u = (RuleLayer) ss5.get(0);
        assertEquals(1, u.size());
        assertTrue(u.get(0) instanceof RuleSet);

        // Invalid @import layer() (empty) and layer(123) must be ignored while preserving following rules
        StyleSheet ss6 = CSSFactory.parseString(
                "@import 'data:text/css,p{color:red}' layer();\n"
                        + "@import 'data:text/css,span{color:blue}' layer(123);\n"
                        + "div { color: green; }",
                new URL("https://example.com/"));
        assertEquals(1, ss6.size());
        assertTrue(ss6.get(0) instanceof RuleSet);
    }

    // -------------------------------------------------------------------------
    // Cascade Semantics
    // -------------------------------------------------------------------------

    @Test
    public void testTailwindLayerOrderingOverridesSpecificity() throws IOException, CSSException, SAXException {
        String css = "@layer theme, base, components, utilities;\n"
                + "@layer utilities { .p-4 { color: rgb(0, 128, 0); padding: 16px; } }\n"
                + "@layer components { #card .title.p-4 { color: rgb(0, 0, 255); padding: 8px; } }\n"
                + "@layer base { #card div.title { color: rgb(255, 0, 0); padding: 4px; } }\n";

        Document doc = parseHtml(
                "<div id='card'><div id='target' class='title p-4'>Hello</div></div>");
        StyleSheet ss = CSSFactory.parseString(css, null);

        assertColorBothAnalyzers(ss, doc, "target", 0, 128, 0);

        ElementMap elements = new ElementMap(doc);
        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);
        NodeData data = map.get(elements.getElementById("target"));
        assertEquals(Float.valueOf(16f), data.getValue(TermLength.class, "padding-top").getValue());
    }

    @Test
    public void testUnlayeredBeatsLayeredNormal() throws IOException, CSSException, SAXException {
        Document doc = parseHtml("<div><p id='target' class='special'>Text</p></div>");
        String css = "@layer utilities { #target.special { color: rgb(255, 0, 0); } }\n"
                + "p { color: rgb(0, 0, 255); }\n"
                + "@layer override { #target.special { color: rgb(0, 128, 0); } }\n";
        StyleSheet ss = CSSFactory.parseString(css, null);

        assertColorBothAnalyzers(ss, doc, "target", 0, 0, 255);
    }

    @Test
    public void testImportantInversionAcrossLayersAndUnlayered() throws IOException, CSSException, SAXException {
        String css = "@layer base, components, utilities;\n"
                + "@layer utilities { #a { color: rgb(0, 0, 255) !important; } }\n"
                + "@layer components { .x { color: rgb(0, 128, 0) !important; } }\n"
                + "@layer base { div { color: rgb(255, 0, 0) !important; } }\n"
                + "#a { color: rgb(10, 10, 10) !important; }\n"
                // Second element without base !important: components !important beats utilities !important & unlayered !important
                + "@layer utilities { #b { color: rgb(0, 0, 255) !important; } }\n"
                + "@layer components { .y { color: rgb(0, 128, 0) !important; } }\n"
                + "#b { color: rgb(10, 10, 10) !important; }\n"
                // Third element with only utilities !important vs unlayered !important: utilities !important wins
                + "@layer utilities { #c { color: rgb(0, 0, 255) !important; } }\n"
                + "#c { color: rgb(10, 10, 10) !important; }\n";

        Document doc = parseHtml(
                "<div id='a' class='x'>A</div>"
                        + "<p id='b' class='y'>B</p>"
                        + "<span id='c'>C</span>");
        StyleSheet ss = CSSFactory.parseString(css, null);

        assertColorBothAnalyzers(ss, doc, "a", 255, 0, 0);
        assertColorBothAnalyzers(ss, doc, "b", 0, 128, 0);
        assertColorBothAnalyzers(ss, doc, "c", 0, 0, 255);
    }

    @Test
    public void testInlineStyleBeatsLayeredAndUnlayered() throws IOException, CSSException, SAXException {
        String html = "<head><style>\n"
                + "@layer base, utilities;\n"
                + "@layer base { #n { color: rgb(255, 0, 0); } }\n"
                + "@layer utilities { #n { color: rgb(0, 128, 0); } }\n"
                + "#n { color: rgb(0, 0, 255); }\n"
                + "@layer base { #imp { color: rgb(255, 0, 0) !important; } }\n"
                + "#imp { color: rgb(0, 0, 255) !important; }\n"
                + "</style></head><body>\n"
                + "<div id='n' style='color: rgb(12, 34, 56);'>Normal inline</div>\n"
                + "<div id='imp' style='color: rgb(65, 43, 21) !important;'>Important inline</div>\n"
                + "</body>";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleMap map = CSSFactory.assignDOM(doc, null, new URL("https://example.com/"), "screen", true);

        assertEquals(tf.createColor(12, 34, 56),
                map.get(elements.getElementById("n")).getValue(TermColor.class, "color"));
        assertEquals(tf.createColor(65, 43, 21),
                map.get(elements.getElementById("imp")).getValue(TermColor.class, "color"));
    }

    @Test
    public void testSameLayerSpecificityAndSourceOrder() throws IOException, CSSException, SAXException {
        String css = "@layer utilities {\n"
                + "  #spec { color: rgb(255, 0, 0); }\n"
                + "  .low { color: rgb(0, 0, 255); }\n"
                + "  .same { color: rgb(10, 20, 30); }\n"
                + "}\n"
                + "@layer utilities {\n"
                + "  .same { color: rgb(40, 50, 60); }\n"
                + "}\n";

        Document doc = parseHtml(
                "<div id='spec' class='low'>S</div>"
                        + "<div id='ord' class='same'>O</div>");
        StyleSheet ss = CSSFactory.parseString(css, null);

        assertColorBothAnalyzers(ss, doc, "spec", 255, 0, 0);
        assertColorBothAnalyzers(ss, doc, "ord", 40, 50, 60);
    }

    @Test
    public void testSublayerOrderingAndImportantInversion() throws IOException, CSSException, SAXException {
        // outer1.sub declared AFTER outer1 direct rule still has lower normal priority than outer1 direct,
        // and both are below outer2.sub and outer2 direct.
        String css = "@layer outer1 {\n"
                + "  #a { color: rgb(0, 128, 0); }\n"
                + "  #imp { color: rgb(0, 128, 0) !important; }\n"
                + "}\n"
                + "@layer outer2 {\n"
                + "  @layer sub { #b { color: rgb(0, 0, 255); } }\n"
                + "}\n"
                + "@layer outer1.sub {\n"
                + "  #a { color: rgb(255, 0, 0); }\n"
                + "  #b { color: rgb(255, 0, 0); }\n"
                + "  #imp { color: rgb(255, 0, 0) !important; }\n"
                + "}\n";

        Document doc = parseHtml("<div id='a'>A</div><div id='b'>B</div><div id='imp'>I</div>");
        StyleSheet ss = CSSFactory.parseString(css, null);

        // Normal: outer1 direct (green) > outer1.sub (red)
        assertColorBothAnalyzers(ss, doc, "a", 0, 128, 0);
        // Normal: outer2.sub (blue) > outer1.sub (red)
        assertColorBothAnalyzers(ss, doc, "b", 0, 0, 255);
        // Important: outer1.sub !important (red) > outer1 direct !important (green)
        assertColorBothAnalyzers(ss, doc, "imp", 255, 0, 0);
    }

    @Test
    public void testAnonymousLayersOrder() throws IOException, CSSException, SAXException {
        String css = "@layer {\n"
                + "  #t1 { color: rgb(255, 0, 0); }\n"
                + "}\n"
                + "@layer {\n"
                + "  .c { color: rgb(0, 128, 0); }\n"
                + "}\n";

        Document doc = parseHtml("<div id='t1' class='c'>Anon</div>");
        StyleSheet ss = CSSFactory.parseString(css, null);
        // Second anonymous layer beats first even with lower specificity
        assertColorBothAnalyzers(ss, doc, "t1", 0, 128, 0);
    }

    @Test
    public void testMediaConditionalLayerRegistration() throws IOException, CSSException, SAXException {
        // Inactive @media print must NOT register @layer utilities ahead of @layer base
        String css = "@media print {\n"
                + "  @layer utilities { #t { color: rgb(255, 0, 0); } }\n"
                + "}\n"
                + "@layer base { #t { color: rgb(0, 128, 0); } }\n"
                + "@layer utilities { #t { color: rgb(0, 0, 255); } }\n";

        Document doc = parseHtml("<div id='t'>Media</div>");
        StyleSheet ss = CSSFactory.parseString(css, null);

        // On screen: @media print is skipped, so base is registered before utilities -> utilities (blue) wins!
        assertColorBothAnalyzers(Collections.singletonList(ss), doc, new MediaSpec("screen"), "t", 0, 0, 255);
    }

    @Test
    public void testTailwindResponsiveMediaInsideLayer() throws IOException, CSSException, SAXException {
        String css = "@layer base, utilities;\n"
                + "@layer utilities {\n"
                + "  .text-red { color: rgb(255, 0, 0); }\n"
                + "  @media (min-width: 768px) { .md\\:text-green { color: rgb(0, 128, 0); } }\n"
                + "}\n"
                + "@layer base {\n"
                + "  #card p { color: rgb(0, 0, 255); }\n"
                + "}\n";

        Document doc = parseHtml("<div id='card'><p id='t' class='text-red md:text-green'>TW</p></div>");
        StyleSheet ss = CSSFactory.parseString(css, null);

        MediaSpec desktop = new MediaSpec("screen");
        desktop.setWidth(1024f);
        assertColorBothAnalyzers(Collections.singletonList(ss), doc, desktop, "t", 0, 128, 0);

        MediaSpec mobile = new MediaSpec("screen");
        mobile.setWidth(375f);
        assertColorBothAnalyzers(Collections.singletonList(ss), doc, mobile, "t", 255, 0, 0);
    }

    @Test
    public void testImportLayerAndOrderingBeforeImport() throws IOException, CSSException, SAXException {
        CSSFactory.setAutoImportMedia(new MediaSpecAll());
        String css = "@layer utilities, base;\n"
                + "@import 'data:text/css,%23t%7Bcolor%3Argb(255%2C0%2C0)%3B%7D' layer(base);\n"
                + "@import 'data:text/css,.u%7Bcolor%3Argb(0%2C128%2C0)%3B%7D' layer(utilities);\n"
                + "@import 'data:text/css,div%7Bcolor%3Argb(0%2C0%2C255)%3B%7D' layer;\n";

        Document doc = parseHtml("<div id='t' class='u'>Import</div>");
        StyleSheet ss = CSSFactory.parseString(css, new URL("https://example.com/"));

        // Anonymous import layer is after utilities and base -> blue wins
        assertColorBothAnalyzers(ss, doc, "t", 0, 0, 255);

        // Without anonymous layer, base was ordered AFTER utilities in pre-import statement -> base (red) wins
        String css2 = "@layer utilities, base;\n"
                + "@import 'data:text/css,%23t%7Bcolor%3Argb(255%2C0%2C0)%3B%7D' layer(base);\n"
                + "@import 'data:text/css,.u%7Bcolor%3Argb(0%2C128%2C0)%3B%7D' layer(utilities);\n";
        StyleSheet ss2 = CSSFactory.parseString(css2, new URL("https://example.com/"));
        assertColorBothAnalyzers(ss2, doc, "t", 255, 0, 0);
    }

    @Test
    public void testConditionalMediaImportLayerStillEstablishesLayerOrder()
            throws IOException, CSSException, SAXException {
        CSSFactory.setAutoImportMedia(new MediaSpecAll());
        // Even though the first @import is only for `print`, CSS Cascade 5 says it still establishes
        // `utilities` BEFORE `base` at the @import position.
        String css = "@import 'data:text/css,.u%7Bcolor%3Argb(0%2C0%2C255)%3B%7D' layer(utilities) print;\n"
                + "@layer base { #t { color: rgb(255, 0, 0); } }\n"
                + "@layer utilities { .u { color: rgb(0, 128, 0); } }\n";

        Document doc = parseHtml("<div id='t' class='u'>CondImport</div>");
        StyleSheet ss = CSSFactory.parseString(css, new URL("https://example.com/"));

        // On screen: utilities was established first, so base (red) > utilities (green)
        assertColorBothAnalyzers(Collections.singletonList(ss), doc, new MediaSpec("screen"), "t", 255, 0, 0);
    }

    @Test
    public void testMultiSheetSameOriginAndCrossOriginIsolation() throws IOException, CSSException, SAXException {
        StyleSheet sheet1 = CSSFactory.parseString(
                "@layer utilities, base;\n@layer utilities { .u { color: rgb(0, 128, 0); } }", null);
        StyleSheet sheet2 = CSSFactory.parseString(
                "@layer base { #t { color: rgb(255, 0, 0); } }", null);

        Document doc = parseHtml("<div id='t' class='u'>Multi</div>");
        // Same origin (AUTHOR): sheet1 established utilities before base -> base (red) wins
        assertColorBothAnalyzers(Arrays.asList(sheet1, sheet2), doc, new MediaSpec("screen"), "t", 255, 0, 0);

        // Cross origin: AGENT sheet has its own layer tree, AUTHOR normal still beats AGENT normal
        StyleSheet agent = CSSFactory.parseString(
                "@layer utilities { #t { color: rgb(10, 20, 30); } div { color: rgb(1, 2, 3) !important; } }", null);
        agent.setOrigin(StyleSheet.Origin.AGENT);
        StyleSheet author = CSSFactory.parseString(
                "@layer base { .u { color: rgb(0, 128, 0); } }", null);
        author.setOrigin(StyleSheet.Origin.AUTHOR);

        // AUTHOR normal (green) beats AGENT normal and AGENT !important (per existing AssignedDeclaration AGENT=1)
        assertColorBothAnalyzers(Arrays.asList(agent, author), doc, new MediaSpec("screen"), "t", 0, 128, 0);

        // TimSort safety check: multiple AGENT declarations with mixed normal and !important in different layers
        StyleSheet agentMulti = CSSFactory.parseString(
                "@layer a { div { color: rgb(10, 10, 10); } }\n"
                        + "@layer b { #t { color: rgb(20, 20, 20) !important; } }\n"
                        + "div { color: rgb(30, 30, 30); }\n",
                null);
        agentMulti.setOrigin(StyleSheet.Origin.AGENT);
        assertColorBothAnalyzers(Collections.singletonList(agentMulti), doc, new MediaSpec("screen"), "t", 20, 20, 20);
    }
}
