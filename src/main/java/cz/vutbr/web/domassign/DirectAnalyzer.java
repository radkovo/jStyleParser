/**
 * SimpleAnalyzer.java
 *
 * Created on 6.6.2012, 13:57:00 by burgetr
 */
package cz.vutbr.web.domassign;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import cz.vutbr.web.css.CustomProperties;
import cz.vutbr.web.css.Declaration;
import cz.vutbr.web.css.MediaSpec;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.Selector.PseudoElementType;
import cz.vutbr.web.css.StyleSheet;

/**
 * A simple ananalyzer that computes a style for the individual DOM nodes with no mapping and caching.
 * This analyzer is suitable for obtaining the style of individual elements without computing the style
 * for the whole DOM tree. However, in larger scale, the performance of the individual computation
 * is significantly worse.  
 * 
 * @author burgetr
 */
public class DirectAnalyzer extends Analyzer
{
    @SuppressWarnings("unused")
    private static final Logger log = LoggerFactory.getLogger(DirectAnalyzer.class);

    /**
     * Creates the analyzer for a single style sheet.
     * @param sheet The stylesheet that will be used as the source of rules.
     */
    public DirectAnalyzer(StyleSheet sheet)
    {
        super(sheet);
    }

    /**
     * Creates the analyzer for multiple style sheets.
     * @param sheets A list of stylesheets that will be used as the source of rules.
     */
    public DirectAnalyzer(List<StyleSheet> sheets)
    {
        super(sheets);
    }

    /**
     * Computes the style of an element with an eventual pseudo element for the given media.
     * @param el The DOM element.
     * @param pseudo A pseudo element that should be used for style computation or <code>null</code> if no pseudo element should be used (e.g. :after).
     * @param media Used media specification.
     * @return The relevant declarations from the registered style sheets.
     */
    public NodeData getElementStyle(Element el, PseudoElementType pseudo, MediaSpec media)
    {
        final Holder rules = AnalyzerUtil.getClassifiedRules(sheets, media);
        final CustomProperties parentVars = computeInheritedCustomProperties(el, pseudo, rules);
        final OrderedRule[] applicableRules = AnalyzerUtil.getApplicableRules(el, rules, null, getElementMatcher());
        return AnalyzerUtil.getElementStyle(el, pseudo, getElementMatcher(), getMatchCondition(), applicableRules, parentVars);
    }

    /**
     * Computes the style of an element with an eventual pseudo element for the given media
     * and explicitly supplied inherited custom properties.
     * @param el The DOM element.
     * @param pseudo A pseudo element that should be used for style computation or <code>null</code> if no pseudo element should be used (e.g. :after).
     * @param media Used media specification.
     * @param parentVars Resolved custom properties inherited from the parent element (or <code>null</code>).
     * @return The relevant declarations from the registered style sheets.
     */
    public NodeData getElementStyle(Element el, PseudoElementType pseudo, MediaSpec media, CustomProperties parentVars)
    {
        final OrderedRule[] applicableRules = AnalyzerUtil.getApplicableRules(sheets, el, media, getElementMatcher());
        return AnalyzerUtil.getElementStyle(el, pseudo, getElementMatcher(), getMatchCondition(), applicableRules, parentVars);
    }

    /**
     * Computes the style of an element with an eventual pseudo element for the given media.
     * @param el The DOM element.
     * @param pseudo A pseudo element that should be used for style computation or <code>null</code> if no pseudo element should be used (e.g. :after).
     * @param media Used media name (e.g. "screen" or "all")
     * @return The relevant declarations from the registered style sheets.
     */
    public NodeData getElementStyle(Element el, PseudoElementType pseudo, String media)
    {
        return getElementStyle(el, pseudo, new MediaSpec(media));
    }

    /**
     * Computes the style of an element with an eventual pseudo element for the given media
     * and explicitly supplied inherited custom properties.
     * @param el The DOM element.
     * @param pseudo A pseudo element that should be used for style computation or <code>null</code> if no pseudo element should be used (e.g. :after).
     * @param media Used media name (e.g. "screen" or "all")
     * @param parentVars Resolved custom properties inherited from the parent element (or <code>null</code>).
     * @return The relevant declarations from the registered style sheets.
     */
    public NodeData getElementStyle(Element el, PseudoElementType pseudo, String media, CustomProperties parentVars)
    {
        return getElementStyle(el, pseudo, new MediaSpec(media), parentVars);
    }

    private CustomProperties computeInheritedCustomProperties(Element el, PseudoElementType pseudo, Holder rules)
    {
        final List<Element> ancestors = new ArrayList<>();
        Node p = (pseudo == null) ? el.getParentNode() : el;
        while (p instanceof Element) {
            ancestors.add((Element) p);
            p = p.getParentNode();
        }
        CustomProperties vars = CustomProperties.EMPTY;
        for (int i = ancestors.size() - 1; i >= 0; i--) {
            final Element anc = ancestors.get(i);
            final OrderedRule[] ancRules = AnalyzerUtil.getApplicableRules(anc, rules, null, getElementMatcher());
            final List<Declaration> ancDecls = AnalyzerUtil.computeDeclarations(anc, null, ancRules, getElementMatcher(), getMatchCondition());
            vars = AnalyzerUtil.computeCustomProperties(ancDecls, vars);
        }
        return vars;
    }
    
    //==========================================================================================

}
