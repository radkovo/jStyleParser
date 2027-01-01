package cz.vutbr.web.domassign;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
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
import cz.vutbr.web.css.Selector;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.domassign.Analyzer.Holder;
import cz.vutbr.web.domassign.Analyzer.HolderItem;
import cz.vutbr.web.domassign.Analyzer.OrderedRule;
import test.DOMSource;

/**
 * Reproducible benchmark for single most-selective bucket classification
 * in AnalyzerUtil.classifySelector().
 *
 * <p>Named *Benchmark (not *Test) so default {@code mvn test} runs skip it.
 * Run on demand with:
 * {@code mvn -o test -Dtest=cz.vutbr.web.domassign.SelectiveBucketBenchmark}
 */
public class SelectiveBucketBenchmark {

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

        System.out.println("=== SelectiveBucketBenchmark ===");
        System.out.printf(Locale.ROOT, "Java %s (%s)%n",
                System.getProperty("java.version"), System.getProperty("java.vm.name"));
        System.out.println();

        runCompoundScenario(media, matcher, matchCond, results);
        runResourceScenario("real_world_slate", "slate",
                "/profiling/slate.css", "/profiling/slate.html",
                media, matcher, matchCond, results);
        runResourceScenario("real_world_lidovky2", "lidovky2",
                "/profiling/lidovky2.css", "/profiling/lidovky2.html",
                media, matcher, matchCond, results);

