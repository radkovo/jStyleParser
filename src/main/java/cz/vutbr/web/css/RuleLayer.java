package cz.vutbr.web.css;

import java.util.List;

/**
 * Contains CSS rules or layer ordering statements associated with {@code @layer}.
 */
public interface RuleLayer extends RuleBlock<RuleBlock<?>>, PrettyOutput {

    /**
     * Returns formatted dot-joined layer names declared by this rule.
     * Empty list for anonymous layer blocks ({@code @layer { ... }}).
     * @return List of layer names
     */
    List<String> getNames();

    /**
     * Sets layer names from formatted dot-joined strings.
     * @param names List of layer names
     * @return Modified instance
     */
    RuleLayer setNames(List<String> names);

    /**
     * Convenience getter for a single layer name (e.g. a layer block or single-name statement).
     * @return The single layer name, or {@code null} if anonymous or multiple names are present
     */
    String getName();

    /**
     * Convenience setter for a single layer name.
     * @param name Layer name (may be dot-separated for nested layers), or {@code null} for anonymous
     * @return Modified instance
     */
    RuleLayer setName(String name);

    /**
     * Returns each layer name as a list of unescaped segment identifiers.
     * For example, {@code @layer framework.utilities} yields {@code [["framework", "utilities"]]},
     * whereas {@code @layer foo\.bar} yields {@code [["foo.bar"]]}.
     * @return List of layer name segment lists
     */
    List<List<String>> getLayerNameSegments();

    /**
     * Sets layer names as lists of unescaped segment identifiers.
     * @param segments List of layer name segment lists
     * @return Modified instance
     */
    RuleLayer setLayerNameSegments(List<List<String>> segments);

    /**
     * Indicates whether this rule is a layer statement ({@code @layer a, b;}) rather than
     * a layer block ({@code @layer a { ... }} or {@code @layer { ... }}).
     * @return {@code true} if this is a layer statement
     */
    boolean isStatement();

    /**
     * Sets whether this rule is a layer statement.
     * @param statement {@code true} for a layer statement, {@code false} for a layer block
     * @return Modified instance
     */
    RuleLayer setStatement(boolean statement);

    /**
     * Indicates whether this rule is an anonymous layer block ({@code @layer { ... }}).
     * @return {@code true} if this is an anonymous layer block
     */
    boolean isAnonymous();
}
