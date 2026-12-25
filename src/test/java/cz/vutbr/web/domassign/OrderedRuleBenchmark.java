package cz.vutbr.web.domassign;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongSupplier;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.traversal.NodeFilter;
import org.w3c.dom.traversal.TreeWalker;
import org.xml.sax.SAXException;

import cz.vutbr.web.css.CSSException;
import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.ElementMatcher;
import cz.vutbr.web.css.MatchCondition;
import cz.vutbr.web.css.MediaSpec;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.Selector.PseudoElementType;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.domassign.Analyzer.Holder;
import cz.vutbr.web.domassign.Analyzer.HolderItem;
import cz.vutbr.web.domassign.Analyzer.OrderedRule;
import test.DOMSource;

/**
 * Reproducible benchmark for item 1.1 of jstyleparser-plan.md:
 * duplicate OrderedRule creation and duplicate bucket insertions per RuleSet.
 *
 * <p>Named *Benchmark (not *Test) so default {@code mvn test} runs skip it.
 * Run on demand with:
 * {@code mvn -o test -Dtest=cz.vutbr.web.domassign.OrderedRuleBenchmark}
 */
public class OrderedRuleBenchmark {

    private static volatile long blackhole;

    public static void main(String[] args) throws Exception {
        runAll();
    }

    @Test
    public void runBenchmarks() throws Exception {
        runAll();
    }

    private static void runAll() throws Exception {
        final MediaSpec media = new MediaSpec("screen");
        final ElementMatcher matcher = CSSFactory.getElementMatcher();
        final MatchCondition matchCond = CSSFactory.getDefaultMatchCondition();

        final List<BenchmarkResult> results = new ArrayList<>();

        System.out.println("=== OrderedRuleBenchmark (Item 1.1 Baseline) ===");
        System.out.printf(Locale.ROOT, "Java %s (%s)%n",
                System.getProperty("java.version"), System.getProperty("java.vm.name"));
        System.out.println();

        runWiktionaryWildcardScenario(media, matcher, matchCond, results);
        runSharedBucketMultiruleScenario(media, matcher, matchCond, results);
        runSlateRealWorldScenario(media, matcher, matchCond, results);
        runSingleSelector2000Scenario(media, results);

        printSummaryTable(results);
        System.out.printf(Locale.ROOT, "Blackhole accumulator: %d%n", blackhole);
    }

    // -------------------------------------------------------------------------
    // Scenario 1: wiktionary_wildcard_ruleset
    // -------------------------------------------------------------------------

    private static void runWiktionaryWildcardScenario(
            final MediaSpec media,
            final ElementMatcher matcher,
            final MatchCondition matchCond,
            final List<BenchmarkResult> results) throws IOException, CSSException, SAXException {

        final String css = buildWiktionaryCss();
        final StyleSheet sheet = CSSFactory.parseString(css, null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);

        final Document doc = parseHtml(buildWiktionaryHtml(20));
        final List<Element> elements = collectElements(doc);

        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, media);
        printStructuralMetrics("wiktionary_wildcard_ruleset", holder, elements);

        final OrderedRule[][] perElemRules = precomputeApplicableRules(holder, elements);

        results.add(measure("wiktionary.classify", 15, 40, () -> {
            final Holder h = AnalyzerUtil.getClassifiedRules(sheets, media);
            final List<OrderedRule> others = h.get(HolderItem.OTHER, null);
            return others != null ? others.size() : 0L;
        }));

        results.add(measure("wiktionary.getApplicableRules", 10, 30, () -> {
            long sum = 0;
            for (final Element el : elements) {
                sum += AnalyzerUtil.getApplicableRules(el, holder, null).length;
            }
            return sum;
        }));

