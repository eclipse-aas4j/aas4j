/*
 * Copyright (C) 2026 SAP SE or an SAP affiliate company.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.eclipse.digitaltwin.aas4j.v3.dataformat.xml;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.eclipse.digitaltwin.aas4j.v3.dataformat.core.logging.LoggingProbeRunner;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.xml.internal.AasXmlNamespaceContext;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.xml.internal.deserialization.NoEntryWrapperListDeserializer;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.xml.internal.deserialization.QualifierDeserializer;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.xml.internal.serialization.AssetAdministrationShellEnvironmentSerializer;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultEnvironment;
import org.junit.Test;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.xml.ser.ToXmlGenerator;

public class XmlLoggingTest {
  @Test
  public void emptyItemRecoveryWarnsAndReturnsEmptyLists() throws Exception {
    for (String level : new String[] {"info", "debug", "trace"}) {
      String output = LoggingProbeRunner.run(EmptyItemProbe.class, level);
      assertTrue(output.contains("[WARN]"));
      assertTrue(output.contains("Found empty qualifiers element"));
      assertTrue(output.contains("recovering with an empty qualifiers list"));
      assertTrue(output.contains("XML element 'preferredName'"));
      assertTrue(output.contains("recovering with an empty list"));
      assertFalse(output.contains("[ERROR]"));
    }
  }

  @Test
  public void metadataFailuresLogOriginalCausesAndContinue() throws Exception {
    for (String level : new String[] {"info", "debug", "trace"}) {
      String output = LoggingProbeRunner.run(MetadataFailureProbe.class, level);
      assertTrue(output.contains("[ERROR]"));
      assertTrue(output.contains("Could not set XML namespace prefixes"));
      assertTrue(output.contains(AasXmlNamespaceContext.AAS_URI));
      assertTrue(output.contains("Could not write XML namespaces/schema location"));
      assertTrue(output.contains("https://admin-shell.io/aas/3/1 AAS.xsd"));
      for (String operation : new String[] {"prefix", "namespace", "schema-location"}) {
        assertTrue(
            output.contains(
                "javax.xml.stream.XMLStreamException: controlled " + operation + " failure"));
      }
    }
  }

  public static class MetadataFailureProbe {
    public static void main(String[] args) throws Exception {
      String uri = AasXmlNamespaceContext.AAS_URI;
      for (String operation : new String[] {"prefix", "namespace", "schema-location"}) {
        XMLStreamWriter writer = mock(XMLStreamWriter.class);
        XMLStreamException cause = new XMLStreamException("controlled " + operation + " failure");
        switch (operation) {
          case "prefix":
            doThrow(cause).when(writer).setPrefix("aas", uri);
            break;
          case "namespace":
            doThrow(cause).when(writer).writeNamespace("aas", uri);
            break;
          default:
            doThrow(cause)
                .when(writer)
                .writeAttribute("xsi:schemaLocation", "https://admin-shell.io/aas/3/1 AAS.xsd");
        }
        ToXmlGenerator generator = mock(ToXmlGenerator.class);
        when(generator.getStaxWriter()).thenReturn(writer);
        new AssetAdministrationShellEnvironmentSerializer(Map.of("aas", uri))
            .serialize(new DefaultEnvironment(), generator, null);
        verify(generator).writeStartObject();
        verify(generator).writeEndObject(); // Locally caught failures do not prevent continuation.
        if (operation.equals("prefix")) {
          verify(writer).writeNamespace("aas", uri);
          verify(writer)
              .writeAttribute("xsi:schemaLocation", "https://admin-shell.io/aas/3/1 AAS.xsd");
        }
      }
    }
  }

  public static class EmptyItemProbe {
    public static void main(String[] args) throws Exception {
      // Empty XML items are represented as text nodes; force both existing cast-failure paths.
      JsonParser qualifiers = mock(JsonParser.class);
      when(qualifiers.readValueAsTree()).thenReturn(JsonNodeFactory.instance.textNode(""));
      assertTrue(new QualifierDeserializer().deserialize(qualifiers, null).isEmpty());
      JsonParser names = mock(JsonParser.class);
      ObjectNode root = JsonNodeFactory.instance.objectNode();
      root.put("preferredName", "");
      when(names.readValueAsTree()).thenReturn(root);
      NoEntryWrapperListDeserializer<String> list =
          new NoEntryWrapperListDeserializer<>(
              "preferredName",
              (node, context) -> {
                throw new AssertionError("Empty item must not be deserialized");
              });
      assertTrue(list.deserialize(names, null).isEmpty());
    }
  }
}
