package cz.vutbr.web.domassign;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.CombinedSelector;
import cz.vutbr.web.css.CustomProperties;
import cz.vutbr.web.css.Declaration;
import cz.vutbr.web.css.ElementMatcher;
import cz.vutbr.web.css.MatchCondition;
import cz.vutbr.web.css.MediaQuery;
import cz.vutbr.web.css.MediaSpec;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.Rule;
import cz.vutbr.web.css.RuleLayer;
import cz.vutbr.web.css.RuleMedia;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.Selector;
import cz.vutbr.web.css.Selector.PseudoClassType;
import cz.vutbr.web.css.Selector.PseudoElementType;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.css.Term;
import cz.vutbr.web.css.TermColor;
import cz.vutbr.web.css.TermFactory;
import cz.vutbr.web.css.TermFunction;
import cz.vutbr.web.css.TermIdent;
import cz.vutbr.web.css.TermList;
import cz.vutbr.web.css.TermOperator;
import cz.vutbr.web.css.TermRect;
import cz.vutbr.web.domassign.Analyzer.Holder;
import cz.vutbr.web.domassign.Analyzer.HolderItem;
import cz.vutbr.web.domassign.Analyzer.HolderSelector;
import cz.vutbr.web.domassign.Analyzer.OrderedRule;

/**
 * A pure (state-less) Analyser.
 * 
 * Can be used by clients that need more control over what computation is cached.
 *
 */
public final class AnalyzerUtil {

    private static final Logger log = LoggerFactory.getLogger(AnalyzerUtil.class);

    /**
     * Returns all applicable rules for an element
     * 
     * @param sheets
     * @param element
     * @param mediaspec
     * @return
     */
    public static OrderedRule[] getApplicableRules(final List<StyleSheet> sheets, final Element element, final MediaSpec mediaspec) {
	    return getApplicableRules(sheets, element, mediaspec, CSSFactory.getElementMatcher());
    }

    /**
     * Returns all applicable rules for an element using the specified {@link ElementMatcher}.
     *
     * @param sheets list of style sheets
     * @param element the DOM element
     * @param mediaspec the media specification
     * @param matcher the element matcher (falls back to {@link CSSFactory#getElementMatcher()} if {@code null})
     * @return applicable rules sorted in source order
     */
    public static OrderedRule[] getApplicableRules(final List<StyleSheet> sheets, final Element element, final MediaSpec mediaspec, final ElementMatcher matcher) {
	    final Holder rules = getClassifiedRules(sheets, mediaspec);
	    return getApplicableRules(element, rules, null, matcher);
    }

    public static Holder getClassifiedRules(final List<StyleSheet> sheets, final MediaSpec mediaspec) {
	    final Holder rules = new Holder();
	    AnalyzerUtil.classifyAllSheets(sheets, rules, mediaspec);
	    return rules;
    }

    public static NodeData getElementStyle(Element el, PseudoElementType pseudo, final ElementMatcher matcher, MatchCondition matchCond, OrderedRule[] applicableRules)
    {
        return getElementStyle(el, pseudo, matcher, matchCond, applicableRules, CustomProperties.EMPTY);
    }

    /**
     * Computes the style of an element with custom property (CSS variable) resolution.
     *
     * @param el the DOM element
     * @param pseudo a pseudo element or {@code null}
     * @param matcher the element matcher
     * @param matchCond the match condition
     * @param applicableRules the applicable rules for the element
     * @param parentVars the resolved custom properties inherited from the parent element (or {@code null})
     * @return the computed style including the element's resolved {@link CustomProperties}
     */
    public static NodeData getElementStyle(Element el, PseudoElementType pseudo, final ElementMatcher matcher, MatchCondition matchCond, OrderedRule[] applicableRules, CustomProperties parentVars)
    {
        final List<Declaration> decls = computeDeclarations(el, pseudo, applicableRules, matcher, matchCond);
        final CustomProperties vars = computeCustomProperties(decls, parentVars);
        final NodeData data = makeNodeData(substituteVars(decls, vars));
        data.setCustomProperties(vars);
        return data;
    }

	public static OrderedRule[] getApplicableRules(final Element e, final Holder holder, final RuleSet[] elementRuleSets)
	{
        return getApplicableRules(e, holder, elementRuleSets, CSSFactory.getElementMatcher());
	}

