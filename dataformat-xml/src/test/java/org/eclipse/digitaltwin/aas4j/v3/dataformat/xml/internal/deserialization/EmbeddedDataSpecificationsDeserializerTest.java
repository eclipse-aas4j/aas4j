/*
 * Copyright (c) 2021 Fraunhofer-Gesellschaft zur Foerderung der angewandten Forschung e. V.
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
package org.eclipse.digitaltwin.aas4j.v3.dataformat.xml.internal.deserialization;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.digitaltwin.aas4j.v3.dataformat.core.internal.util.ReflectionHelper;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.core.logging.LoggingProbeRunner;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.xml.XmlDeserializer;
import org.eclipse.digitaltwin.aas4j.v3.model.DataSpecificationContent;
import org.eclipse.digitaltwin.aas4j.v3.model.DataSpecificationIec61360;
import org.eclipse.digitaltwin.aas4j.v3.model.Environment;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultDataSpecificationIec61360;
import org.junit.Test;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Test for EmbeddedDataSpecificationsDeserializer including debug logging behavior.
 *
 * <p>The debug logging in this deserializer triggers when attempting to deserialize
 * DataSpecificationContent and encountering exceptions during the fallback logic. This is expected
 * behavior as the deserializer tries multiple subtype classes until one succeeds.
 */
public class EmbeddedDataSpecificationsDeserializerTest {

  @Test
  public void deterministicCandidateFailuresStayAtDebug() throws Exception {
    for (String level : new String[] {"info", "debug", "trace"}) {
      for (String outcome : new String[] {"fallback", "terminal"}) {
        for (String order : new String[] {"selected-first", "selected-last"}) {
          String output = LoggingProbeRunner.run(CandidateProbe.class, level, outcome, order);
          assertFalse(output, output.contains("[ERROR]"));
          assertFalse(output, output.contains("[WARN]"));
          if (level.equals("info")) {
            assertFalse(output, output.contains("Failed to deserialize field"));
            assertFalse(output, output.contains("Failed to deserialize node"));
          } else {
            assertTrue(output, output.contains("[DEBUG]"));
            assertTrue(
                output, output.contains("Failed to deserialize field 'dataSpecificationIec61360'"));
            assertTrue(output, output.contains("controlled candidate rejection"));
            if (outcome.equals("terminal") || order.equals("selected-last")) {
              assertTrue(output, output.contains("Failed to deserialize node as"));
            }
          }
        }
      }
    }
  }

  public static class CandidateProbe {
    public static void main(String[] args) throws Exception {
      // Reorder discovery only in this isolated child JVM, never in the parent test JVM.
      Set<Class<?>> discovered = ReflectionHelper.SUBTYPES.get(DataSpecificationContent.class);
      assertNotNull(discovered);
      assertTrue(discovered.contains(DataSpecificationIec61360.class));
      assertTrue("Order regression requires another candidate", discovered.size() > 1);
      List<Class<?>> candidates = new ArrayList<>(discovered);
      boolean selectedFirst = args[1].equals("selected-first");
      candidates.sort(
          Comparator.<Class<?>, Boolean>comparing(
                  candidate -> (candidate == DataSpecificationIec61360.class) != selectedFirst)
              .thenComparing(Class::getName));
      ReflectionHelper.SUBTYPES.put(
          DataSpecificationContent.class, new LinkedHashSet<>(candidates));
      JsonParser parser = mock(JsonParser.class);
      DeserializationContext context = mock(DeserializationContext.class);
      ObjectNode root = JsonNodeFactory.instance.objectNode();
      ObjectNode field = JsonNodeFactory.instance.objectNode();
      root.set("dataSpecificationIec61360", field);
      when(parser.readValueAsTree()).thenReturn(root);
      IllegalArgumentException rejection =
          new IllegalArgumentException("controlled candidate rejection");
      if (args[0].equals("terminal")) {
        doThrow(rejection).when(context).readTreeAsValue(any(JsonNode.class), any(Class.class));
        DatabindException terminal =
            assertThrows(
                DatabindException.class,
                () -> new EmbeddedDataSpecificationsDeserializer().deserialize(parser, context));
        assertTrue(
            terminal
                .getMessage()
                .contains("Was expecting a known subclass of DataSpecificationContent"));
      } else {
        DataSpecificationIec61360 expected = new DefaultDataSpecificationIec61360();
        doAnswer(
                invocation -> {
                  // Reject every attempt except the selected direct candidate. Unstubbed
                  // candidates must not return Mockito's default null and end fallback early.
                  if (invocation.getArgument(0) != root
                      || invocation.getArgument(1) != DataSpecificationIec61360.class) {
                    throw rejection;
                  }
                  return expected;
                })
            .when(context)
            .readTreeAsValue(any(JsonNode.class), any(Class.class));
        assertSame(
            expected, new EmbeddedDataSpecificationsDeserializer().deserialize(parser, context));
      }
    }
  }

