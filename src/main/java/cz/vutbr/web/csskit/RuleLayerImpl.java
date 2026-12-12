package cz.vutbr.web.csskit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.unbescape.css.CssEscape;

import cz.vutbr.web.css.PrettyOutput;
import cz.vutbr.web.css.Rule;
import cz.vutbr.web.css.RuleBlock;
import cz.vutbr.web.css.RuleLayer;
import cz.vutbr.web.css.StyleSheet;

/**
 * Implementation of {@link RuleLayer} for CSS Cascade Layers ({@code @layer}).
 */
public class RuleLayerImpl extends AbstractRuleBlock<RuleBlock<?>> implements RuleLayer {

    protected List<List<String>> layerNameSegments;
    protected boolean statement;

    protected RuleLayerImpl() {
        this.layerNameSegments = Collections.emptyList();
        this.statement = false;
    }

    @Override
    public List<String> getNames() {
        if (layerNameSegments == null || layerNameSegments.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<>(layerNameSegments.size());
        for (List<String> segments : layerNameSegments) {
            names.add(formatSegments(segments));
        }
        return Collections.unmodifiableList(names);
    }

    @Override
    public RuleLayer setNames(List<String> names) {
        if (names == null || names.isEmpty()) {
            this.layerNameSegments = Collections.emptyList();
            return this;
        }
        List<List<String>> parsed = new ArrayList<>(names.size());
        for (String name : names) {
            if (name != null && !name.isEmpty()) {
                parsed.add(Collections.unmodifiableList(Arrays.asList(name.split("\\."))));
            }
        }
        this.layerNameSegments = Collections.unmodifiableList(parsed);
        return this;
    }

    @Override
    public String getName() {
        if (layerNameSegments == null || layerNameSegments.size() != 1) {
            return null;
        }
        return formatSegments(layerNameSegments.get(0));
    }

    @Override
    public RuleLayer setName(String name) {
        if (name == null || name.isEmpty()) {
            this.layerNameSegments = Collections.emptyList();
        } else {
            this.layerNameSegments = Collections.singletonList(
                    Collections.unmodifiableList(Arrays.asList(name.split("\\."))));
        }
        return this;
    }

    @Override
    public List<List<String>> getLayerNameSegments() {
        return (layerNameSegments != null) ? layerNameSegments : Collections.emptyList();
    }

    @Override
    public RuleLayer setLayerNameSegments(List<List<String>> segments) {
        if (segments == null || segments.isEmpty()) {
            this.layerNameSegments = Collections.emptyList();
            return this;
        }
        List<List<String>> copy = new ArrayList<>(segments.size());
        for (List<String> seg : segments) {
            if (seg != null && !seg.isEmpty()) {
                copy.add(Collections.unmodifiableList(new ArrayList<>(seg)));
            }
        }
        this.layerNameSegments = Collections.unmodifiableList(copy);
        return this;
    }

    @Override
    public boolean isStatement() {
        return statement;
    }

    @Override
    public RuleLayer setStatement(boolean statement) {
        this.statement = statement;
        return this;
    }

    @Override
    public boolean isAnonymous() {
        return !statement && (layerNameSegments == null || layerNameSegments.isEmpty());
    }

    @Override
    public void setStyleSheet(StyleSheet stylesheet) {
        super.setStyleSheet(stylesheet);
        for (RuleBlock<?> rule : list) {
            rule.setStyleSheet(stylesheet);
        }
    }

    @Override
    public boolean add(RuleBlock<?> element) {
        if (this.stylesheet != null && element != null) {
            element.setStyleSheet(this.stylesheet);
        }
        return super.add(element);
    }

    @Override
    public void add(int index, RuleBlock<?> element) {
        if (this.stylesheet != null && element != null) {
            element.setStyleSheet(this.stylesheet);
        }
        super.add(index, element);
    }

    @Override
    public Rule<RuleBlock<?>> replaceAll(List<RuleBlock<?>> replacement) {
        if (this.stylesheet != null && replacement != null) {
            for (RuleBlock<?> element : replacement) {
                if (element != null) {
                    element.setStyleSheet(this.stylesheet);
                }
            }
        }
        return super.replaceAll(replacement);
    }

    @Override
    public String toString() {
        return this.toString(0);
    }

    @Override
    public String toString(int depth) {
        StringBuilder sb = new StringBuilder();
        OutputUtil.appendTimes(sb, OutputUtil.DEPTH_DELIM, depth);
        sb.append(OutputUtil.LAYER_KEYWORD);

        List<String> names = getNames();
        if (!names.isEmpty()) {
            sb.append(OutputUtil.SPACE_DELIM);
            OutputUtil.appendList(sb, names, OutputUtil.LAYER_DELIM);
        }

        if (statement) {
            sb.append(OutputUtil.LINE_CLOSING);
        } else {
            sb.append(OutputUtil.RULE_OPENING);
            boolean firstRun = true;
            for (RuleBlock<?> rule : list) {
                if (!firstRun) {
                    sb.append(OutputUtil.RULE_DELIM);
                } else {
                    firstRun = false;
                }
                if (rule instanceof PrettyOutput) {
                    sb.append(((PrettyOutput) rule).toString(depth + 1));
                } else {
                    sb.append(rule.toString());
                }
            }
            OutputUtil.appendTimes(sb, OutputUtil.DEPTH_DELIM, depth);
            sb.append(OutputUtil.RULE_CLOSING);
        }

        return sb.toString();
    }

    private static String formatSegments(List<String> segments) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segments.size(); i++) {
            if (i > 0) {
                sb.append('.');
            }
            sb.append(CssEscape.escapeCssIdentifier(segments.get(i)));
        }
        return sb.toString();
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = super.hashCode();
        result = prime * result + ((layerNameSegments == null) ? 0 : layerNameSegments.hashCode());
        result = prime * result + (statement ? 1231 : 1237);
        return result;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (!super.equals(obj))
            return false;
        if (!(obj instanceof RuleLayerImpl))
            return false;
        RuleLayerImpl other = (RuleLayerImpl) obj;
        if (statement != other.statement)
            return false;
        if (layerNameSegments == null) {
            if (other.layerNameSegments != null)
                return false;
        } else if (!layerNameSegments.equals(other.layerNameSegments))
            return false;
        return true;
    }
}