    /**
     * Returns all applicable rules for an element using the specified {@link ElementMatcher}.
     *
     * @param e the DOM element
     * @param holder classified rules holder
     * @param elementRuleSets optional element-level rule sets (may be {@code null})
     * @param matcher the element matcher (falls back to {@link CSSFactory#getElementMatcher()} if {@code null})
     * @return applicable rules sorted in source order, with {@code elementRuleSets} appended
     */
	public static OrderedRule[] getApplicableRules(final Element e, final Holder holder, final RuleSet[] elementRuleSets, final ElementMatcher matcher)
	{
        final ElementMatcher effectiveMatcher = (matcher != null) ? matcher : CSSFactory.getElementMatcher();

        // create set of possible candidates applicable to given element
        // set is automatically filtered to not contain duplicates
        final Set<OrderedRule> candidates = new HashSet<OrderedRule>();

        // match element classes
        for (final String cname : effectiveMatcher.elementClasses(e)) {
            // holder contains rule with given class
            final List<OrderedRule> classRules = holder.get(HolderItem.CLASS, cname.toLowerCase());
            if (classRules != null)
                candidates.addAll(classRules);
        }
        // log.trace("After CLASSes {} total candidates.", candidates.size());

        // match IDs
        final String id = effectiveMatcher.elementID(e);
        if (id != null && id.length() != 0) {
            final List<OrderedRule> idRules = holder.get(HolderItem.ID, id.toLowerCase());
            if (idRules != null)
                candidates.addAll(idRules);
        }
        // log.trace("After IDs {} total candidates.", candidates.size());
        
        // match elements
        final String name = effectiveMatcher.elementName(e);
        if (name != null) {
            final List<OrderedRule> nameRules = holder.get(HolderItem.ELEMENT, name.toLowerCase());
            if (nameRules != null)
                candidates.addAll(nameRules);
        }
        // log.trace("After ELEMENTs {} total candidates.", candidates.size());

        // others
        candidates.addAll(holder.get(HolderItem.OTHER, null));

        final int totalCandidates = candidates.size();
        final int netCandidates = elementRuleSets == null ? totalCandidates : totalCandidates + elementRuleSets.length;

        // log.debug("Totally {} candidates.", totalCandidates);

        // transform to array to speed up traversal
        // and sort rules in order as they were found in CSS definition
        final OrderedRule[] clist = (OrderedRule[]) candidates.toArray(new OrderedRule[netCandidates]);
        Arrays.sort(clist, 0, totalCandidates);

        // Append the element rules
        if (elementRuleSets != null) {
          final int lastOrder = totalCandidates > 0 ? clist[totalCandidates-1].getOrder() : 0;
          for (int i = 0; i < elementRuleSets.length; i++) {
            clist[totalCandidates + i] = new OrderedRule(elementRuleSets[i], lastOrder + i);
          }
        }

        // NOTE: The following trace statement creates a lot of memory pressure
        // log.trace("With values: {}", Arrays.toString(clist));

        return clist;
	}

	static NodeData makeNodeData(final List<Declaration> decls)
	{
		final NodeData main = CSSFactory.createNodeData();
        for (final Declaration d : decls)
            main.push(d);
        
        return main;
	}

    /**
     * Computes the resolved custom properties for an element from its sorted declarations and
     * the parent element's custom properties.
     *
     * @param decls the element's declarations sorted in cascade order (may be {@code null})
     * @param parentVars the parent's resolved custom properties (may be {@code null})
     * @return the element's immutable {@link CustomProperties}
     */
    public static CustomProperties computeCustomProperties(final List<Declaration> decls, CustomProperties parentVars)
    {
        if (parentVars == null)
            parentVars = CustomProperties.EMPTY;
        if (decls == null || decls.isEmpty())
            return parentVars;

        Map<String, List<Term<?>>> declared = null;
        for (final Declaration d : decls) {
            final String prop = d.getProperty();
            if (prop != null && prop.startsWith("--")) {
                if (declared == null)
                    declared = new LinkedHashMap<>();
                declared.put(prop, d.asList());
            }
        }
        if (declared == null)
            return parentVars;

        final Map<String, List<Term<?>>> resolvedLocal = new LinkedHashMap<>();
        final Set<String> visiting = new HashSet<>();
        final Set<String> invalid = new HashSet<>();

        for (final String prop : declared.keySet()) {
            resolveCustomProperty(prop, declared, parentVars, resolvedLocal, visiting, invalid);
        }

        final Map<String, List<Term<?>>> merged = new LinkedHashMap<>(parentVars.asMap());
        for (final String inv : invalid)
            merged.remove(inv);
        merged.putAll(resolvedLocal);
        return CustomProperties.of(merged);
    }