  /** Verifies valid XML still constructs the expected model alongside the isolated probes. */
  @Test
  public void testDeserializationWithEmbeddedDataSpecifications() throws Exception {
    String xml =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<environment xmlns=\"https://admin-shell.io/aas/3/1\">\n"
            + "  <conceptDescriptions>\n"
            + "    <conceptDescription>\n"
            + "      <id>https://example.com/concept/123</id>\n"
            + "      <embeddedDataSpecifications>\n"
            + "        <embeddedDataSpecification>\n"
            + "          <dataSpecification>\n"
            + "            <type>ExternalReference</type>\n"
            + "            <keys>\n"
            + "              <key>\n"
            + "                <type>GlobalReference</type>\n"
            + "                <value>https://admin-shell.io/DataSpecificationTemplates/DataSpecificationIec61360/3</value>\n"
            + "              </key>\n"
            + "            </keys>\n"
            + "          </dataSpecification>\n"
            + "          <dataSpecificationContent>\n"
            + "            <dataSpecificationIec61360>\n"
            + "              <preferredName>\n"
            + "                <langStringPreferredNameTypeIec61360>\n"
            + "                  <language>en</language>\n"
            + "                  <text>Test Concept</text>\n"
            + "                </langStringPreferredNameTypeIec61360>\n"
            + "              </preferredName>\n"
            + "            </dataSpecificationIec61360>\n"
            + "          </dataSpecificationContent>\n"
            + "        </embeddedDataSpecification>\n"
            + "      </embeddedDataSpecifications>\n"
            + "    </conceptDescription>\n"
            + "  </conceptDescriptions>\n"
            + "</environment>";

    XmlDeserializer deserializer = new XmlDeserializer();
    Environment environment = deserializer.read(xml);

    assertNotNull("Environment should be deserialized", environment);
    assertNotNull("ConceptDescriptions should be present", environment.getConceptDescriptions());
    assertNotNull(
        "EmbeddedDataSpecifications should be present",
        environment.getConceptDescriptions().get(0).getEmbeddedDataSpecifications());
  }

  /**
   * Test that verifies the deserializer gracefully handles missing or empty
   * dataSpecificationContent without requiring a rejected candidate.
   */
  @Test
  public void testDeserializationWithEmptyDataSpecificationContent() throws Exception {
    String xml =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<environment xmlns=\"https://admin-shell.io/aas/3/1\">\n"
            + "  <conceptDescriptions>\n"
            + "    <conceptDescription>\n"
            + "      <id>https://example.com/concept/456</id>\n"
            + "      <embeddedDataSpecifications>\n"
            + "        <embeddedDataSpecification>\n"
            + "          <dataSpecification>\n"
            + "            <type>ExternalReference</type>\n"
            + "            <keys>\n"
            + "              <key>\n"
            + "                <type>GlobalReference</type>\n"
            + "                <value>https://admin-shell.io/DataSpecificationTemplates/DataSpecificationIec61360/3</value>\n"
            + "              </key>\n"
            + "            </keys>\n"
            + "          </dataSpecification>\n"
            + "        </embeddedDataSpecification>\n"
            + "      </embeddedDataSpecifications>\n"
            + "    </conceptDescription>\n"
            + "  </conceptDescriptions>\n"
            + "</environment>";

    XmlDeserializer deserializer = new XmlDeserializer();
    Environment environment = deserializer.read(xml);

    assertNotNull("Environment should be deserialized", environment);
    assertNotNull("ConceptDescriptions should be present", environment.getConceptDescriptions());
    // The embeddedDataSpecification will exist but with null dataSpecificationContent
  }
}
