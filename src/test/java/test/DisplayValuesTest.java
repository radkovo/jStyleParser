package test;

import cz.vutbr.web.css.CSSException;
import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.CSSProperty;
import cz.vutbr.web.css.CSSProperty.Display;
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
 * Tests for {@link Display#FLOW_ROOT} and {@link Display#CONTENTS} across
 * {@link SupportedCSS}, {@link DeclarationTransformerImpl}, cascade,
 * inheritance, {@code var()} substitution, and {@link NodeData} lookup.
 */
public class DisplayValuesTest {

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
        assertEquals("flow-root", Display.FLOW_ROOT.toString());
        assertEquals("contents", Display.CONTENTS.toString());

        for (Display value : new Display[] { Display.FLOW_ROOT, Display.CONTENTS }) {
            assertFalse(value.inherited());
            assertFalse(value.equalsInherit());
            assertFalse(value.equalsInitial());
            assertFalse(value.equalsUnset());
            assertEquals(CSSProperty.ValueType.SIMPLE, value.getValueType());
        }
        assertSame(Display.FLOW_ROOT, CSSProperty.Translator.valueOf(Display.class, "FLOW_ROOT"));
        assertSame(Display.CONTENTS, CSSProperty.Translator.valueOf(Display.class, "CONTENTS"));

        SupportedCSS supported = CSSFactory.getSupportedCSS();
        assertTrue(supported.isSupportedCSSProperty("display"));
        assertSame(Display.INLINE, supported.getDefaultProperty("display"));

        DeclarationTransformerImpl transformer = DeclarationTransformerImpl.getInstance();

        String[] validCss = {
                "a { display: flow-root; }",
                "a { DISPLAY: FLOW-ROOT; }",
                "a { display: contents; }",
                "a { DISPLAY: CONTENTS; }"
        };
        Display[] expected = {
                Display.FLOW_ROOT,
                Display.FLOW_ROOT,
                Display.CONTENTS,
                Display.CONTENTS
        };
        for (int i = 0; i < validCss.length; i++) {
            Map<String, CSSProperty> properties = new HashMap<>();
            Map<String, Term<?>> values = new HashMap<>();
            Declaration d = parseFirstDeclaration(validCss[i]);
            assertTrue("Should accept " + validCss[i], transformer.parseDeclaration(d, properties, values));
            assertSame(expected[i], properties.get("display"));
            assertNull(values.get("display"));
        }

        for (String css : new String[] {
                "a { display: bogus; }",
                "a { display: flow-root block; }",
                "a { display: 10px; }" }) {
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
                + "<div id='flowRoot'></div>"
                + "<div id='contents'></div>"
                + "<div id='upperFr'></div>"
                + "<div id='upperC'></div>"
                + "<div id='blockToFr' class='blk'></div>"
                + "<div id='frToContents'></div>"
                + "<div id='contentsToNone'></div>"
                + "<div id='importantFr'></div>"
                + "<div id='importantC'></div>"
                + "<div id='invalidAfterFr'></div>"
                + "<div id='invalidAfterC'></div>";
        String css = "#flowRoot { display: flow-root; }"
                + "#contents { display: contents; }"
                + "#upperFr { DISPLAY: FLOW-ROOT; }"
                + "#upperC { DISPLAY: CONTENTS; }"
                + ".blk { display: block; }"
                + "#blockToFr { display: flow-root; }"
                + "#frToContents { display: flow-root; display: contents; }"
                + "#contentsToNone { display: contents; display: none; }"
                + "#importantFr { display: flow-root !important; display: block; }"
                + "#importantC { display: contents !important; display: flex; }"
                + "#invalidAfterFr { display: flow-root; display: invalid-value; }"
                + "#invalidAfterC { display: contents; display: invalid-value; }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);
        DirectAnalyzer da = new DirectAnalyzer(ss);

        // Undeclared element defaults to inline
        NodeData undeclared = map.get(elements.getElementById("undeclared"));
        NodeData daUndeclared = da.getElementStyle(elements.getElementById("undeclared"), null, "screen");
        for (NodeData nd : new NodeData[] { undeclared, daUndeclared }) {
            assertNull(nd.getProperty("display"));
            assertSame(Display.INLINE, nd.getSpecifiedProperty("display"));
        }

        // Full NodeData lookup checks on flow-root and contents
        for (Object[] entry : new Object[][] {
                { "flowRoot", Display.FLOW_ROOT, "flow-root" },
                { "contents", Display.CONTENTS, "contents" } }) {
            String id = (String) entry[0];
            Display exp = (Display) entry[1];
            String text = (String) entry[2];
            NodeData aData = map.get(elements.getElementById(id));
            NodeData daData = da.getElementStyle(elements.getElementById(id), null, "screen");
            for (NodeData nd : new NodeData[] { aData, daData }) {
                assertSame(exp, nd.getProperty("display"));
                assertSame(exp, nd.getProperty("display", false));
                assertSame(exp, nd.getSpecifiedProperty("display"));
                assertEquals(text, nd.getAsString("display", true));
                assertNull(nd.getValue("display", true));
                assertTrue(nd.getPropertyNames().contains("display"));
            }
        }

        // Case-insensitivity and cascade overrides
        Object[][] expectedById = {
                { "upperFr", Display.FLOW_ROOT },
                { "upperC", Display.CONTENTS },
                { "blockToFr", Display.FLOW_ROOT },
                { "frToContents", Display.CONTENTS },
                { "contentsToNone", Display.NONE },
                { "importantFr", Display.FLOW_ROOT },
                { "importantC", Display.CONTENTS },
                { "invalidAfterFr", Display.FLOW_ROOT },
                { "invalidAfterC", Display.CONTENTS }
        };
        for (Object[] entry : expectedById) {
            String id = (String) entry[0];
            Display exp = (Display) entry[1];
            assertSame("Analyzer " + id, exp, map.get(elements.getElementById(id)).getProperty("display"));
            assertSame("DirectAnalyzer " + id, exp, da.getElementStyle(elements.getElementById(id), null, "screen").getProperty("display"));
        }
    }

    @Test
    public void testInheritanceAndGlobalKeywords() throws IOException, CSSException, SAXException {
        String html = "<div id='parentFr'>"
                + "  <div id='normalChildFr'></div>"
                + "  <div id='inheritChildFr'><div id='inheritGrandchildFr'></div></div>"
                + "  <div id='initialChildFr'></div>"
                + "  <div id='unsetChildFr'></div>"
                + "</div>"
                + "<div id='parentC'>"
                + "  <div id='normalChildC'></div>"
                + "  <div id='inheritChildC'><div id='inheritGrandchildC'></div></div>"
                + "  <div id='initialChildC'></div>"
                + "  <div id='unsetChildC'></div>"
                + "</div>";
        String css = "#parentFr { display: flow-root; }"
                + "#inheritChildFr { display: inherit; }"
                + "#inheritGrandchildFr { display: inherit; }"
                + "#initialChildFr { display: flow-root; display: initial; }"
                + "#unsetChildFr { display: flow-root; display: unset; }"
                + "#parentC { display: contents; }"
                + "#inheritChildC { display: inherit; }"
                + "#inheritGrandchildC { display: inherit; }"
                + "#initialChildC { display: contents; display: initial; }"
                + "#unsetChildC { display: contents; display: unset; }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);

        // flow-root
        assertSame(Display.FLOW_ROOT, map.get(elements.getElementById("parentFr")).getProperty("display"));
        NodeData normalChildFr = map.get(elements.getElementById("normalChildFr"));
        assertNull(normalChildFr.getProperty("display"));
        assertSame(Display.INLINE, normalChildFr.getSpecifiedProperty("display"));
        assertSame(Display.FLOW_ROOT, map.get(elements.getElementById("inheritChildFr")).getProperty("display"));
        assertSame(Display.FLOW_ROOT, map.get(elements.getElementById("inheritGrandchildFr")).getProperty("display"));
        assertSame(Display.INLINE, map.get(elements.getElementById("initialChildFr")).getProperty("display"));
        assertSame(Display.INLINE, map.get(elements.getElementById("unsetChildFr")).getProperty("display"));

        // contents
        assertSame(Display.CONTENTS, map.get(elements.getElementById("parentC")).getProperty("display"));
        NodeData normalChildC = map.get(elements.getElementById("normalChildC"));
        assertNull(normalChildC.getProperty("display"));
        assertSame(Display.INLINE, normalChildC.getSpecifiedProperty("display"));
        assertSame(Display.CONTENTS, map.get(elements.getElementById("inheritChildC")).getProperty("display"));
        assertSame(Display.CONTENTS, map.get(elements.getElementById("inheritGrandchildC")).getProperty("display"));
        assertSame(Display.INLINE, map.get(elements.getElementById("initialChildC")).getProperty("display"));
        assertSame(Display.INLINE, map.get(elements.getElementById("unsetChildC")).getProperty("display"));
    }

    @Test
    public void testVarSubstitution() throws IOException, CSSException, SAXException {
        String html = "<div id='rootFr'>"
                + "  <span id='childFr'></span>"
                + "  <span id='fallbackFr'></span>"
                + "  <span id='invalidFr'></span>"
                + "</div>"
                + "<div id='rootC'>"
                + "  <span id='childC'></span>"
                + "  <span id='fallbackC'></span>"
                + "  <span id='invalidC'></span>"
                + "</div>";
        String css = "#rootFr { --d-fr: flow-root; display: var(--d-fr); }"
                + "#childFr { display: var(--d-fr); }"
                + "#fallbackFr { display: var(--missing, flow-root); }"
                + "#rootFr::before { display: var(--d-fr); }"
                + "#invalidFr { display: flow-root; display: var(--missing); }"
                + "#rootC { --d-c: contents; display: var(--d-c); }"
                + "#childC { display: var(--d-c); }"
                + "#fallbackC { display: var(--missing, contents); }"
                + "#rootC::before { display: var(--d-c); }"
                + "#invalidC { display: contents; display: var(--missing); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);

        assertSame(Display.FLOW_ROOT, map.get(elements.getElementById("rootFr")).getProperty("display"));
        assertSame(Display.FLOW_ROOT, map.get(elements.getElementById("childFr")).getProperty("display"));
        assertSame(Display.FLOW_ROOT, map.get(elements.getElementById("fallbackFr")).getProperty("display"));
        assertSame(Display.FLOW_ROOT, map.get(elements.getElementById("rootFr"), Selector.PseudoElementType.BEFORE).getProperty("display"));
        assertSame(Display.CONTENTS, map.get(elements.getElementById("rootC")).getProperty("display"));
        assertSame(Display.CONTENTS, map.get(elements.getElementById("childC")).getProperty("display"));
        assertSame(Display.CONTENTS, map.get(elements.getElementById("fallbackC")).getProperty("display"));
        assertSame(Display.CONTENTS, map.get(elements.getElementById("rootC"), Selector.PseudoElementType.BEFORE).getProperty("display"));
        // Undefined var() becomes unset, which concretizes to initial value (inline)
        assertSame(Display.INLINE, map.get(elements.getElementById("invalidFr")).getProperty("display"));
        assertSame(Display.INLINE, map.get(elements.getElementById("invalidC")).getProperty("display"));

        DirectAnalyzer da = new DirectAnalyzer(ss);
        assertSame(Display.FLOW_ROOT, da.getElementStyle(elements.getElementById("rootFr"), null, "screen").getProperty("display"));
        assertSame(Display.FLOW_ROOT, da.getElementStyle(elements.getElementById("childFr"), null, "screen").getProperty("display"));
        assertSame(Display.FLOW_ROOT, da.getElementStyle(elements.getElementById("fallbackFr"), null, "screen").getProperty("display"));
        assertSame(Display.FLOW_ROOT, da.getElementStyle(elements.getElementById("rootFr"), Selector.PseudoElementType.BEFORE, "screen").getProperty("display"));
        assertSame(Display.CONTENTS, da.getElementStyle(elements.getElementById("rootC"), null, "screen").getProperty("display"));
        assertSame(Display.CONTENTS, da.getElementStyle(elements.getElementById("childC"), null, "screen").getProperty("display"));
        assertSame(Display.CONTENTS, da.getElementStyle(elements.getElementById("fallbackC"), null, "screen").getProperty("display"));
        assertSame(Display.CONTENTS, da.getElementStyle(elements.getElementById("rootC"), Selector.PseudoElementType.BEFORE, "screen").getProperty("display"));
    }

}