    /**
     * Substitutes {@code var()} references in the given declarations using the provided custom
     * properties, and filters out custom property ({@code --*}) declarations.
     * Original declarations are never mutated.
     *
     * @param decls the element's declarations (may be {@code null})
     * @param vars the element's resolved custom properties (may be {@code null})
     * @return the list of declarations ready to be pushed into {@link NodeData}
     */
    public static List<Declaration> substituteVars(final List<Declaration> decls, CustomProperties vars)
    {
        if (decls == null || decls.isEmpty())
            return Collections.emptyList();
        if (vars == null)
            vars = CustomProperties.EMPTY;

        boolean hasCustomOrVar = false;
        for (final Declaration d : decls) {
            final String prop = d.getProperty();
            if ((prop != null && prop.startsWith("--")) || containsVar(d)) {
                hasCustomOrVar = true;
                break;
            }
        }
        if (!hasCustomOrVar)
            return decls;

        final CustomProperties resolvedVars = vars;
        final VarResolver resolver = resolvedVars::get;
        final List<Declaration> result = new ArrayList<>(decls.size());
        for (final Declaration d : decls) {
            final String prop = d.getProperty();
            if (prop != null && prop.startsWith("--"))
                continue;
            if (!containsVar(d)) {
                result.add(d);
                continue;
            }
            final List<Term<?>> substituted = substituteDeclarationTerms(d.asList(), resolver);
            if (substituted == null || substituted.isEmpty()) {
                result.add(copyWithTerms(d, Collections.singletonList(CSSFactory.getTermFactory().createIdent("unset"))));
            } else {
                result.add(copyWithTerms(d, substituted));
            }
        }
        return result;
    }

    @FunctionalInterface
    private interface VarResolver {
        List<Term<?>> resolve(String name);
    }

    private static List<Term<?>> resolveCustomProperty(
            final String name,
            final Map<String, List<Term<?>>> declared,
            final CustomProperties parentVars,
            final Map<String, List<Term<?>>> resolvedLocal,
            final Set<String> visiting,
            final Set<String> invalid)
    {
        if (invalid.contains(name))
            return null;
        if (resolvedLocal.containsKey(name))
            return resolvedLocal.get(name);
        if (!declared.containsKey(name))
            return parentVars.get(name);
        if (!visiting.add(name)) {
            invalid.add(name);
            return null;
        }

        final List<Term<?>> rawTerms = declared.get(name);
        List<Term<?>> resolved = null;
        if (rawTerms.size() == 1 && rawTerms.get(0) instanceof TermIdent) {
            final String kw = ((TermIdent) rawTerms.get(0)).getValue();
            if ("initial".equalsIgnoreCase(kw)) {
                visiting.remove(name);
                invalid.add(name);
                return null;
            } else if ("inherit".equalsIgnoreCase(kw) || "unset".equalsIgnoreCase(kw)) {
                visiting.remove(name);
                final List<Term<?>> pv = parentVars.get(name);
                if (pv == null) {
                    invalid.add(name);
                    return null;
                }
                resolvedLocal.put(name, pv);
                return pv;
            }
        }

        if (!containsVar(rawTerms)) {
            resolved = rawTerms;
        } else {
            resolved = substituteDeclarationTerms(rawTerms,
                    ref -> resolveCustomProperty(ref, declared, parentVars, resolvedLocal, visiting, invalid));
        }

        visiting.remove(name);
        if (resolved == null || invalid.contains(name)) {
            invalid.add(name);
            return null;
        }
        resolvedLocal.put(name, resolved);
        return resolved;
    }

    private static boolean containsVar(final List<Term<?>> terms)
    {
        for (final Term<?> t : terms) {
            if (t instanceof TermFunction.Var)
                return true;
            if (t instanceof TermList && containsVar((TermList) t))
                return true;
        }
        return false;
    }