        results.add(measure("wiktionary.getElementStyle_3pass", 1, 3, () -> {
            long sum = 0;
            for (int i = 0; i < elements.size(); i++) {
                final Element el = elements.get(i);
                final OrderedRule[] rules = perElemRules[i];
                final NodeData base = AnalyzerUtil.getElementStyle(el, null, matcher, matchCond, rules);
                final NodeData before = AnalyzerUtil.getElementStyle(el, PseudoElementType.BEFORE, matcher, matchCond, rules);
                final NodeData after = AnalyzerUtil.getElementStyle(el, PseudoElementType.AFTER, matcher, matchCond, rules);
                sum += base.getPropertyNames().size();
                sum += before.getPropertyNames().size();
                sum += after.getPropertyNames().size();
            }
            return sum;
        }));

        results.add(measure("wiktionary.evaluateDOM", 1, 3, () -> {
            final StyleMap map = new Analyzer(sheets).evaluateDOM(doc, media, true);
            long sum = map.size();
            for (final Element el : elements) {
                final NodeData nd = map.get(el);
                if (nd != null) {
                    sum += nd.getPropertyNames().size();
                }
            }
            return sum;
        }));
    }

    private static String buildWiktionaryCss() {
        final StringBuilder sb = new StringBuilder(32768);

        // Rule 1: 218 selectors (109 pairs of .scriptN.scriptN, .scriptN *)
        for (int n = 0; n < 109; n++) {
            if (n > 0) {
                sb.append(", ");
            }
            sb.append(".script").append(n).append(".script").append(n)
              .append(", .script").append(n).append(" *");
        }
        sb.append(" { font-family: sans-serif; line-height: 1.4; }\n");

        // Rule 2: 44 selectors (22 pairs of .langM.langM, .langM *)
        for (int m = 0; m < 22; m++) {
            if (m > 0) {
                sb.append(", ");
            }
            sb.append(".lang").append(m).append(".lang").append(m)
              .append(", .lang").append(m).append(" *");
        }
        sb.append(" { font-style: normal; }\n");

        // 150 realistic background rules
        final String[] tags = { "div", "p", "span", "a", "ul", "li", "h2", "section" };
        final String[] classes = {
            "mw-parser-output", "mw-section", "heading", "body", "lead",
            "text", "link", "list", "item", "badge", "footer", "toc", "navbox"
        };
        int count = 0;

        // Element rules
        for (int i = 0; i < tags.length; i++, count++) {
            sb.append(tags[i]).append(" { margin-bottom: ").append(i + 1).append("px; }\n");
        }
        // Class rules
        for (int i = 0; i < 40; i++, count++) {
            final String cls = (i < classes.length) ? classes[i] : ("bg-class-" + i);
            sb.append(".").append(cls).append(" { padding-left: ").append((i % 8) + 1).append("px; }\n");
        }
        // ID rules
        for (int i = 0; i < 20; i++, count++) {
            final String id = (i == 0) ? "content" : ("section-" + (i - 1));
            sb.append("#").append(id).append(" { margin-top: ").append((i % 5) + 1).append("px; }\n");
        }
        // Descendant rules
        for (int i = 0; i < 32; i++, count++) {
            final String parentCls = classes[i % classes.length];
            final String childTag = tags[(i + 1) % tags.length];
            sb.append(".").append(parentCls).append(" ").append(childTag)
              .append(" { color: #333333; }\n");
        }
        // @media screen rules
        sb.append("@media screen {\n");
        for (int i = 0; i < 20; i++, count++) {
            sb.append("  .").append(classes[i % classes.length])
              .append(" { font-size: ").append(12 + (i % 6)).append("px; }\n");
        }
        sb.append("}\n");
        // @layer base rules
        sb.append("@layer base {\n");
        for (int i = 0; i < 15; i++, count++) {
            sb.append("  ").append(tags[i % tags.length])
              .append(" { border-top-width: ").append(i % 3).append("px; }\n");
        }
        sb.append("}\n");
        // ::before / ::after rules
        while (count < 150) {
            final String pseudo = (count % 2 == 0) ? "::before" : "::after";
            sb.append(".").append(classes[count % classes.length]).append(pseudo)
              .append(" { content: \"\"; }\n");
            count++;
        }

        return sb.toString();
    }

    private static String buildWiktionaryHtml(final int sections) {
        final StringBuilder sb = new StringBuilder(16384);
        sb.append("<!DOCTYPE html><html><head><title>Wiktionary Bench</title></head><body>");
        sb.append("<div id=\"content\" class=\"mw-parser-output\">");
        for (int i = 0; i < sections; i++) {
            sb.append("<section id=\"section-").append(i).append("\" class=\"mw-section");
            if (i % 10 == 0) {
                sb.append(" script0");
            }
            if (i % 10 == 5) {
                sb.append(" lang0");
            }
            sb.append("\">");
            sb.append("<h2 class=\"heading\">Heading ").append(i).append("</h2>");
            sb.append("<div class=\"body\">");
            sb.append("<p class=\"lead\"><span class=\"text\">Text ").append(i)
              .append(" <a class=\"link\" href=\"#\">Link</a></span></p>");
            sb.append("<ul class=\"list\"><li class=\"item\"><span class=\"badge\">B</span></li></ul>");
            sb.append("<div class=\"footer\">F</div>");
            sb.append("</div></section>");
        }
        sb.append("</div></body></html>");
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Scenario 2: shared_bucket_multirule
    // -------------------------------------------------------------------------

    private static void runSharedBucketMultiruleScenario(
            final MediaSpec media,
            final ElementMatcher matcher,
            final MatchCondition matchCond,
            final List<BenchmarkResult> results) throws IOException, CSSException, SAXException {

        final String css = buildSharedBucketCss();
        final StyleSheet sheet = CSSFactory.parseString(css, null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);

        final Document doc = parseHtml(buildSharedBucketHtml());
        final List<Element> elements = collectElements(doc);

        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, media);
        printStructuralMetrics("shared_bucket_multirule", holder, elements);

        final OrderedRule[][] perElemRules = precomputeApplicableRules(holder, elements);

        results.add(measure("shared_bucket.classify", 15, 40, () -> {
            final Holder h = AnalyzerUtil.getClassifiedRules(sheets, media);
            final List<OrderedRule> divRules = h.get(HolderItem.ELEMENT, "div");
            return divRules != null ? divRules.size() : 0L;
        }));

        results.add(measure("shared_bucket.getApplicableRules", 15, 40, () -> {
            long sum = 0;
            for (final Element el : elements) {
                sum += AnalyzerUtil.getApplicableRules(el, holder, null).length;
            }
            return sum;
        }));

        results.add(measure("shared_bucket.getElementStyle_1pass", 5, 15, () -> {
            long sum = 0;
            for (int i = 0; i < elements.size(); i++) {
                final NodeData data = AnalyzerUtil.getElementStyle(
                        elements.get(i), null, matcher, matchCond, perElemRules[i]);
                sum += data.getPropertyNames().size();
            }
            return sum;
        }));

        results.add(measure("shared_bucket.evaluateDOM", 5, 15, () -> {
            final StyleMap map = new Analyzer(sheets).evaluateDOM(doc, media, true);
            long sum = map.size();
            for (final Element el : elements) {
                final NodeData nd = map.get(el);
                if (nd != null) {
                    sum += nd.getPropertyNames().size();
                }
            }
            return sum;
        }));
    }

    private static String buildSharedBucketCss() {
        final StringBuilder sb = new StringBuilder(16384);

        // 20 rules each with 30 selectors sharing the same element bucket
        for (int k = 0; k < 20; k++) {
            for (int j = 0; j < 30; j++) {
                if (j > 0) {
                    sb.append(", ");
                }
                sb.append("div.r").append(k).append("_").append(j);
            }
            sb.append(" { color: #222222; }\n");
        }

        // 10 rules with compound selectors hitting multiple buckets
        for (int k = 0; k < 10; k++) {
            sb.append("div.shared.item, span.shared.item, p.shared.item")
              .append(" { padding-top: ").append((k % 4) + 1).append("px; }\n");
        }

        // 50 ordinary single-selector rules
        final String[] tags = { "div", "span", "p", "li" };
        for (int i = 0; i < 50; i++) {
            sb.append(tags[i % tags.length]).append(".ord").append(i)
              .append(" { margin-left: ").append(i % 10).append("px; }\n");
        }

        return sb.toString();
    }

    private static String buildSharedBucketHtml() {
        final StringBuilder sb = new StringBuilder(16384);
        sb.append("<!DOCTYPE html><html><head><title>Shared Bucket Bench</title></head><body>");
        final String[] tags = { "div", "span", "p", "li" };
        for (int i = 0; i < 395; i++) {
            final String tag = tags[i % tags.length];
            sb.append("<").append(tag).append(" class=\"shared item r")
              .append(i % 20).append("_").append(i % 30)
              .append(" ord").append(i % 50)
              .append("\">x</").append(tag).append(">");
        }
        sb.append("</body></html>");
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Scenario 3: real_world_slate (local resources only)
    // -------------------------------------------------------------------------

    private static void runSlateRealWorldScenario(
            final MediaSpec media,
            final ElementMatcher matcher,
            final MatchCondition matchCond,
            final List<BenchmarkResult> results) throws IOException, CSSException, SAXException {

        final URL cssUrl = OrderedRuleBenchmark.class.getResource("/profiling/slate.css");
        if (cssUrl == null) {
            throw new IllegalStateException("Missing resource: /profiling/slate.css");
        }
        final StyleSheet sheet = CSSFactory.parse(cssUrl, "UTF-8");
        final List<StyleSheet> sheets = Collections.singletonList(sheet);

        final Document doc;
        try (InputStream is = OrderedRuleBenchmark.class.getResourceAsStream("/profiling/slate.html")) {
            if (is == null) {
                throw new IllegalStateException("Missing resource: /profiling/slate.html");
            }
            doc = new DOMSource(is).parse();
        }
        final List<Element> elements = collectElements(doc);

        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, media);
        printStructuralMetrics("real_world_slate", holder, elements);

        final OrderedRule[][] perElemRules = precomputeApplicableRules(holder, elements);

        results.add(measure("slate.classify", 10, 30, () -> {
            final Holder h = AnalyzerUtil.getClassifiedRules(sheets, media);
            final List<OrderedRule> others = h.get(HolderItem.OTHER, null);
            return others != null ? others.size() : 0L;
        }));

        results.add(measure("slate.getApplicableRules", 10, 25, () -> {
            long sum = 0;
            for (final Element el : elements) {
                sum += AnalyzerUtil.getApplicableRules(el, holder, null).length;
            }
            return sum;
        }));

        results.add(measure("slate.getElementStyle_1pass", 3, 10, () -> {
            long sum = 0;
            for (int i = 0; i < elements.size(); i++) {
                final NodeData data = AnalyzerUtil.getElementStyle(
                        elements.get(i), null, matcher, matchCond, perElemRules[i]);
                sum += data.getPropertyNames().size();
            }
            return sum;
        }));

        results.add(measure("slate.evaluateDOM", 3, 10, () -> {
            final StyleMap map = new Analyzer(sheets).evaluateDOM(doc, media, true);
            long sum = map.size();
            for (final Element el : elements) {
                final NodeData nd = map.get(el);
                if (nd != null) {
                    sum += nd.getPropertyNames().size();
                }
            }
            return sum;
        }));
    }

    // -------------------------------------------------------------------------
    // Scenario 4: classify_single_selector_2000
    // -------------------------------------------------------------------------

    private static void runSingleSelector2000Scenario(
            final MediaSpec media,
            final List<BenchmarkResult> results) throws IOException, CSSException {

        final StringBuilder sb = new StringBuilder(65536);
        for (int i = 0; i < 1600; i++) {
            final int kind = i % 4;
            if (kind == 0) {
                sb.append(".cls").append(i).append(" { color: #111111; }\n");
            } else if (kind == 1) {
                sb.append("div.cls").append(i).append(" { margin-top: 1px; }\n");
            } else if (kind == 2) {
                sb.append("#id").append(i).append(" { padding-top: 2px; }\n");
            } else {
                sb.append("ul > li.cls").append(i).append(" { font-size: 12px; }\n");
            }
        }
        sb.append("@media screen {\n");
        for (int i = 1600; i < 1800; i++) {
            sb.append("  .cls").append(i).append(" { display: block; }\n");
        }
        sb.append("}\n");
        sb.append("@layer base {\n");
        for (int i = 1800; i < 2000; i++) {
            sb.append("  div.cls").append(i).append(" { line-height: 1.2; }\n");
        }
        sb.append("}\n");

        final StyleSheet sheet = CSSFactory.parseString(sb.toString(), null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);

        final Holder sample = AnalyzerUtil.getClassifiedRules(sheets, media);
        System.out.printf(Locale.ROOT, "--- Structural Metrics: %s ---%n", "classify_single_selector_2000");
        System.out.printf(Locale.ROOT, "  Holder contentCount: %s%n", sample.contentCount());
        System.out.println();

        results.add(measure("single_selector_2000.classify", 20, 50, () -> {
            final Holder h = AnalyzerUtil.getClassifiedRules(sheets, media);
            final List<OrderedRule> divRules = h.get(HolderItem.ELEMENT, "div");
            return divRules != null ? divRules.size() : 0L;
        }));
    }

    // -------------------------------------------------------------------------
    // Harness helpers
    // -------------------------------------------------------------------------

    private static OrderedRule[][] precomputeApplicableRules(final Holder holder, final List<Element> elements) {
        final OrderedRule[][] perElemRules = new OrderedRule[elements.size()][];
        for (int i = 0; i < elements.size(); i++) {
            perElemRules[i] = AnalyzerUtil.getApplicableRules(elements.get(i), holder, null);
        }
        return perElemRules;
    }

    private static List<Element> collectElements(final Document doc) {
        final List<Element> elements = new ArrayList<>();
        final TreeWalker walker = new GenericTreeWalker(doc, NodeFilter.SHOW_ELEMENT);
        Element current;
        while ((current = (Element) walker.nextNode()) != null) {
            elements.add(current);
        }
        return elements;
    }

    private static Document parseHtml(final String html) throws SAXException, IOException {
        return new DOMSource(new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8))).parse();
    }

    private static void printStructuralMetrics(
            final String scenario,
            final Holder holder,
            final List<Element> elements) {

        final List<OrderedRule> others = holder.get(HolderItem.OTHER, null);
        final int otherEntries = (others != null) ? others.size() : 0;
        final Set<RuleSet> distinctOtherRules = Collections.newSetFromMap(new IdentityHashMap<RuleSet, Boolean>());
        if (others != null) {
            for (final OrderedRule orule : others) {
                distinctOtherRules.add(orule.getRule());
            }
        }
        final int otherDistinctRuleSets = distinctOtherRules.size();

        long totalApplicable = 0;
        long totalDistinct = 0;
        long totalSelectorChecks = 0;
        final Set<RuleSet> seen = Collections.newSetFromMap(new IdentityHashMap<RuleSet, Boolean>());

        for (final Element el : elements) {
            final OrderedRule[] applicable = AnalyzerUtil.getApplicableRules(el, holder, null);
            totalApplicable += applicable.length;
            seen.clear();
            for (final OrderedRule orule : applicable) {
                final RuleSet rs = orule.getRule();
                seen.add(rs);
                totalSelectorChecks += rs.getSelectors().length;
            }
            totalDistinct += seen.size();
        }

        final int elemCount = elements.size();
        final double avgApplicable = (elemCount > 0) ? (double) totalApplicable / elemCount : 0.0;
        final double avgDistinct = (elemCount > 0) ? (double) totalDistinct / elemCount : 0.0;
        final double duplicationFactor = (avgDistinct > 0.0) ? avgApplicable / avgDistinct : 0.0;
        final double avgSelectorChecks = (elemCount > 0) ? (double) totalSelectorChecks / elemCount : 0.0;

        System.out.printf(Locale.ROOT, "--- Structural Metrics: %s ---%n", scenario);
        System.out.printf(Locale.ROOT, "  Holder contentCount:       %s%n", holder.contentCount());
        System.out.printf(Locale.ROOT, "  OTHER entries:             %d%n", otherEntries);
        System.out.printf(Locale.ROOT, "  OTHER distinct RuleSets:   %d%n", otherDistinctRuleSets);
        System.out.printf(Locale.ROOT, "  Elements:                  %d%n", elemCount);
        System.out.printf(Locale.ROOT, "  Avg applicable rules/elem: %.2f%n", avgApplicable);
        System.out.printf(Locale.ROOT, "  Avg distinct RuleSets/el:  %.2f%n", avgDistinct);
        System.out.printf(Locale.ROOT, "  Duplication factor:        %.2fx%n", duplicationFactor);
        System.out.printf(Locale.ROOT, "  Avg selector checks/pass:  %.2f%n", avgSelectorChecks);
        System.out.println();
    }

    private static BenchmarkResult measure(
            final String name,
            final int warmup,
            final int iterations,
            final LongSupplier task) {

        long sink = 0;
        for (int i = 0; i < warmup; i++) {
            sink += task.getAsLong();
        }

        final long[] samplesNs = new long[iterations];
        long lastChecksum = 0;
        for (int i = 0; i < iterations; i++) {
            final long start = System.nanoTime();
            lastChecksum = task.getAsLong();
            final long elapsed = System.nanoTime() - start;
            samplesNs[i] = elapsed;
            sink += lastChecksum;
        }
        blackhole += sink;

        final long[] sorted = Arrays.copyOf(samplesNs, samplesNs.length);
        Arrays.sort(sorted);

        long sumNs = 0;
        for (final long ns : samplesNs) {
            sumNs += ns;
        }

        final double minMs = sorted[0] / 1_000_000.0;
        final double medianMs = percentile(sorted, 0.50) / 1_000_000.0;
        final double meanMs = (sumNs / (double) iterations) / 1_000_000.0;
        final double p90Ms = percentile(sorted, 0.90) / 1_000_000.0;

        final BenchmarkResult result = new BenchmarkResult(name, warmup, iterations, minMs, medianMs, meanMs, p90Ms, lastChecksum);
        System.out.printf(Locale.ROOT,
                "  %-34s  min=%8.3f ms  med=%8.3f ms  mean=%8.3f ms  p90=%8.3f ms  checksum=%d%n",
                result.name, result.minMs, result.medianMs, result.meanMs, result.p90Ms, result.checksum);
        return result;
    }

    private static double percentile(final long[] sorted, final double p) {
        if (sorted.length == 0) {
            return 0.0;
        }
        if (sorted.length == 1) {
            return sorted[0];
        }
        final double idx = p * (sorted.length - 1);
        final int lo = (int) Math.floor(idx);
        final int hi = (int) Math.ceil(idx);
        if (lo == hi) {
            return sorted[lo];
        }
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (idx - lo);
    }

    private static void printSummaryTable(final List<BenchmarkResult> results) {
        System.out.println();
        System.out.println("=== Timing Summary ===");
        System.out.printf(Locale.ROOT, "%-34s  %7s  %10s  %10s  %10s  %10s  %10s%n",
                "Benchmark", "W/I", "min (ms)", "med (ms)", "mean (ms)", "p90 (ms)", "checksum");
        System.out.println("--------------------------------------------------------------------------------------------------------");
        for (final BenchmarkResult r : results) {
            System.out.printf(Locale.ROOT, "%-34s  %2d/%-4d  %10.3f  %10.3f  %10.3f  %10.3f  %10d%n",
                    r.name, r.warmup, r.iterations, r.minMs, r.medianMs, r.meanMs, r.p90Ms, r.checksum);
        }
        System.out.println();
    }

    private static final class BenchmarkResult {
        final String name;
        final int warmup;
        final int iterations;
        final double minMs;
        final double medianMs;
        final double meanMs;
        final double p90Ms;
        final long checksum;

        BenchmarkResult(String name, int warmup, int iterations,
                double minMs, double medianMs, double meanMs, double p90Ms, long checksum) {
            this.name = name;
            this.warmup = warmup;
            this.iterations = iterations;
            this.minMs = minMs;
            this.medianMs = medianMs;
            this.meanMs = meanMs;
            this.p90Ms = p90Ms;
            this.checksum = checksum;
        }
    }
}
