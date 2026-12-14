package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Enforces one project-wide line-coverage threshold. Each library module writes its own JaCoCo XML
 * report during its {@code verify} phase; this test sums those counters. The composition-root and
 * platform integration tests live in {@code paper}, so their coverage is part of the sum. The
 * {@code qa} gate module ships no production classes and is excluded.
 */
class CoverageGateTest {

    private static final double MIN_LINE_COVERAGE = 0.70;

    @Test
    void aggregateLineCoverageMeetsTheThreshold()
            throws IOException, ParserConfigurationException, SAXException {
        long missed = 0;
        long covered = 0;
        List<String> missing = new ArrayList<>();
        for (String module : RepoLayout.MODULE_DIRS) {
            if (module.startsWith(RepoLayout.DISTRIBUTION_DIR + "/") || module.equals("qa")) {
                continue;
            }
            Path report = RepoLayout.moduleDir(module).resolve("target/site/jacoco/jacoco.xml");
            if (!Files.isRegularFile(report)) {
                missing.add(RepoLayout.relative(report));
                continue;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(
                    "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            Document document = factory.newDocumentBuilder().parse(report.toFile());
            Element counter = lineCounter(document.getDocumentElement());
            assertThat(counter).as("LINE counter in %s", report).isNotNull();
            missed += Long.parseLong(counter.getAttribute("missed"));
            covered += Long.parseLong(counter.getAttribute("covered"));
        }
        assertThat(missing).as("run the full reactor so every module report exists").isEmpty();
        long total = missed + covered;
        assertThat(total).as("aggregate LINE instructions").isPositive();
        double ratio = (double) covered / total;
        assertThat(ratio)
                .as("aggregate line coverage %.4f (%d/%d)", ratio, covered, total)
                .isGreaterThanOrEqualTo(MIN_LINE_COVERAGE);
    }

    private static Element lineCounter(Element report) {
        NodeList children = report.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            Node node = children.item(index);
            if (node.getNodeType() == Node.ELEMENT_NODE && node.getNodeName().equals("counter")) {
                Element element = (Element) node;
                if ("LINE".equals(element.getAttribute("type"))) {
                    return element;
                }
            }
        }
        return null;
    }
}