    private static List<Term<?>> substituteDeclarationTerms(final List<Term<?>> terms, final VarResolver resolver)
    {
        final List<Term<?>> result = new ArrayList<>(terms.size());
        for (final Term<?> t : terms) {
            if (t instanceof TermFunction.Var) {
                if (!appendResolvedVarToDeclaration((TermFunction.Var) t, t.getOperator(), resolver, result))
                    return null;
            } else if (t instanceof TermFunction) {
                final Term<?> rebuilt = substituteFunction((TermFunction) t, t.getOperator(), resolver);
                if (rebuilt == null)
                    return null;
                result.add(rebuilt);
            } else {
                result.add(t);
            }
        }
        if (!result.isEmpty() && result.get(0).getOperator() != null) {
            result.set(0, result.get(0).shallowClone().setOperator(null));
        }
        return result;
    }

    private static List<Term<?>> substituteFunctionArgs(final List<Term<?>> args, final VarResolver resolver)
    {
        final List<Term<?>> result = new ArrayList<>(args.size());
        for (final Term<?> t : args) {
            if (t instanceof TermFunction.Var) {
                if (!appendResolvedVarToFunctionArgs((TermFunction.Var) t, resolver, result))
                    return null;
            } else if (t instanceof TermFunction) {
                final Term<?> rebuilt = substituteFunction((TermFunction) t, t.getOperator(), resolver);
                if (rebuilt == null)
                    return null;
                result.add(rebuilt);
            } else {
                result.add(t);
            }
        }
        return result;
    }

    private static Term<?> substituteFunction(final TermFunction fn, final Term.Operator outerOp, final VarResolver resolver)
    {
        if (!containsVar(fn))
            return fn;
        final List<Term<?>> newArgs = substituteFunctionArgs(fn, resolver);
        if (newArgs == null)
            return null;

        final TermFactory tf = CSSFactory.getTermFactory();
        final String fname = fn.getFunctionName();
        final Term<?> rebuilt;
        if ("calc".equals(fname)) {
            rebuilt = tf.createCalc(newArgs);
        } else {
            final TermFunction created = tf.createFunction(fname, newArgs);
            if (created == null)
                return null;
            final TermColor color = tf.createColor(created);
            if (color != null) {
                rebuilt = color;
            } else {
                final TermRect rect = tf.createRect(created);
                rebuilt = (rect != null) ? rect : created;
            }
        }
        if (rebuilt == null)
            return null;
        return cloneWithOperator(rebuilt, outerOp);
    }

    private static boolean appendResolvedVarToDeclaration(
            final TermFunction.Var varTerm,
            final Term.Operator outerOp,
            final VarResolver resolver,
            final List<Term<?>> out)
    {
        if (!varTerm.isValid())
            return false;

        final List<Term<?>> value = resolver.resolve(varTerm.getProperty());
        if (value != null) {
            for (int i = 0; i < value.size(); i++) {
                final Term<?> vt = value.get(i);
                out.add(i == 0 ? cloneWithOperator(vt, outerOp) : vt);
            }
            return true;
        }

        final List<Term<?>> fallback = varTerm.getDefaultTerms();
        if (fallback == null)
            return false;
        final List<Term<?>> resolvedFallback = substituteFunctionArgs(fallback, resolver);
        if (resolvedFallback == null)
            return false;

        Term.Operator pendingOp = outerOp;
        for (final Term<?> ft : resolvedFallback) {
            if (ft instanceof TermOperator) {
                final char ch = ((TermOperator) ft).getValue();
                if (ch == ',') {
                    pendingOp = Term.Operator.COMMA;
                } else if (ch == '/') {
                    pendingOp = Term.Operator.SLASH;
                } else {
                    out.add(cloneWithOperator(ft, pendingOp));
                    pendingOp = Term.Operator.SPACE;
                }
            } else {
                out.add(cloneWithOperator(ft, pendingOp));
                pendingOp = Term.Operator.SPACE;
            }
        }
        return true;
    }

    private static boolean appendResolvedVarToFunctionArgs(
            final TermFunction.Var varTerm,
            final VarResolver resolver,
            final List<Term<?>> out)
    {
        if (!varTerm.isValid())
            return false;

        final TermFactory tf = CSSFactory.getTermFactory();
        final String fname = varTerm.getFunctionName();
        final boolean negated = fname != null && fname.startsWith("-");

        final List<Term<?>> value = resolver.resolve(varTerm.getProperty());
        if (value != null) {
            if (negated)
                out.add(tf.createOperator('-'));
            for (int i = 0; i < value.size(); i++) {
                final Term<?> vt = value.get(i);
                if (i > 0) {
                    if (vt.getOperator() == Term.Operator.COMMA) {
                        out.add(tf.createOperator(','));
                    } else if (vt.getOperator() == Term.Operator.SLASH) {
                        out.add(tf.createOperator('/'));
                    }
                }
                out.add(cloneWithOperator(vt, null));
            }
            return true;
        }

        final List<Term<?>> fallback = varTerm.getDefaultTerms();
        if (fallback == null)
            return false;
        final List<Term<?>> resolvedFallback = substituteFunctionArgs(fallback, resolver);
        if (resolvedFallback == null)
            return false;

        if (negated)
            out.add(tf.createOperator('-'));
        out.addAll(resolvedFallback);
        return true;
    }

