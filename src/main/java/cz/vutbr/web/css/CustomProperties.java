package cz.vutbr.web.css;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An immutable set of computed custom property values (CSS variables, e.g. {@code --main-color})
 * that apply to an element.
 * <p>
 * The values are already resolved, i.e. they do not contain any {@code var()} references.
 * Instances are never modified once created; computing the custom properties of a child element
 * always yields a new instance (or the parent instance itself when the child declares no custom
 * properties). This makes it safe to share an instance between elements and to pass it
 * between independent style computations.
 * <p>
 * The {@link Term} objects contained in the value lists are shared and must be treated as read-only.
 *
 * @see cz.vutbr.web.css.TermFunction.Var
 */
public final class CustomProperties {

    /** An empty set of custom properties (e.g. for the root element). */
    public static final CustomProperties EMPTY = new CustomProperties(Collections.emptyMap());

    private final Map<String, List<Term<?>>> values;

    private CustomProperties(Map<String, List<Term<?>>> values) {
        this.values = values;
    }

    /**
     * Creates a new instance from the given map of property names to (resolved) values.
     * The map and the lists are copied.
     *
     * @param values a map of custom property names (including the leading {@code --}) to their values
     * @return the new instance
     */
    public static CustomProperties of(Map<String, ? extends List<Term<?>>> values) {
        if (values == null || values.isEmpty())
            return EMPTY;
        final Map<String, List<Term<?>>> copy = new LinkedHashMap<>(values.size());
        for (Map.Entry<String, ? extends List<Term<?>>> entry : values.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return new CustomProperties(Collections.unmodifiableMap(copy));
    }

    /**
     * Obtains the value of a custom property.
     *
     * @param name the property name including the leading {@code --}
     * @return an unmodifiable list of terms or {@code null} when the property is not defined.
     *         An empty list means that the property is defined with an empty value.
     */
    public List<Term<?>> get(String name) {
        return values.get(name);
    }

    /**
     * Checks whether a custom property is defined.
     *
     * @param name the property name including the leading {@code --}
     * @return {@code true} when the property is defined
     */
    public boolean contains(String name) {
        return values.containsKey(name);
    }

    /**
     * @return an unmodifiable set of the names of all the defined custom properties
     */
    public Set<String> getNames() {
        return values.keySet();
    }

    /**
     * @return an unmodifiable map view of all the custom properties
     */
    public Map<String, List<Term<?>>> asMap() {
        return values;
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    public int size() {
        return values.size();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (!(obj instanceof CustomProperties))
            return false;
        return values.equals(((CustomProperties) obj).values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, List<Term<?>>> entry : values.entrySet()) {
            if (!first)
                sb.append("; ");
            sb.append(entry.getKey()).append(": ");
            for (Term<?> t : entry.getValue())
                sb.append(t);
            first = false;
        }
        return sb.append('}').toString();
    }

}
