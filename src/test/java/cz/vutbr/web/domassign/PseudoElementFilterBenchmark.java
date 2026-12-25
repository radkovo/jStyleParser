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
import cz.vutbr.web.css.Selector.PseudoElementType;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.domassign.Analyzer.Holder;
import cz.vutbr.web.domassign.Analyzer.OrderedRule;
import test.DOMSource;

/**
 * Reproducible benchmark for early pseudo-element filtering:
 * checking PseudoElementType before matchSelector() in AnalyzerUtil.computeDeclarations().
 *
 * <p>Named *Benchmark (not *Test) so default {@code mvn test} runs skip it.
 * Run on demand with:
 * {@code mvn -o test -Dtest=cz.vutbr.web.domassign.PseudoElementFilterBenchmark}
 */
public class PseudoElementFilterBenchmark {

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

        System.out.println("=== PseudoElementFilterBenchmark ===");
        System.out.printf(Locale.ROOT, "Java %s (%s)%n",
                System.getProperty("java.version"), System.getProperty("java.vm.name"));
        System.out.println();

        runTypical3PassScenario(media, matcher, matchCond, results);
        runSlate3PassScenario(media, matcher, matchCond, results);
        runPseudoHeavyBasePassScenario(media, matcher, matchCond, results);

        printSummaryTable(results);
        System.out.printf(Locale.ROOT, "Blackhole accumulator: %d%n", blackhole);
    }

    // -------------------------------------------------------------------------
    // Scenario 1: browser_3pass_typical (~95% normal rules, ~5% ::before/::after)
    // -------------------------------------------------------------------------

    private static void runTypical3PassScenario(
            final MediaSpec media,
            final ElementMatcher matcher,
            final MatchCondition matchCond,
            final List<BenchmarkResult> results) throws IOException, CSSException, SAXException {

        final StyleSheet sheet = CSSFactory.parseString(buildTypicalCss(), null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);
        final Document doc = parseHtml(buildTypicalHtml(40));
        final List<Element> elements = collectElements(doc);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, media);
        final OrderedRule[][] perElemRules = precomputeApplicableRules(holder, elements);

        printMatcherDiagnostics("browser_3pass_typical", elements, perElemRules, matcher, matchCond);

        results.add(measure("typical.getElementStyle_null", 5, 15,
                () -> runSinglePass(elements, perElemRules, null, matcher, matchCond)));
        results.add(measure("typical.getElementStyle_before", 5, 15,
                () -> runSinglePass(elements, perElemRules, PseudoElementType.BEFORE, matcher, matchCond)));
        results.add(measure("typical.getElementStyle_after", 5, 15,
                () -> runSinglePass(elements, perElemRules, PseudoElementType.AFTER, matcher, matchCond)));
        results.add(measure("typical.getElementStyle_3pass", 3, 10,
                () -> runThreePass(elements, perElemRules, matcher, matchCond)));
        System.out.println();
    }

    private static String buildTypicalCss() {
        final StringBuilder sb = new StringBuilder(32768);
        final String[] tags = { "div", "p", "span", "a", "ul", "li", "h2", "section" };
        final String[] classes = {
            "page", "mw-parser-output", "section", "heading", "body",
            "lead", "text", "link", "list", "item", "badge", "card", "label",
            "navbox", "row", "cell"
        };

        // ~285 normal rules with realistic ancestor/child/sibling/class/element/wildcard selectors
        int rules = 0;
        for (int i = 0; i < 60; i++, rules++) {
            sb.append(".page .section .body .lead .text.t").append(i % 12)
              .append(" { color: #").append(String.format(Locale.ROOT, "%06x", (i * 1234) & 0xffffff)).append("; }\n");
        }
        for (int i = 0; i < 55; i++, rules++) {
            final String t1 = tags[i % tags.length];
            final String t2 = tags[(i + 2) % tags.length];
            sb.append(".mw-parser-output ").append(t1).append(" ").append(t2)
              .append(" { margin-bottom: ").append(i % 8).append("px; }\n");
        }
        for (int i = 0; i < 40; i++, rules++) {
            final String c = classes[i % classes.length];
            final String t = tags[i % tags.length];
            sb.append("ul.list > li.item ").append(t).append(", div.card span.label")
              .append(", .").append(c).append(" .row .cell a")
              .append(" { padding-left: ").append((i % 6) + 1).append("px; }\n");
        }
        for (int i = 0; i < 40; i++, rules++) {
            sb.append("p.lead + p, section.section > div.body > ").append(tags[i % tags.length])
              .append(" { line-height: 1.").append(2 + (i % 5)).append("; }\n");
        }
        for (int i = 0; i < 40; i++, rules++) {
            final String c1 = classes[i % classes.length];
            final String c2 = classes[(i + 3) % classes.length];
            sb.append(".").append(c1).append(" .").append(c2)
              .append(" { border-top-width: ").append(i % 3).append("px; }\n");
        }
        for (int i = 0; i < 30; i++, rules++) {
            sb.append(".navbox .row .cell ").append(tags[i % tags.length])
              .append(" { font-size: ").append(11 + (i % 6)).append("px; }\n");
        }
        for (int i = 0; i < 15; i++, rules++) {
            sb.append(tags[i % tags.length]).append(" { margin-top: ").append(i % 4).append("px; }\n");
        }
        for (int i = 0; i < 5; i++, rules++) {
            sb.append("* { border-bottom-width: ").append(i % 2).append("px; }\n");
        }

        // 15 ::before and ::after rules
        final String[] pseudoTargets = {
            ".page .section .heading",
            ".page .section .badge",
            ".page .section .link",
            ".page .section .item",
            ".page .section .label",
            ".mw-parser-output .body .lead",
            ".mw-parser-output .card .label",
            ".navbox .row .cell a"
        };
        for (int i = 0; i < 15; i++, rules++) {
            final String target = pseudoTargets[i % pseudoTargets.length];
            final String pseudo = (i % 2 == 0) ? "::before" : "::after";
            sb.append(target).append(pseudo).append(" { content: \"").append(i).append("\"; }\n");
        }

        return sb.toString();
    }

    private static String buildTypicalHtml(final int sections) {
        final StringBuilder sb = new StringBuilder(32768);
        sb.append("<!DOCTYPE html><html><head><title>Typical 3-Pass Bench</title></head><body>");
        sb.append("<div class=\"page mw-parser-output\">");
        for (int i = 0; i < sections; i++) {
            sb.append("<section class=\"section\">");
            sb.append("<h2 class=\"heading\">Heading ").append(i).append("</h2>");
            sb.append("<div class=\"body\">");
            sb.append("<p class=\"lead\"><span class=\"text t").append(i % 12).append("\">Text ")
              .append(i).append(" <a class=\"link\" href=\"#\">Link</a></span></p>");
            sb.append("<ul class=\"list\"><li class=\"item\"><span class=\"badge\">B</span></li></ul>");
            sb.append("<div class=\"card\"><span class=\"label\">L</span></div>");
            sb.append("</div></section>");
        }
        sb.append("</div></body></html>");
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Scenario 2: real_world_slate_3pass (local repo fixtures only)
    // -------------------------------------------------------------------------

    private static void runSlate3PassScenario(
            final MediaSpec media,
            final ElementMatcher matcher,
            final MatchCondition matchCond,
            final List<BenchmarkResult> results) throws IOException, CSSException, SAXException {

        final URL cssUrl = PseudoElementFilterBenchmark.class.getResource("/profiling/slate.css");
        if (cssUrl == null) {
            throw new IllegalStateException("Missing resource: /profiling/slate.css");
        }
        final StyleSheet sheet = CSSFactory.parse(cssUrl, "UTF-8");
        final List<StyleSheet> sheets = Collections.singletonList(sheet);

        final Document doc;
        try (InputStream is = PseudoElementFilterBenchmark.class.getResourceAsStream("/profiling/slate.html")) {
            if (is == null) {
                throw new IllegalStateException("Missing resource: /profiling/slate.html");
            }
            doc = new DOMSource(is).parse();
        }

        final List<Element> elements = collectElements(doc);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, media);
        final OrderedRule[][] perElemRules = precomputeApplicableRules(holder, elements);

        printMatcherDiagnostics("real_world_slate_3pass", elements, perElemRules, matcher, matchCond);

        results.add(measure("slate.getElementStyle_null", 1, 3,
                () -> runSinglePass(elements, perElemRules, null, matcher, matchCond)));
        results.add(measure("slate.getElementStyle_before", 1, 3,
                () -> runSinglePass(elements, perElemRules, PseudoElementType.BEFORE, matcher, matchCond)));
        results.add(measure("slate.getElementStyle_after", 1, 3,
                () -> runSinglePass(elements, perElemRules, PseudoElementType.AFTER, matcher, matchCond)));
        results.add(measure("slate.getElementStyle_3pass", 1, 3,
                () -> runThreePass(elements, perElemRules, matcher, matchCond)));
        System.out.println();
    }

    // -------------------------------------------------------------------------
    // Scenario 3: pseudo_heavy_base_pass (100 normal + 200 deep pseudo rules)
    // -------------------------------------------------------------------------

    private static void runPseudoHeavyBasePassScenario(
            final MediaSpec media,
            final ElementMatcher matcher,
            final MatchCondition matchCond,
            final List<BenchmarkResult> results) throws IOException, CSSException, SAXException {

        final StyleSheet sheet = CSSFactory.parseString(buildPseudoHeavyCss(), null);
        final List<StyleSheet> sheets = Collections.singletonList(sheet);
        final Document doc = parseHtml(buildPseudoHeavyHtml(30));
        final List<Element> elements = collectElements(doc);
        final Holder holder = AnalyzerUtil.getClassifiedRules(sheets, media);
        final OrderedRule[][] perElemRules = precomputeApplicableRules(holder, elements);

        printMatcherDiagnostics("pseudo_heavy_base_pass", elements, perElemRules, matcher, matchCond);

        results.add(measure("pseudo_heavy.getElementStyle_null", 5, 15,
                () -> runSinglePass(elements, perElemRules, null, matcher, matchCond)));
        results.add(measure("pseudo_heavy.getElementStyle_3pass", 3, 10,
                () -> runThreePass(elements, perElemRules, matcher, matchCond)));
        System.out.println();
    }

    private static String buildPseudoHeavyCss() {
        final StringBuilder sb = new StringBuilder(32768);
        final String[] tags = { "div", "p", "a", "em", "span" };

        // 100 normal rules
        for (int i = 0; i < 100; i++) {
            final String tag = tags[i % tags.length];
            sb.append(".container .panel .row ").append(tag)
              .append(" { margin-left: ").append(i % 10).append("px; }\n");
        }

        // 200 deep descendant ::before / ::after rules
        for (int i = 0; i < 200; i++) {
            final String pseudo = (i % 2 == 0) ? "::before" : "::after";
            if (i % 3 == 0) {
                sb.append(".container .panel .row span").append(pseudo)
                  .append(" { content: \"\"; }\n");
            } else {
                sb.append(".container .panel .row .icon-").append(i % 2).append(pseudo)
                  .append(" { content: \"x\"; }\n");
            }
        }

        return sb.toString();
    }

    private static String buildPseudoHeavyHtml(final int panels) {
        final StringBuilder sb = new StringBuilder(16384);
        sb.append("<!DOCTYPE html><html><head><title>Pseudo Heavy Bench</title></head><body>");
        sb.append("<div class=\"container\">");
        for (int i = 0; i < panels; i++) {
            sb.append("<div class=\"panel\"><div class=\"row\">");
            sb.append("<span class=\"icon-0\">a</span>");
            sb.append("<span class=\"icon-1\">b</span>");
            sb.append("<p>paragraph</p><a href=\"#\">link</a><em>em</em>");
            sb.append("</div></div>");
        }
        sb.append("</div></body></html>");
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Execution helpers
    // -------------------------------------------------------------------------

    private static long runSinglePass(
            final List<Element> elements,
            final OrderedRule[][] perElemRules,
            final PseudoElementType pseudo,
            final ElementMatcher matcher,
            final MatchCondition matchCond) {
        long sum = 0;
        for (int i = 0; i < elements.size(); i++) {
            final NodeData data = AnalyzerUtil.getElementStyle(
                    elements.get(i), pseudo, matcher, matchCond, perElemRules[i]);
            sum += data.getPropertyNames().size();
        }
        return sum;
    }

    private static long runThreePass(
            final List<Element> elements,
            final OrderedRule[][] perElemRules,
            final ElementMatcher matcher,
            final MatchCondition matchCond) {
        long sum = 0;
        for (int i = 0; i < elements.size(); i++) {
            final Element el = elements.get(i);
            final OrderedRule[] rules = perElemRules[i];
            sum += AnalyzerUtil.getElementStyle(el, null, matcher, matchCond, rules).getPropertyNames().size();
            sum += AnalyzerUtil.getElementStyle(el, PseudoElementType.BEFORE, matcher, matchCond, rules).getPropertyNames().size();
            sum += AnalyzerUtil.getElementStyle(el, PseudoElementType.AFTER, matcher, matchCond, rules).getPropertyNames().size();
        }
        return sum;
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
    // Diagnostic matcher call counters (not used inside timed loops)
    // -------------------------------------------------------------------------

    private static void printMatcherDiagnostics(
            final String scenario,
            final List<Element> elements,
            final OrderedRule[][] perElemRules,
            final ElementMatcher delegate,
            final MatchCondition matchCond) {

        long totalRules = 0;
        for (final OrderedRule[] rules : perElemRules) {
            totalRules += rules.length;
        }
        final double avgRules = elements.isEmpty() ? 0.0 : (double) totalRules / elements.size();

        final CountingElementMatcher counting = new CountingElementMatcher(delegate);

        counting.reset();
        runSinglePass(elements, perElemRules, null, counting, matchCond);
        final long nullCalls = counting.totalCalls();

        counting.reset();
        runSinglePass(elements, perElemRules, PseudoElementType.BEFORE, counting, matchCond);
        final long beforeCalls = counting.totalCalls();

        counting.reset();
        runSinglePass(elements, perElemRules, PseudoElementType.AFTER, counting, matchCond);
        final long afterCalls = counting.totalCalls();

        final long total3Pass = nullCalls + beforeCalls + afterCalls;
        final double pseudoShare = (total3Pass > 0) ? (100.0 * (beforeCalls + afterCalls) / total3Pass) : 0.0;

        System.out.printf(Locale.ROOT, "--- Diagnostics: %s ---%n", scenario);
        System.out.printf(Locale.ROOT, "  Elements:                  %d%n", elements.size());
        System.out.printf(Locale.ROOT, "  Avg applicable rules/elem: %.2f%n", avgRules);
        System.out.printf(Locale.ROOT, "  Matcher calls (null):      %d%n", nullCalls);
        System.out.printf(Locale.ROOT, "  Matcher calls (BEFORE):    %d%n", beforeCalls);
        System.out.printf(Locale.ROOT, "  Matcher calls (AFTER):     %d%n", afterCalls);
        System.out.printf(Locale.ROOT, "  Matcher calls (3-pass):    %d (BEFORE+AFTER = %.1f%%)%n",
                total3Pass, pseudoShare);
    }

    private static final class CountingElementMatcher implements ElementMatcher {
        private final ElementMatcher delegate;
        private long count;

        CountingElementMatcher(final ElementMatcher delegate) {
            this.delegate = delegate;
        }

        void reset() {
            count = 0;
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