    private static Term<?> cloneWithOperator(final Term<?> term, final Term.Operator op)
    {
        if (term.getOperator() == op)
            return term;
        return term.shallowClone().setOperator(op);
    }

    private static Declaration copyWithTerms(final Declaration d, final List<Term<?>> terms)
    {
        final Declaration copy;
        if (d instanceof AssignedDeclaration) {
            final AssignedDeclaration ad = (AssignedDeclaration) d;
            copy = new AssignedDeclaration(ad, ad.spec, ad.origin);
        } else {
            copy = CSSFactory.getRuleFactory().createDeclaration(d);
        }
        copy.replaceAll(terms);
        return copy;
    }
    
	/**
	 * Classifies the rules in all the style sheets.
	 * @param mediaspec The specification of the media for evaluating the media queries.
	 */
	static void classifyAllSheets(final List<StyleSheet> sheets, final Holder rules, final MediaSpec mediaspec)
	{
		final Counter orderCounter = new Counter();
		final Map<StyleSheet.Origin, LayerNode> originLayers = new EnumMap<>(StyleSheet.Origin.class);
	    for (final StyleSheet sheet : sheets) {
	        StyleSheet.Origin origin = (sheet.getOrigin() != null) ? sheet.getOrigin() : StyleSheet.Origin.AUTHOR;
	        LayerNode root = originLayers.get(origin);
	        if (root == null) {
	            root = new LayerNode();
	            originLayers.put(origin, root);
	        }
	        classifyRuleList(sheet, mediaspec, rules, orderCounter, root);
	    }
	    for (LayerNode root : originLayers.values()) {
	        root.finalizeChildOrders();
	    }

		// logging
		if (log.isDebugEnabled()) {
			log.debug("For media \"{}\" we have {} rules", mediaspec, rules.contentCount());
			if(log.isTraceEnabled()) {
				log.trace("Detailed view: \n{}", rules);
			}
		}
	}
	
	static boolean elementSelectorMatches(final Selector s, final Element e, final ElementMatcher matcher, final MatchCondition matchCond) {
		return s.matches(e, matcher, matchCond);
	}

    private static boolean nodeSelectorMatches(final Selector s, final Node n, final ElementMatcher matcher, final MatchCondition matchCond) {
        if (n.getNodeType() == Node.ELEMENT_NODE) {
            return s.matches((Element) n, matcher, matchCond);
        } else {
            return false;
        }
    }
    
	static List<Declaration> computeDeclarations(final Element e, final PseudoElementType pseudo, final OrderedRule[] clist, final ElementMatcher matcher, final MatchCondition matchCond) {
		// resulting list of declaration for this element with no pseudo-selectors (main list)(local cache)
        final List<Declaration> eldecl = new ArrayList<Declaration>();
        
        // for all candidates
        for (final OrderedRule orule : clist) {
            
            final RuleSet rule = orule.getRule();
            final StyleSheet sheet = rule.getStyleSheet();
            final StyleSheet.Origin origin = (sheet == null) ? StyleSheet.Origin.AGENT : sheet.getOrigin();
            
            // for all selectors inside
            for (final CombinedSelector s : rule.getSelectors()) {
                if (s.isEmpty()) {
                    continue;
                }

                final PseudoElementType ptype = s.getPseudoElementType();
                if (ptype != pseudo) {
                    continue;
                }

                if (!AnalyzerUtil.matchSelector(s, e, matcher, matchCond)) {
                    log.trace("CombinedSelector \"{}\" NOT matched!", s);
                    continue;
                }

                log.trace("CombinedSelector \"{}\" matched", s);

                // add to the resulting list
                final CombinedSelector.Specificity spec = s.computeSpecificity();
                final int layerOrder = orule.getLayerOrder();
                for (final Declaration d : rule)
                    eldecl.add(new AssignedDeclaration(d, spec, origin, layerOrder));
            }
        }

        // sort declarations
        Collections.sort(eldecl); //sort the main list
        log.debug("Sorted {} declarations.", eldecl.size());
        log.trace("With values: {}", eldecl);
        
        return eldecl;
	}
    
