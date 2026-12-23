/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.util;

import static org.eclipse.scout.sdk.core.testing.CoreTestingUtils.normalizeWhitespace;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.xpath.XPathExpressionException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * <h3>{@link XmlTest}</h3>
 *
 * @since 6.1.0
 */
@Isolated("Replaces System.err")
@SuppressWarnings("UseOfSystemOutOrSystemErr")
public class XmlTest {

  @Test
  public void testGetFirstChildElement() throws SAXException, IOException, ParserConfigurationException {
    var b = Xml.createDocumentBuilder();
    var xml = b.parse(new InputSource(Reader.of("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><root><!--comment--><element>whatever</element><element>another</element></root>")));
    var element = Xml.firstChildElement(xml.getDocumentElement(), "element").orElseThrow();
    assertEquals("whatever", element.getTextContent());

    var opt = Xml.firstChildElement(xml.getDocumentElement(), "notexisting");
    assertFalse(opt.isPresent());

    opt = Xml.firstChildElement(null, "element");
    assertFalse(opt.isPresent());

    opt = Xml.firstChildElement(xml.getDocumentElement(), null);
    assertFalse(opt.isPresent());
  }

  @Test
  public void testWriteDocumentToString() throws TransformerException, ParserConfigurationException, SAXException, IOException {
    var b = Xml.createDocumentBuilder();
    var xmlContent = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>"
        + "<root>"
        + "<!--comment-->"
        + "<element>whatever</element>"
        + "<element>another</element>"
        + "</root>";
    var xml = b.parse(new InputSource(Reader.of(xmlContent)));

    var xmlString = Xml.writeDocument(xml, false).toString();
    assertEquals(xmlContent, xmlString);

    var expected = normalizeWhitespace("""
        <?xml version="1.0" encoding="UTF-8" standalone="no"?>
        <root>
          <!--comment-->
          <element>whatever</element>
          <element>another</element>
        </root>
        """);
    var xmlStringFormatted = normalizeWhitespace(Xml.writeDocument(xml, true));
    assertEquals(expected, xmlStringFormatted);
  }

  @Test
  public void testWriteDocument(@TempDir Path tempDir) throws TransformerException, IOException {
    var xml = tempDir.resolve("XmlTest.xml");
    var document = Xml.get("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><root><element>whatever</element></root>");
    Xml.writeDocument(document, true, xml);
    assertEquals("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?> <root> <element>whatever</element> </root>", normalizeWhitespace(Files.readString(xml)));
  }

  @Test
  public void testCreateTransformer() throws TransformerConfigurationException {
    assertNotNull(Xml.createTransformer(true));
    assertNotNull(Xml.createTransformer(false));
  }

  @Test
  public void testGet(@TempDir Path tempDir) throws IOException {
    var xml = Files.writeString(tempDir.resolve("XmlTest.xml"), "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><root></root>");
    var document = Xml.get(xml);
    assertNotNull(document);
    document = Xml.get(xml.toUri().toURL());
    assertNotNull(document);
  }

  @Test
  public void testEvaluateXPath() throws XPathExpressionException, IOException {
    var ns = "http://java.sun.com/xml/ns/jaxws";
    var prefixExplicit = Xml.get("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><p:root xmlns:p=\"" + ns + "\"><p:element>whatever</p:element><p:element>another</p:element></p:root>");
    var result = Xml.evaluateXPath("p:root/p:element", prefixExplicit, "p", ns);
    assertEquals(2, result.size());

    var prefixXmlns = Xml.get("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><root xmlns=\"" + ns + "\"><element>whatever</element><element>another</element></root>");
    result = Xml.evaluateXPath("p:root/p:element", prefixXmlns, "p", ns);
    assertEquals(2, result.size());

    var prefixDifferent = Xml.get("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><a:root xmlns:a=\"" + ns + "\"><a:element>whatever</a:element><a:element>another</a:element></a:root>");
    result = Xml.evaluateXPath("p:root/p:element", prefixDifferent, "p", ns);
    assertEquals(2, result.size());

    var noNamespaces = Xml.get("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><root> <element>whatever</element> <element>another</element>  <!--comment --></root>");
    result = Xml.evaluateXPath("root/element", noNamespaces, null, null);
    assertEquals(2, result.size());

    var notMatching = Xml.get("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><root><element>whatever</element><element>another</element></root>");
    result = Xml.evaluateXPath("root/elementa", notMatching, null, null);
    assertEquals(0, result.size());

    var multipleNamespaces =
        Xml.get("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><p:root xmlns:bb=\"http://other.name.space/something\" xmlns:p=\"" + ns
            + "\"><bb:another>content</bb:another><p:element>whatever</p:element><p:element>another</p:element></p:root>");
    result = Xml.evaluateXPath("p:root/bb:another", multipleNamespaces, "p", ns);
    assertEquals(1, result.size());

    var emptyDoc = Xml.get("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?><root></root>");
    result = Xml.evaluateXPath("root/element", emptyDoc);
    assertEquals(0, result.size());

    result = Xml.evaluateXPath("root/element", null, null, null);
    assertEquals(0, result.size());

    result = Xml.evaluateXPath(null, null, null, null);
    assertEquals(0, result.size());
  }

  @Test
  public void testWriteDocumentKeepsFileOnFailure(@TempDir Path tempDir) throws IOException {
    var file = Files.writeString(tempDir.resolve("XmlTest.xml"), "original");
    var document = Xml.get("<root></root>");
    document.getDocumentElement().setTextContent("\uD83Da"); // incomplete surrogate pair cannot be written
    assertThrows(TransformerException.class, () -> Xml.writeDocument(document, false, file));
    assertEquals("original", Files.readString(file));
  }

  @Test
  public void testWriteDocumentFormattedDoesNotModifyDocument() throws TransformerException, IOException {
    for (var declaration : List.of("<?xml version=\"1.0\" encoding=\"UTF-8\"?>", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>", "<?xml version=\"1.1\" encoding=\"UTF-8\" standalone=\"no\"?>")) {
      var document = Xml.get(declaration + "<root> <a/> </root>");
      document.setXmlStandalone(!declaration.contains("standalone")); // the transformer omits the attribute if true
      var before = Xml.writeDocument(document, false).toString();
      var formatted = Xml.writeDocument(document, true).toString();
      assertEquals(before, Xml.writeDocument(document, false).toString());
      assertTrue(before.startsWith(declaration), before);
      assertTrue(formatted.startsWith(declaration), formatted);
    }
  }

  @Test
  public void testWriteDocumentFormattedPreservesSpace() throws TransformerException, IOException {
    var document = Xml.get("<root> <a xml:space=\"preserve\"> <b/> <c xml:space=\"default\"> <d/> </c></a> </root>");
    var formatted = Xml.writeDocument(document, true).toString();
    assertTrue(formatted.contains("<a xml:space=\"preserve\"> <b/> <c"), formatted);
    assertFalse(formatted.contains("> <d/>"), formatted);
    assertFalse(formatted.contains("<root> "), formatted);
  }

  @Test
  public void testDoctypeIsRejectedWithoutPrintingToConsole() {
    var backup = System.err;
    var err = new ByteArrayOutputStream();
    System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
    try {
      assertThrows(IOException.class, () -> Xml.get("<!DOCTYPE a [<!ENTITY e SYSTEM \"file:///not-existing\">]><a>&e;</a>"));
    }
    finally {
      System.setErr(backup);
    }
    assertEquals("", err.toString(StandardCharsets.UTF_8));
  }
}