        printSummaryTable(results);
        System.out.printf(Locale.ROOT, "Blackhole accumulator: %d%n", blackhole);
    }

    // -------------------------------------------------------------------------
    // Scenario 1: compound_and_wildcard_class
    // -------------------------------------------------------------------------

    private static void runCompoundScenario(
            final MediaSpec media,
            final ElementMatcher matcher,
            final MatchCondition matchCond,
            final List<BenchmarkResult> results) throws IOException, CSSException, SAXException {

        final StyleSheet sheet = CSSFactory.parseString(buildCompoundCss(), null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);
        final Document doc = parseHtml(buildCompoundHtml(40));
        final List<Element> elements = collectElements(doc);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, media);
        final OrderedRule[][] perElemRules = precomputeApplicableRules(holder, elements);

        printDiagnostics("compound_and_wildcard_class", holder, elements, perElemRules, matcher, matchCond,
                new String[] { "div", "span", "section" }, new String[] { "panel", "common" });

        results.add(measure("compound.classify", 15, 40, () -> {
            final Holder h = AnalyzerUtil.getClassifiedRules(sheets, media);
            return sizeOf(h, HolderItem.ELEMENT, "div") + sizeOf(h, HolderItem.OTHER, null);
        }));
        results.add(measure("compound.getApplicableRules", 10, 30, () -> {
            long sum = 0;
            for (final Element el : elements) {
                sum += AnalyzerUtil.getApplicableRules(el, holder, null).length;
            }
            return sum;
        }));
        results.add(measure("compound.getElementStyle", 5, 15,
                () -> runSinglePass(elements, perElemRules, matcher, matchCond)));
        results.add(measure("compound.evaluateDOM", 3, 10, () -> runEvaluateDOM(sheets, doc, media, elements)));
        System.out.println();
    }

    private static String buildCompoundCss() {
        final StringBuilder sb = new StringBuilder(16384);

        // 120 rare tag+class rules
        for (int i = 0; i < 60; i++) {
            sb.append("div.rare-").append(i)
              .append(" { color: #").append(String.format(Locale.ROOT, "%06x", (i * 2345) & 0xffffff)).append("; }\n");
        }
        for (int i = 0; i < 60; i++) {
            sb.append("span.rare-").append(i)
              .append(" { font-size: ").append(10 + (i % 8)).append("px; }\n");
        }

        // 80 compound tag+class+id rules
        for (int i = 0; i < 40; i++) {
            sb.append("div.panel#unique-").append(i)
              .append(" { margin-top: ").append(i % 10).append("px; }\n");
        }
        for (int i = 0; i < 40; i++) {
            sb.append("section.box#sec-").append(i)
              .append(" { padding-left: ").append(i % 8).append("px; }\n");
        }

        // 60 wildcard+class rules
        for (int i = 0; i < 30; i++) {
            sb.append("*.helper-").append(i).append(" { border-top-width: 1px; }\n");
        }
        for (int i = 0; i < 30; i++) {
            sb.append("*.center.u-").append(i).append(" { line-height: 1.3; }\n");
        }

        // 40 ordinary rules
        final String[] tags = { "div", "span", "p", "a", "ul", "li", "section" };
        for (int i = 0; i < tags.length; i++) {
            sb.append(tags[i]).append(" { margin-bottom: ").append(i + 1).append("px; }\n");
        }
        for (int i = 0; i < 20; i++) {
            sb.append(".common { padding-top: ").append(i % 5).append("px; }\n");
        }
        for (int i = 0; i < 11; i++) {
            sb.append(".panel { border-bottom-width: ").append(i % 3).append("px; }\n");
        }
        sb.append("* { border-left-width: 0px; }\n");
        sb.append("* { border-right-width: 0px; }\n");

        return sb.toString();
    }

    private static String buildCompoundHtml(final int sections) {
        final StringBuilder sb = new StringBuilder(32768);
        sb.append("<!DOCTYPE html><html><head><title>Selective Bucket Bench</title></head><body>");
        sb.append("<div class=\"page\">");
        for (int i = 0; i < sections; i++) {
            sb.append("<section class=\"box\"");
            if (i == 0) {
                sb.append(" id=\"sec-0\"");
            }
            sb.append(">");
            sb.append("<div class=\"panel\"");
            if (i == 0) {
                sb.append(" id=\"unique-0\"");
            }
            sb.append(">");
            sb.append("<div class=\"common");
            if (i == 1) {
                sb.append(" rare-0 helper-0");
            }
            sb.append("\">");
            sb.append("<span");
            if (i == 2) {
                sb.append(" class=\"rare-0 center u-0\"");
            }
            sb.append(">text</span>");
            sb.append("<p>paragraph</p><a href=\"#\">link</a>");
            sb.append("<ul><li>item</li></ul>");
            sb.append("</div></div></section>");
        }
        sb.append("</div></body></html>");
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Scenarios 2 & 3: real-world profiling fixtures (local classpath only)
    // -------------------------------------------------------------------------

    private static void runResourceScenario(
            final String scenarioName,
            final String prefix,
            final String cssResource,
            final String htmlResource,
            final MediaSpec media,
            final ElementMatcher matcher,
            final MatchCondition matchCond,
            final List<BenchmarkResult> results) throws IOException, CSSException, SAXException {

        final URL cssUrl = SelectiveBucketBenchmark.class.getResource(cssResource);
        if (cssUrl == null) {
            throw new IllegalStateException("Missing resource: " + cssResource);
        }
        final StyleSheet sheet = CSSFactory.parse(cssUrl, "UTF-8");
        final List<StyleSheet> sheets = Collections.singletonList(sheet);

        final Document doc;
        try (InputStream is = SelectiveBucketBenchmark.class.getResourceAsStream(htmlResource)) {
            if (is == null) {
                throw new IllegalStateException("Missing resource: " + htmlResource);
            }
            doc = new DOMSource(is).parse();
        }

        final List<Element> elements = collectElements(doc);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, media);
        final OrderedRule[][] perElemRules = precomputeApplicableRules(holder, elements);

        printDiagnostics(scenarioName, holder, elements, perElemRules, matcher, matchCond,
                new String[] { "div", "a", "li", "span" }, new String[] { "item" });

        results.add(measure(prefix + ".classify", 10, 25, () -> {
            final Holder h = AnalyzerUtil.getClassifiedRules(sheets, media);
            return sizeOf(h, HolderItem.ELEMENT, "div") + sizeOf(h, HolderItem.OTHER, null);
        }));
        results.add(measure(prefix + ".getApplicableRules", 10, 25, () -> {
            long sum = 0;
            for (final Element el : elements) {
                sum += AnalyzerUtil.getApplicableRules(el, holder, null).length;
            }
            return sum;
        }));
        results.add(measure(prefix + ".getElementStyle", 2, 5,
                () -> runSinglePass(elements, perElemRules, matcher, matchCond)));
        results.add(measure(prefix + ".evaluateDOM", 2, 5, () -> runEvaluateDOM(sheets, doc, media, elements)));
        System.out.println();
    }

    // -------------------------------------------------------------------------
    // Execution helpers
    // -------------------------------------------------------------------------

    private static long runSinglePass(
            final List<Element> elements,
            final OrderedRule[][] perElemRules,
            final ElementMatcher matcher,
            final MatchCondition matchCond) {
        long sum = 0;
        for (int i = 0; i < elements.size(); i++) {
            final NodeData data = AnalyzerUtil.getElementStyle(
                    elements.get(i), null, matcher, matchCond, perElemRules[i]);
            sum += data.getPropertyNames().size();
        }
        return sum;
    }

    private static long runEvaluateDOM(
            final List<StyleSheet> sheets,
            final Document doc,
            final MediaSpec media,
            final List<Element> elements) {
        final StyleMap map = new Analyzer(sheets).evaluateDOM(doc, media, true);
        long sum = map.size();
        for (final Element el : elements) {
            final NodeData nd = map.get(el);
            if (nd != null) {
                sum += nd.getPropertyNames().size();
            }
        }
        return sum;
    }

    private static int sizeOf(final Holder holder, final HolderItem item, final String key) {
        final List<OrderedRule> list = holder.get(item, key);
        return (list != null) ? list.size() : 0;
    }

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

    // -------------------------------------------------------------------------
    // Diagnostic metrics (outside timed loops)
    // -------------------------------------------------------------------------

    private static void printDiagnostics(
            final String scenario,
            final Holder holder,
            final List<Element> elements,
            final OrderedRule[][] perElemRules,
            final ElementMatcher delegate,
            final MatchCondition matchCond,
            final String[] tags,
            final String[] classes) {

        long totalRules = 0;
        for (final OrderedRule[] rules : perElemRules) {
            totalRules += rules.length;
        }
        final double avgRules = elements.isEmpty() ? 0.0 : (double) totalRules / elements.size();

        final CountingElementMatcher counting = new CountingElementMatcher(delegate);
        runSinglePass(elements, perElemRules, counting, matchCond);

        System.out.printf(Locale.ROOT, "--- Diagnostics: %s ---%n", scenario);
        System.out.printf(Locale.ROOT, "  Holder contentCount:       %s%n", holder.contentCount());
        System.out.printf(Locale.ROOT, "  OTHER size:                %d%n", sizeOf(holder, HolderItem.OTHER, null));
        final StringBuilder buckets = new StringBuilder();
        for (final String tag : tags) {
            if (buckets.length() > 0) {
                buckets.append(", ");
            }
            buckets.append("ELEMENT:").append(tag).append("=").append(sizeOf(holder, HolderItem.ELEMENT, tag));
        }
        for (final String cls : classes) {
            if (buckets.length() > 0) {
                buckets.append(", ");
            }
            buckets.append("CLASS:").append(cls).append("=").append(sizeOf(holder, HolderItem.CLASS, cls));
        }
        System.out.printf(Locale.ROOT, "  Key buckets:               %s%n", buckets);
        System.out.printf(Locale.ROOT, "  Elements:                  %d%n", elements.size());
        System.out.printf(Locale.ROOT, "  Avg applicable rules/elem: %.2f%n", avgRules);
        System.out.printf(Locale.ROOT, "  Matcher calls (null pass): %d%n", counting.totalCalls());
    }

    private static final class CountingElementMatcher implements ElementMatcher {
        private final ElementMatcher delegate;
        private long count;

        CountingElementMatcher(final ElementMatcher delegate) {
            this.delegate = delegate;
        }

        long totalCalls() {
            return count;
        }

        @Override
        public String getAttribute(Element e, String name) {
            return delegate.getAttribute(e, name);
        }

        @Override
        public Collection<String> elementClasses(Element e) {
            return delegate.elementClasses(e);
        }

        @Override
        public boolean matchesClass(Element e, String className) {
            count++;
            return delegate.matchesClass(e, className);
        }

        @Override
        public String elementID(Element e) {
            return delegate.elementID(e);
        }

        @Override
        public boolean matchesID(Element e, String id) {
            count++;
            return delegate.matchesID(e, id);
        }

        @Override
        public String elementName(Element e) {
            return delegate.elementName(e);
        }

        @Override
        public boolean matchesName(Element e, String name) {
            count++;
            return delegate.matchesName(e, name);
        }

        @Override
        public boolean matchesAttribute(Element e, String name, String value, Selector.Operator o) {
            count++;
            return delegate.matchesAttribute(e, name, value, o);
        }
    }

    // -------------------------------------------------------------------------
    // Timing harness
    // -------------------------------------------------------------------------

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

        final BenchmarkResult result = new BenchmarkResult(
                name, warmup, iterations, minMs, medianMs, meanMs, p90Ms, lastChecksum);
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