    public static boolean hasPseudoSelector(final OrderedRule[] rules, final Element e, final MatchCondition matchCond, PseudoClassType pd)
    {
		for (final OrderedRule rule : rules) {
			for (final CombinedSelector cs : rule.getRule().getSelectors()) {
				final Selector lastSelector = cs.get(cs.size() - 1);
				if (lastSelector.hasPseudoClass(pd)) {
					return true;
				}
			}
		}
		return false;
	}

    public static boolean hasPseudoSelectorForAncestor(final OrderedRule[] rules, final Element e, final Element targetAncestor, final ElementMatcher matcher, final MatchCondition matchCond, PseudoClassType pd)
    {
		for (final OrderedRule rule : rules) {
			for (final CombinedSelector cs : rule.getRule().getSelectors()) {
				if (hasPseudoSelectorForAncestor(cs, e, targetAncestor, matcher, matchCond, pd)) {
					return true;
				}
			}
		}
		return false;
    }

    private static boolean hasPseudoSelectorForAncestor(final CombinedSelector sel, final Element e, final Element targetAncestor, final ElementMatcher matcher, final MatchCondition matchCond, PseudoClassType pd)
    {
        boolean retval = false;
        Selector.Combinator combinator = null;
        Element current = e;
        // traverse simple selector backwards
        for (int i = sel.size() - 1; i >= 0; i--) {
            // last simple selector
            final Selector s = sel.get(i);

            // decide according to combinator anti-pattern
            if (combinator == null) {
                retval = elementSelectorMatches(s, current, matcher, matchCond);
            } else if (combinator == Selector.Combinator.ADJACENT) {
                Node adjacent = current;
                do {
                    adjacent = adjacent.getPreviousSibling();
                } while (adjacent != null && adjacent.getNodeType() != Node.ELEMENT_NODE);
                retval = false;
                if (adjacent != null && adjacent.getNodeType() == Node.ELEMENT_NODE)
                {
                    current = (Element) adjacent; 
                    retval = elementSelectorMatches(s, current, matcher, matchCond);
                }
            } else if (combinator == Selector.Combinator.PRECEDING) {
                Node preceding = current.getPreviousSibling();
                retval = false;
                do
                {
                    if (preceding != null)
                    {
                        if (nodeSelectorMatches(s, preceding, matcher, matchCond))
                        {
                            current = (Element) preceding;
                            retval = true;
                        }
                        else
                            preceding = preceding.getPreviousSibling();
                    }
                } while (!retval && preceding != null);
            } else if (combinator == Selector.Combinator.DESCENDANT) {
                Node ancestor = current.getParentNode();
                retval = false;
                do
                {
                    if (ancestor != null)
                    {
                        if (nodeSelectorMatches(s, ancestor, matcher, matchCond))
                        {
                            current = (Element) ancestor;
                            retval = true;
                        }
                        else
                            ancestor = ancestor.getParentNode();
                    }
                } while (!retval && ancestor != null);
            } else if (combinator == Selector.Combinator.CHILD) {
                final Node parent = current.getParentNode();
                retval = false;
                if (parent != null && parent.getNodeType() == Node.ELEMENT_NODE)
                {
                    current = (Element) parent;
                    retval = elementSelectorMatches(s, current, matcher, matchCond);
                }
            }

            // set combinator for next loop
            combinator = s.getCombinator();

            // leave loop if not matched
            if (!retval) {
                break;
            } else if (current == targetAncestor) {
                return s.hasPseudoClass(pd);
            }
        }
        return false;
    }

