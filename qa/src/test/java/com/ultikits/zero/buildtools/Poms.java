package com.ultikits.zero.buildtools;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/** Minimal, namespace-oblivious POM reader used by the dependency and publish gates. */
public final class Poms {

    private Poms() {}

    public static Document parse(Path pom) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(Files.newInputStream(pom));
        } catch (ParserConfigurationException | SAXException | IOException exception) {
            throw new UncheckedIOException("Cannot parse " + pom, new IOException(exception));
        }
    }

    public static Element project(Document document) {
        return document.getDocumentElement();
    }

    public static String text(Element parent, String childName) {
        Element child = firstChild(parent, childName);
        return child == null ? "" : child.getTextContent().trim();
    }

    public static Element firstChild(Element parent, String childName) {
        return children(parent, childName).stream().findFirst().orElse(null);
    }

    public static List<Element> children(Element parent, String childName) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int index = 0; index < nodes.getLength(); index++) {
            Node node = nodes.item(index);
            if (node.getNodeType() == Node.ELEMENT_NODE && node.getNodeName().equals(childName)) {
                result.add((Element) node);
            }
        }
        return result;
    }

    public static String property(Document document, String propertyName) {
        Element properties = firstChild(project(document), "properties");
        return properties == null ? "" : text(properties, propertyName);
    }

    public static List<String> modules(Document document) {
        Element modules = firstChild(project(document), "modules");
        if (modules == null) {
            return List.of();
        }
        return children(modules, "module").stream()
                .map(Element::getTextContent)
                .map(String::trim)
                .toList();
    }

    public static List<Dependency> directDependencies(Document document) {
        Element dependencies = firstChild(project(document), "dependencies");
        if (dependencies == null) {
            return List.of();
        }
        List<Dependency> result = new ArrayList<>();
        for (Element dependency : children(dependencies, "dependency")) {
            String scope = text(dependency, "scope");
            result.add(
                    new Dependency(
                            text(dependency, "groupId"),
                            text(dependency, "artifactId"),
                            text(dependency, "version"),
                            scope.isEmpty() ? "compile" : scope));
        }
        return List.copyOf(result);
    }

    public record Dependency(String groupId, String artifactId, String version, String scope) {

        public String coordinate() {
            return groupId + ":" + artifactId;
        }
    }
}
