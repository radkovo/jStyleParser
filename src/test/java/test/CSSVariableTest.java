package test;

import cz.vutbr.web.css.*;
import cz.vutbr.web.csskit.fn.VarImpl;
import cz.vutbr.web.domassign.Analyzer;
import cz.vutbr.web.domassign.AnalyzerUtil;
import cz.vutbr.web.domassign.DirectAnalyzer;
import cz.vutbr.web.domassign.StyleMap;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class CSSVariableTest {

    public static final TermFactory tf = CSSFactory.getTermFactory();

    private static final String TEST_SIMPLE_CSS_VARIABLE_DECLARATION = "div { --custom-variable: red; }";

    private static final String TEST_SIMPLE_CSS_VARIABLE_USAGE = "div { background: var(--custom-variable); }";
    private static final String TEST_SIMPLE_CSS_VARIABLE_USAGE_WITH_DEFAULT = "div { background: var(--custom-variable, green); }";
    private static final String TEST_SIMPLE_CSS_VARIABLE_USAGE_WITH_EMPTY_DEFAULT = "div { background: var(--custom-variable,); }";

    @Test
    public void testSimpleDeclaration() throws IOException, CSSException {
        StyleSheet ss = CSSFactory.parseString(TEST_SIMPLE_CSS_VARIABLE_DECLARATION, null);
        Declaration declaration = ((RuleSet) ss.get(0)).get(0);
        String property = declaration.getProperty();
        Term<?> value = declaration.get(0);
        assertEquals("The property is --custom-variable", "--custom-variable", property);
        assertEquals("The value is red ", tf.createColor(tf.createIdent("red")), value);
    }

    @Test
    public void testSimpleVariableUsage() throws IOException, CSSException {
        StyleSheet ss = CSSFactory.parseString(TEST_SIMPLE_CSS_VARIABLE_USAGE, null);
        Declaration declaration = ((RuleSet) ss.get(0)).get(0);
        Term<?> value = declaration.get(0);
        assertEquals("The value is a var term ", VarImpl.class, value.getClass());
        assertEquals("The var property is --custom-variable ", "--custom-variable", ((TermFunction.Var)value).getProperty());
    }


    @Test
    public void testSimpleVariableUsageWithDefault() throws IOException, CSSException {
        StyleSheet ss = CSSFactory.parseString(TEST_SIMPLE_CSS_VARIABLE_USAGE_WITH_DEFAULT, null);
        Declaration declaration = ((RuleSet) ss.get(0)).get(0);
        Term<?> value = declaration.get(0);
        assertEquals("The value is a var term ", VarImpl.class, value.getClass());
        assertEquals("The var property is --custom-variable ", "--custom-variable", ((TermFunction.Var)value).getProperty());
        assertEquals("The default value is green ", tf.createColor(tf.createIdent("green")), ((TermFunction.Var)value).getDefaultTerm());
    }

    @Test
    public void testSimpleVariableUsageWithEmptyDefault() throws IOException, CSSException {
        StyleSheet ss = CSSFactory.parseString(TEST_SIMPLE_CSS_VARIABLE_USAGE_WITH_EMPTY_DEFAULT, null);
        Declaration declaration = ((RuleSet) ss.get(0)).get(0);
        Term<?> value = declaration.get(0);
        assertEquals("The value is a var term ", VarImpl.class, value.getClass());
        assertEquals("The var property is --custom-variable ", "--custom-variable", ((TermFunction.Var)value).getProperty());
        assertTrue("The var property has an empty fallback ", ((TermFunction.Var) value).hasEmptyValueFallback());
    }

    private static Document parseHtml(String html) throws IOException, SAXException {
        DOMSource ds = new DOMSource(new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
        return ds.parse();
    }

    @Test
    public void testInheritanceAndOverrideWithAnalyzerAndDirectAnalyzer() throws IOException, CSSException, SAXException {
        String html = "<div id='root'><p id='child'><span id='override'>hi</span></p></div>";
        String css = "#root { --main-color: red; color: var(--main-color); }"
                   + "#child { background-color: var(--main-color); }"
                   + "#override { --main-color: blue; color: var(--main-color); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);

        NodeData rootData = map.get(elements.getElementById("root"));
        NodeData childData = map.get(elements.getElementById("child"));
        NodeData overrideData = map.get(elements.getElementById("override"));

        assertEquals(tf.createColor(255, 0, 0), rootData.getValue(TermColor.class, "color"));
        assertEquals(tf.createColor(255, 0, 0), childData.getValue(TermColor.class, "background-color"));
        assertEquals(tf.createColor(0, 0, 255), overrideData.getValue(TermColor.class, "color"));
        assertEquals(tf.createColor(255, 0, 0), childData.getCustomProperties().get("--main-color").get(0));
        assertEquals(tf.createColor(0, 0, 255), overrideData.getCustomProperties().get("--main-color").get(0));

        // DirectAnalyzer should produce the same results regardless of call order
        DirectAnalyzer da = new DirectAnalyzer(ss);
        NodeData daOverride = da.getElementStyle(elements.getElementById("override"), null, "screen");
        NodeData daChild = da.getElementStyle(elements.getElementById("child"), null, "screen");
        assertEquals(tf.createColor(0, 0, 255), daOverride.getValue(TermColor.class, "color"));
        assertEquals(tf.createColor(255, 0, 0), daChild.getValue(TermColor.class, "background-color"));
    }

    @Test
    public void testMultiTermValueAndMultiTermFallback() throws IOException, CSSException, SAXException {
        String html = "<div id='a'></div>";
        String css = "#a { --b: 1px solid red; border-top: var(--b); border-bottom: var(--missing, 2px dashed blue); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        DirectAnalyzer da = new DirectAnalyzer(ss);
        NodeData data = da.getElementStyle(elements.getElementById("a"), null, "screen");

        assertEquals(tf.createLength(1.0f, TermNumeric.Unit.px), data.getValue(TermLength.class, "border-top-width"));
        assertEquals(CSSProperty.BorderStyle.SOLID, data.getProperty("border-top-style"));
        assertEquals(tf.createColor(255, 0, 0), data.getValue(TermColor.class, "border-top-color"));

        assertEquals(tf.createLength(2.0f, TermNumeric.Unit.px), data.getValue(TermLength.class, "border-bottom-width"));
        assertEquals(CSSProperty.BorderStyle.DASHED, data.getProperty("border-bottom-style"));
        assertEquals(tf.createColor(0, 0, 255), data.getValue(TermColor.class, "border-bottom-color"));
    }

    @Test
    public void testChainedVarsAndParentScoping() throws IOException, CSSException, SAXException {
        String html = "<div id='p'><span id='c'></span></div>";
        String css = "#p { --a: 10px; --b: var(--a); } #c { --a: 20px; width: var(--b); height: var(--a); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);
        NodeData child = map.get(elements.getElementById("c"));

        // --b was resolved on #p when --a was 10px, so it stays 10px on #c
        assertEquals(tf.createLength(10.0f, TermNumeric.Unit.px), child.getValue(TermLength.class, "width"));
        assertEquals(tf.createLength(20.0f, TermNumeric.Unit.px), child.getValue(TermLength.class, "height"));
    }

    @Test
    public void testVarInsideRgbAndCalc() throws IOException, CSSException, SAXException {
        String html = "<div id='a'></div>";
        String css = "#a { --g: 128; --w: 5px; color: rgb(255, var(--g), 0); width: calc(10px - var(--w)); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        DirectAnalyzer da = new DirectAnalyzer(ss);
        NodeData data = da.getElementStyle(elements.getElementById("a"), null, "screen");

        assertEquals(tf.createColor(255, 128, 0), data.getValue(TermColor.class, "color"));
        TermCalc width = data.getValue(TermCalc.class, "width");
        assertNotNull("width should be a resolved TermCalc", width);
    }

    @Test
    public void testCycleAndUndefinedBecomesUnset() throws IOException, CSSException, SAXException {
        String html = "<div id='p'><span id='c'></span></div>";
        String css = "#p { color: green; }"
                   + "#c { --x: var(--y); --y: var(--x); color: red; color: var(--x); border-top-color: red; border-top-color: var(--missing); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);
        NodeData child = map.get(elements.getElementById("c"));

        assertFalse("Cyclic --x must not be defined", child.getCustomProperties().contains("--x"));
        assertFalse("Cyclic --y must not be defined", child.getCustomProperties().contains("--y"));
        // Invalid-at-computed-value-time color becomes unset -> inherits green from #p
        assertEquals(tf.createColor(0, 128, 0), child.getValue(TermColor.class, "color"));
        // Non-inherited border-top-color becomes unset -> initial (currentColor) rather than red
        TermColor borderColor = child.getValue(TermColor.class, "border-top-color");
        assertNotNull(borderColor);
        assertEquals(TermColor.Keyword.CURRENT_COLOR, borderColor.getKeyword());
    }

    @Test
    public void testNestedFallbackAndPseudoElement() throws IOException, CSSException, SAXException {
        String html = "<div id='a'></div>";
        String css = "#a { --fallback: green; } #a::before { color: var(--missing, var(--fallback, red)); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        Analyzer analyzer = new Analyzer(ss);
        StyleMap map = analyzer.evaluateDOM(doc, "screen", true);
        NodeData before = map.get(elements.getElementById("a"), Selector.PseudoElementType.BEFORE);

        assertEquals(tf.createColor(0, 128, 0), before.getValue(TermColor.class, "color"));

        DirectAnalyzer da = new DirectAnalyzer(ss);
        NodeData daBefore = da.getElementStyle(elements.getElementById("a"), Selector.PseudoElementType.BEFORE, "screen");
        assertEquals(tf.createColor(0, 128, 0), daBefore.getValue(TermColor.class, "color"));
    }

    @Test
    public void testImmutabilityAndOriginalDeclarationPreserved() throws IOException, CSSException, SAXException {
        String html = "<div id='a'></div>";
        String css = "#a { --c: red; color: var(--c); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        DirectAnalyzer da = new DirectAnalyzer(ss);
        NodeData data = da.getElementStyle(elements.getElementById("a"), null, "screen");

        // Original declaration in stylesheet still has VarImpl
        Declaration origDecl = ((RuleSet) ss.get(0)).get(1);
        assertTrue(origDecl.get(0) instanceof TermFunction.Var);

        // CustomProperties map is unmodifiable
        try {
            data.getCustomProperties().asMap().put("--other", java.util.Collections.emptyList());
            fail("Expected UnsupportedOperationException");
        } catch (UnsupportedOperationException expected) {
            // ok
        }

        // AnalyzerUtil.getElementStyle without parentVars still works and does not leak state
        NodeData stateless = AnalyzerUtil.getElementStyle(
                elements.getElementById("a"), null,
                CSSFactory.getElementMatcher(), CSSFactory.getDefaultMatchCondition(),
                AnalyzerUtil.getApplicableRules(java.util.Collections.singletonList(ss), elements.getElementById("a"), new MediaSpec("screen")));
        assertEquals(tf.createColor(255, 0, 0), stateless.getValue(TermColor.class, "color"));
    }

    @Test
    public void testCustomPropertyCaseSensitivity() throws IOException, CSSException, SAXException {
        String html = "<div id='a'></div>";
        String css = "#a { --MyColor: red; COLOR: var(--MyColor); background-color: var(--mycolor, blue); }";

        Document doc = parseHtml(html);
        ElementMap elements = new ElementMap(doc);
        StyleSheet ss = CSSFactory.parseString(css, null);

        // Declaration preserves case for custom properties and lowercases standard properties
        RuleSet rule = (RuleSet) ss.get(0);
        assertEquals("--MyColor", rule.get(0).getProperty());
        assertEquals("color", rule.get(1).getProperty());
        assertEquals("--MyColor", ((TermFunction.Var) rule.get(1).get(0)).getProperty());
        assertEquals("--mycolor", ((TermFunction.Var) rule.get(2).get(0)).getProperty());

        DirectAnalyzer da = new DirectAnalyzer(ss);
        NodeData data = da.getElementStyle(elements.getElementById("a"), null, "screen");

        assertTrue(data.getCustomProperties().contains("--MyColor"));
        assertFalse(data.getCustomProperties().contains("--mycolor"));
        assertEquals(tf.createColor(255, 0, 0), data.getValue(TermColor.class, "color"));
        assertEquals(tf.createColor(0, 0, 255), data.getValue(TermColor.class, "background-color"));
    }

}