    protected static boolean matchSelector(final CombinedSelector sel, final Element e, final ElementMatcher matcher, final MatchCondition matchCond)
    {
        boolean retval = false;
        Selector.Combinator combinator = null;
        Element current = e;
        // traverse simple selector backwards
        for (int i = sel.size() - 1; i >= 0; i--) {
            // last simple selector
            final Selector s = sel.get(i);
            log.trace("Iterating loop with selector {}, combinator {}",
                    s, combinator);

            // decide according to combinator anti-pattern
            if (combinator == null) {
                retval = elementSelectorMatches(s, current, matcher, matchCond);
            } else if (combinator == Selector.Combinator.ADJACENT) {
                Node adjacent = current;
                do {
                    adjacent = adjacent.getPreviousSibling();
                } while (adjacent != null && adjacent.getNodeType() != Node.ELEMENT_NODE);
                retval = false;
                if (adjacent != null && adjacent.getNodeType() == Node.ELEMENT_NODE)
                {
                    current = (Element) adjacent; 
                    retval = elementSelectorMatches(s, current, matcher, matchCond);
                }
            } else if (combinator == Selector.Combinator.PRECEDING) {
                Node preceding = current.getPreviousSibling();
                retval = false;
                do
                {
                    if (preceding != null)
                    {
                        if (nodeSelectorMatches(s, preceding, matcher, matchCond))
                        {
                            current = (Element) preceding;
                            retval = true;
                        }
                        else
                            preceding = preceding.getPreviousSibling();
                    }
                } while (!retval && preceding != null);
            } else if (combinator == Selector.Combinator.DESCENDANT) {
                Node ancestor = current.getParentNode();
                retval = false;
                do
                {
                    if (ancestor != null)
                    {
                        if (nodeSelectorMatches(s, ancestor, matcher, matchCond))
                        {
                            current = (Element) ancestor;
                            retval = true;
                        }
                        else
                            ancestor = ancestor.getParentNode();
                    }
                } while (!retval && ancestor != null);
            } else if (combinator == Selector.Combinator.CHILD) {
                final Node parent = current.getParentNode();
                retval = false;
                if (parent != null && parent.getNodeType() == Node.ELEMENT_NODE)
                {
                    current = (Element) parent;
                    retval = elementSelectorMatches(s, current, matcher, matchCond);
                }
            }

            // set combinator for next loop
            combinator = s.getCombinator();

            // leave loop if not matched
            if (!retval)
                break;
        }
        return retval;
    }
    
	private static final HolderSelector OTHER_SELECTOR = new HolderSelector(HolderItem.OTHER, null);

	/**
	 * Classifies a combined selector into its single most-selective holder bucket:
	 * ID &gt; CLASS &gt; non-wildcard ELEMENT &gt; OTHER.
	 *
	 * @param selector
	 *            CombinedSelector of a rule
	 * @return HolderSelector for the single most-selective bucket, or {@code null} if empty
	 */
	private static HolderSelector classifySelector(final CombinedSelector selector) {

		try {
			// last simple selector decides about the whole selector
			final Selector last = selector.getLastSelector();

			// 1. ID is most selective
			final String id = last.getIDName();
			if (id != null && !id.isEmpty()) {
				return new HolderSelector(HolderItem.ID, id.toLowerCase());
			}

			// 2. Class name
			final String className = last.getClassName();
			if (className != null && !className.isEmpty()) {
				return new HolderSelector(HolderItem.CLASS, className.toLowerCase());
			}

			// 3. Non-wildcard element name
			final String element = last.getElementName();
			if (element != null && !element.isEmpty() && !Selector.ElementName.WILDCARD.equals(element)) {
				return new HolderSelector(HolderItem.ELEMENT, element.toLowerCase());
			}

			// 4. Everything else (wildcard, attribute-only, pseudo-only, etc.)
			return OTHER_SELECTOR;

		} catch (final UnsupportedOperationException e) {
			log
					.error("CombinedSelector does not include any selector, this should not happen!");
			return null;
		}
	}

	static final class LayerNode {
		private final Map<String, LayerNode> namedChildren = new HashMap<>();
		private final List<LayerNode> children = new ArrayList<>();
		private int order = Integer.MAX_VALUE;

		LayerNode getOrCreatePath(List<String> segments) {
			LayerNode cur = this;
			for (String seg : segments) {
				cur = cur.getOrCreateChild(seg);
			}
			return cur;
		}

		private LayerNode getOrCreateChild(String name) {
			LayerNode child = namedChildren.get(name);
			if (child == null) {
				child = new LayerNode();
				namedChildren.put(name, child);
				children.add(child);
			}
			return child;
		}

		LayerNode createAnonymousChild() {
			LayerNode child = new LayerNode();
			children.add(child);
			return child;
		}

		void finalizeChildOrders() {
			Counter counter = new Counter();
			for (LayerNode child : children) {
				child.assignOrders(counter);
			}
		}

