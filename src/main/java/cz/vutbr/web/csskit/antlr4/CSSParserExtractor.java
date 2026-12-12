package cz.vutbr.web.csskit.antlr4;

import cz.vutbr.web.css.MediaQuery;
import cz.vutbr.web.css.RuleList;

import java.util.Collections;
import java.util.List;

/**
 * CSS Parser extractor interface
 * should be implemented by ANTLR listener or visitor extractor
 */
public interface CSSParserExtractor {
    List<String> getImportPaths();

    List<List<MediaQuery>> getImportMedia();

    default List<List<String>> getImportLayers() {
        return Collections.emptyList();
    }

    default List<Integer> getImportPositions() {
        return Collections.emptyList();
    }

    RuleList getRules();

    List<MediaQuery> getMedia();
}
