package cz.vutbr.web.csskit.fn;

import cz.vutbr.web.css.*;
import cz.vutbr.web.csskit.TermFunctionImpl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The {@code var(--name[, fallback])} function. Everything after the first comma is the fallback
 * value; it may consist of any number of terms including further commas.
 */
public class VarImpl extends TermFunctionImpl implements TermFunction.Var {

    private String property;
    private List<Term<?>> defaultTerms;

    public VarImpl() {
        setValid(false); //arguments are required
    }

    @Override
    public String getProperty() {
        return property;
    }

    @Override
    public Term<?> getDefaultTerm() {
        return (defaultTerms != null && defaultTerms.size() == 1) ? defaultTerms.get(0) : null;
    }

    @Override
    public List<Term<?>> getDefaultTerms() {
        return defaultTerms;
    }

    @Override
    public boolean hasEmptyValueFallback() {
        return defaultTerms != null && defaultTerms.isEmpty();
    }

    @Override
    public TermList setValue(List<Term<?>> value)
    {
        super.setValue(value);
        property = null;
        defaultTerms = null;

        final List<Term<?>> terms = getValue();
        final int sep = terms.indexOf(DEFAULT_ARG_SEP);
        final List<Term<?>> nameTerms = (sep < 0) ? terms : terms.subList(0, sep);

        boolean valid = false;
        if (nameTerms.size() == 1 && nameTerms.get(0) instanceof TermIdent) {
            final String name = ((TermIdent) nameTerms.get(0)).getValue();
            if (name != null && name.startsWith("--") && name.length() > 2) {
                property = name;
                valid = true;
            }
        }
        if (sep >= 0) {
            defaultTerms = Collections.unmodifiableList(new ArrayList<>(terms.subList(sep + 1, terms.size())));
        }
        setValid(valid);
        return this;
    }
}