		private void assignOrders(Counter counter) {
			for (LayerNode child : children) {
				child.assignOrders(counter);
			}
			this.order = counter.getAndIncrement();
		}

		int getOrder() {
			return order;
		}
	}

	private static class Counter {
		private int count = 0;
		public int getAndIncrement() {
			return count++;
		}
	}

	private static void classifyRuleSet(final RuleSet ruleset, final Holder rules,
			final Counter orderCounter, final LayerNode currentLayer) {
		final CombinedSelector[] selectors = ruleset.getSelectors();
		if (selectors == null || selectors.length == 0) {
			return;
		}

		final OrderedRule orule = new OrderedRule(ruleset, orderCounter.getAndIncrement(), currentLayer);
		if (selectors.length == 1) {
			final HolderSelector h = classifySelector(selectors[0]);
			if (h != null) {
				rules.insert(h.item, h.key, orule);
			}
			return;
		}

		boolean addedToOther = false;
		Set<String> seenElements = null;
		Set<String> seenIds = null;
		Set<String> seenClasses = null;

		for (final CombinedSelector s : selectors) {
			final HolderSelector h = classifySelector(s);
			if (h == null) {
				continue;
			}
			switch (h.item) {
			case OTHER:
				if (!addedToOther) {
					rules.insert(HolderItem.OTHER, null, orule);
					addedToOther = true;
				}
				break;
			case ELEMENT:
				if (seenElements == null) {
					seenElements = new HashSet<String>();
				}
				if (seenElements.add(h.key)) {
					rules.insert(HolderItem.ELEMENT, h.key, orule);
				}
				break;
			case ID:
				if (seenIds == null) {
					seenIds = new HashSet<String>();
				}
				if (seenIds.add(h.key)) {
					rules.insert(HolderItem.ID, h.key, orule);
				}
				break;
			case CLASS:
				if (seenClasses == null) {
					seenClasses = new HashSet<String>();
				}
				if (seenClasses.add(h.key)) {
					rules.insert(HolderItem.CLASS, h.key, orule);
				}
				break;
			default:
				rules.insert(h.item, h.key, orule);
				break;
			}
		}
	}

	/**
	 * Recursively divides rules in a rule container into holder categories while tracking cascade layers.
	 */
	private static void classifyRuleList(final Iterable<? extends Rule<?>> ruleList, final MediaSpec mediaspec,
			final Holder rules, final Counter orderCounter, final LayerNode currentLayer) {

		for (final Rule<?> rule : ruleList) {
			// this rule conforms to all media
			if (rule instanceof RuleSet) {
				classifyRuleSet((RuleSet) rule, rules, orderCounter, currentLayer);
			}
			// this rule conforms to different media
			else if (rule instanceof RuleMedia) {
				final RuleMedia rulemedia = (RuleMedia) rule;

				boolean mediaValid = false;
                if(rulemedia.getMediaQueries()==null || rulemedia.getMediaQueries().isEmpty()) {
                    //no media queries actually
                    mediaValid = mediaspec.matchesEmpty();
                } else {
                    //find a matching query
    				for (final MediaQuery media : rulemedia.getMediaQueries()) {
                        if (mediaspec.matches(media)) {
                            mediaValid = true;
                            break;
                        }
    				}
                }
				
                if (mediaValid)
                {
                    classifyRuleList(rulemedia, mediaspec, rules, orderCounter, currentLayer);
                }
			}
			else if (rule instanceof RuleLayer) {
				final RuleLayer rulelayer = (RuleLayer) rule;
				if (rulelayer.isStatement()) {
					for (final List<String> segs : rulelayer.getLayerNameSegments()) {
						if (segs != null && !segs.isEmpty()) {
							currentLayer.getOrCreatePath(segs);
						}
					}
				} else {
					final LayerNode targetLayer;
					if (rulelayer.isAnonymous()) {
						targetLayer = currentLayer.createAnonymousChild();
					} else {
						List<List<String>> allSegs = rulelayer.getLayerNameSegments();
						targetLayer = (!allSegs.isEmpty() && !allSegs.get(0).isEmpty())
								? currentLayer.getOrCreatePath(allSegs.get(0))
								: currentLayer.createAnonymousChild();
					}
					classifyRuleList(rulelayer, mediaspec, rules, orderCounter, targetLayer);
				}
			}
		}
	}

}
