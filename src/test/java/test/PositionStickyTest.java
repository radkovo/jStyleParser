package test;

import cz.vutbr.web.css.CSSException;
import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.CSSProperty;
import cz.vutbr.web.css.CSSProperty.Position;
import cz.vutbr.web.css.Declaration;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.Selector;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.css.SupportedCSS;
import cz.vutbr.web.css.Term;
import cz.vutbr.web.domassign.Analyzer;
import cz.vutbr.web.domassign.DeclarationTransformerImpl;
import cz.vutbr.web.domassign.DirectAnalyzer;
import cz.vutbr.web.domassign.StyleMap;
import org.junit.Test;
import org.w3c.dom.Document;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Tests for {@link Position#STICKY} across {@link SupportedCSS},
 * {@link DeclarationTransformerImpl}, cascade, inheritance, {@code var()}
 * substitution, and {@link NodeData} lookup.
 */
public class PositionStickyTest {

    private static Document parseHtml(String html) throws IOException, SAXException {
        DOMSource ds = new DOMSource(new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
        return ds.parse();
    }

    private static Declaration parseFirstDeclaration(String css) throws IOException, CSSException {
        StyleSheet ss = CSSFactory.parseString(css, null);
        return ((RuleSet) ss.get(0)).get(0);
    }

    @Test
    public void testEnumAndSupportedCSSAndTransformer() throws IOException, CSSException {
        assertEquals("sticky", Position.STICKY.toString());
        assertFalse(Position.STICKY.inherited());
        assertFalse(Position.STICKY.equalsInherit());
        assertFalse(Position.STICKY.equalsInitial());
        assertFalse(Position.STICKY.equalsUnset());
        assertEquals(CSSProperty.ValueType.SIMPLE, Position.STICKY.getValueType());
        assertSame(Position.STICKY, CSSProperty.Translator.valueOf(Position.class, "STICKY"));

        SupportedCSS supported = CSSFactory.getSupportedCSS();
        assertTrue(supported.isSupportedCSSProperty("position"));
        assertSame(Position.STATIC, supported.getDefaultProperty("position"));

        DeclarationTransformerImpl transformer = DeclarationTransformerImpl.getInstance();

        for (String css : new String[] { "a { position: sticky; }", "a { POSITION: STICKY; }" }) {
            Map<String, CSSProperty> properties = new HashMap<>();
            Map<String, Term<?>> values = new HashMap<>();
            Declaration d = parseFirstDeclaration(css);
            assertTrue("Should accept " + css, transformer.parseDeclaration(d, properties, values));
            assertSame(Position.STICKY, properties.get("position"));
            assertNull(values.get("position"));
        }

        for (String css : new String[] {
                "a { position: bogus; }",
                "a { position: sticky relative; }",
                "a { position: 10px; }" }) {
            Map<String, CSSProperty> properties = new HashMap<>();
            Map<String, Term<?>> values = new HashMap<>();
            Declaration d = parseFirstDeclaration(css);
            assertFalse("Should reject " + css, transformer.parseDeclaration(d, properties, values));
            assertTrue(properties.isEmpty());
            assertTrue(values.isEmpty());
        }
    }

    @Test
    public void testCascadeAndNodeDataLookup() throws IOException, CSSException, SAXException {
        String html = "<div id='undeclared'></div>"
                + "<div id='basic'></div>"
                + "<div id='upper'></div>"
                + "<div id='overrideToSticky' class='rel'></div>"
                + "<div id='overrideFromSticky'></div>"
                + "<div id='importantSticky'></div>"
                + "<div id='invalidAfterSticky'></div>";
        String css = "#basic { position: sticky; }"
                + "#upper { POSITION: STICKY; }"
                + ".rel { position: relative; }"
                + "#overrideToSticky { position: sticky; }"
                + "#overrideFromSticky { position: sticky; position: fixed; }"
                + "#importantSticky { position: sticky !important; position: absolute; }"
                + "#invalidAfterSticky { position: sticky; position: invalid-value; }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);
        DirectAnalyzer da = new DirectAnalyzer(ss);

        // Undeclared element defaults to static
        NodeData undeclared = map.get(elements.getElementById("undeclared"));
        NodeData daUndeclared = da.getElementStyle(elements.getElementById("undeclared"), null, "screen");
        for (NodeData nd : new NodeData[] { undeclared, daUndeclared }) {
            assertNull(nd.getProperty("position"));
            assertSame(Position.STATIC, nd.getSpecifiedProperty("position"));
        }

        // Full NodeData lookup checks on sticky element
        NodeData basic = map.get(elements.getElementById("basic"));
        NodeData daBasic = da.getElementStyle(elements.getElementById("basic"), null, "screen");
        for (NodeData nd : new NodeData[] { basic, daBasic }) {
            assertSame(Position.STICKY, nd.getProperty("position"));
            assertSame(Position.STICKY, nd.getProperty("position", false));
            assertSame(Position.STICKY, nd.getSpecifiedProperty("position"));
            assertEquals("sticky", nd.getAsString("position", true));
            assertNull(nd.getValue("position", true));
            assertTrue(nd.getPropertyNames().contains("position"));
        }

        // Case-insensitivity and cascade overrides
        assertSame(Position.STICKY, map.get(elements.getElementById("upper")).getProperty("position"));
        assertSame(Position.STICKY, da.getElementStyle(elements.getElementById("upper"), null, "screen").getProperty("position"));

        assertSame(Position.STICKY, map.get(elements.getElementById("overrideToSticky")).getProperty("position"));
        assertSame(Position.STICKY, da.getElementStyle(elements.getElementById("overrideToSticky"), null, "screen").getProperty("position"));

        assertSame(Position.FIXED, map.get(elements.getElementById("overrideFromSticky")).getProperty("position"));
        assertSame(Position.FIXED, da.getElementStyle(elements.getElementById("overrideFromSticky"), null, "screen").getProperty("position"));

        assertSame(Position.STICKY, map.get(elements.getElementById("importantSticky")).getProperty("position"));
        assertSame(Position.STICKY, da.getElementStyle(elements.getElementById("importantSticky"), null, "screen").getProperty("position"));

        assertSame(Position.STICKY, map.get(elements.getElementById("invalidAfterSticky")).getProperty("position"));
        assertSame(Position.STICKY, da.getElementStyle(elements.getElementById("invalidAfterSticky"), null, "screen").getProperty("position"));
    }

    @Test
    public void testInheritanceAndGlobalKeywords() throws IOException, CSSException, SAXException {
        String html = "<div id='parent'>"
                + "  <div id='normalChild'></div>"
                + "  <div id='inheritChild'><div id='inheritGrandchild'></div></div>"
                + "  <div id='initialChild'></div>"
                + "  <div id='unsetChild'></div>"
                + "</div>";
        String css = "#parent { position: sticky; }"
                + "#inheritChild { position: inherit; }"
                + "#inheritGrandchild { position: inherit; }"
                + "#initialChild { position: sticky; position: initial; }"
                + "#unsetChild { position: sticky; position: unset; }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);

        assertSame(Position.STICKY, map.get(elements.getElementById("parent")).getProperty("position"));

        // Non-inherited by default
        NodeData normalChild = map.get(elements.getElementById("normalChild"));
        assertNull(normalChild.getProperty("position"));
        assertSame(Position.STATIC, normalChild.getSpecifiedProperty("position"));

        // Explicit inherit propagates across generations
        assertSame(Position.STICKY, map.get(elements.getElementById("inheritChild")).getProperty("position"));
        assertSame(Position.STICKY, map.get(elements.getElementById("inheritGrandchild")).getProperty("position"));

        // initial and unset revert to static
        assertSame(Position.STATIC, map.get(elements.getElementById("initialChild")).getProperty("position"));
        assertSame(Position.STATIC, map.get(elements.getElementById("unsetChild")).getProperty("position"));
    }

    @Test
    public void testVarSubstitution() throws IOException, CSSException, SAXException {
        String html = "<div id='root'>"
                + "  <span id='child'></span>"
                + "  <span id='fallback'></span>"
                + "  <span id='invalid'></span>"
                + "</div>";
        String css = "#root { --pos: sticky; position: var(--pos); }"
                + "#child { position: var(--pos); }"
                + "#fallback { position: var(--missing, sticky); }"
                + "#root::before { position: var(--pos); }"
                + "#invalid { position: sticky; position: var(--missing); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);

        assertSame(Position.STICKY, map.get(elements.getElementById("root")).getProperty("position"));
        assertSame(Position.STICKY, map.get(elements.getElementById("child")).getProperty("position"));
        assertSame(Position.STICKY, map.get(elements.getElementById("fallback")).getProperty("position"));
        assertSame(Position.STICKY, map.get(elements.getElementById("root"), Selector.PseudoElementType.BEFORE).getProperty("position"));
        // Undefined var() becomes unset, which concretizes to initial value (static)
        assertSame(Position.STATIC, map.get(elements.getElementById("invalid")).getProperty("position"));

        DirectAnalyzer da = new DirectAnalyzer(ss);
        assertSame(Position.STICKY, da.getElementStyle(elements.getElementById("root"), null, "screen").getProperty("position"));
        assertSame(Position.STICKY, da.getElementStyle(elements.getElementById("child"), null, "screen").getProperty("position"));
        assertSame(Position.STICKY, da.getElementStyle(elements.getElementById("fallback"), null, "screen").getProperty("position"));
        assertSame(Position.STICKY, da.getElementStyle(elements.getElementById("root"), Selector.PseudoElementType.BEFORE, "screen").getProperty("position"));
    }

}
