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
package org.eclipse.digitaltwin.aas4j.v3.dataformat.aasx;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackagePart;
import org.apache.poi.openxml4j.opc.PackagingURIHelper;
import org.apache.poi.openxml4j.opc.TargetMode;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.core.logging.LoggingProbeRunner;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.json.JsonSerializer;
import org.eclipse.digitaltwin.aas4j.v3.model.Environment;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultAssetAdministrationShell;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultAssetInformation;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultEnvironment;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultFile;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultResource;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultSubmodel;
import org.junit.Test;

public class AASXLoggingTest {
  @Test
  public void legacyRelationshipWarnsWithoutChangingContent() throws Exception {
    for (String level : new String[] {"info", "debug", "trace"}) {
      String output = LoggingProbeRunner.run(LegacyProbe.class, level);
      assertTrue(output.contains("[WARN]"));
      assertTrue(output.contains("AASX contains wrong Relationship namespace"));
      assertTrue(output.contains("Future compatibility"));
      assertFalse(output.contains("[ERROR]"));
    }
  }

  @Test
  public void conflictingContentTypeWarnsAndKeepsExistingPart() throws Exception {
    for (String level : new String[] {"info", "debug", "trace"}) {
      String output = LoggingProbeRunner.run(ConflictProbe.class, level);
      assertTrue(output.contains("[WARN]"));
      assertTrue(output.contains("File '/shared.bin' already exists"));
      assertTrue(output.contains("existing: image/png, requested: application/pdf"));
      assertFalse(output.contains("[ERROR]"));
    }
  }

  public static class ConflictProbe {
    public static void main(String[] args) throws Exception {
      Environment expected =
          new DefaultEnvironment.Builder()
              .assetAdministrationShells(
                  new DefaultAssetAdministrationShell.Builder()
                      .id("urn:logging:aas")
                      .assetInformation(
                          new DefaultAssetInformation.Builder()
                              .defaultThumbnail(
                                  new DefaultResource.Builder()
                                      .path("/shared.bin")
                                      .contentType("image/png")
                                      .build())
                              .build())
                      .build())
              .submodels(
                  new DefaultSubmodel.Builder()
                      .id("urn:logging:submodel")
                      .submodelElements(
                          new DefaultFile.Builder()
                              .idShort("shared")
                              .value("/shared.bin")
                              .contentType("application/pdf")
                              .build())
                      .build())
              .build();
      byte[] bytes = {1, 2, 3};
      List<InMemoryFile> files = List.of(new InMemoryFile(bytes, "/shared.bin"));
      for (MetamodelContentType format : MetamodelContentType.values()) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new AASXSerializer().write(expected, files, output, format);
        try (OPCPackage pkg = OPCPackage.open(new ByteArrayInputStream(output.toByteArray()))) {
          PackagePart shared = pkg.getPart(PackagingURIHelper.createPartName("/shared.bin"));
          assertEquals("image/png", shared.getContentType());
          assertArrayEquals(bytes, shared.getInputStream().readAllBytes());
          assertEquals(
              1,
              pkg.getParts().stream()
                  .filter(p -> p.getPartName().getName().equals("/shared.bin"))
                  .count());
        }
        AASXDeserializer reader =
            new AASXDeserializer(new ByteArrayInputStream(output.toByteArray()));
        assertEquals(expected, reader.read());
        assertEquals(files, reader.getRelatedFiles());
      }
    }
  }

  @Test
  public void missingContentWarnsAndPerFileActivityIsTrace() throws Exception {
    for (String level : new String[] {"info", "debug", "trace"}) {
      String output = LoggingProbeRunner.run(MissingFilesProbe.class, level);
      assertTrue(output.contains("[WARN]"));
      assertTrue(output.contains("Could not add File '/absent.txt'"));
      assertTrue(output.contains("java.lang.RuntimeException: The wanted file '/absent.txt'"));
      assertTrue(output.contains("Loading file /absent.txt failed and will not be included."));
      assertTrue(output.contains("java.lang.NullPointerException"));
      assertEquals(level.equals("trace"), output.contains("Writing file '/present.txt' to .aasx."));
      assertFalse(output.contains("[ERROR]"));
    }
  }

  public static class MissingFilesProbe {
    public static void main(String[] args) throws Exception {
      Environment expected =
          new DefaultEnvironment.Builder()
              .submodels(
                  new DefaultSubmodel.Builder()
                      .id("urn:logging:submodel")
                      .submodelElements(
                          new DefaultFile.Builder()
                              .idShort("present")
                              .value("/present.txt")
                              .contentType("text/plain")
                              .build())
                      .submodelElements(
                          new DefaultFile.Builder()
                              .idShort("absent")
                              .value("/absent.txt")
                              .contentType("text/plain")
                              .build())
                      .build())
              .build();
      byte[] bytes = {4, 5, 6};
      List<InMemoryFile> files = List.of(new InMemoryFile(bytes, "/present.txt"));
      for (MetamodelContentType format : MetamodelContentType.values()) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new AASXSerializer().write(expected, files, output, format);
        try (OPCPackage pkg = OPCPackage.open(new ByteArrayInputStream(output.toByteArray()))) {
          assertNull(pkg.getPart(PackagingURIHelper.createPartName("/absent.txt")));
          PackagePart present = pkg.getPart(PackagingURIHelper.createPartName("/present.txt"));
          assertArrayEquals(bytes, present.getInputStream().readAllBytes());
        }
        AASXDeserializer reader =
            new AASXDeserializer(new ByteArrayInputStream(output.toByteArray()));
        assertEquals(expected, reader.read());
        assertEquals(files, reader.getRelatedFiles());
      }
    }
  }

  private static Environment environment() {
    return new DefaultEnvironment.Builder()
        .submodels(new DefaultSubmodel.Builder().id("urn:logging:submodel").build())
        .build();
  }

  private static byte[] legacyPackage(Environment environment) throws Exception {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    try (OPCPackage pkg = OPCPackage.create(output)) {
      PackagePart origin =
          pkg.createPart(
              PackagingURIHelper.createPartName(AASXSerializer.ORIGIN_PATH), "text/plain");
      pkg.addRelationship(origin.getPartName(), TargetMode.INTERNAL, AASXSerializer.ORIGIN_RELTYPE);
      PackagePart content =
          pkg.createPart(
              PackagingURIHelper.createPartName(AASXSerializer.JSON_PATH), "application/json");
      origin.addRelationship(
          content.getPartName(),
          TargetMode.INTERNAL,
          "http://www.admin-shell.io/aasx/relationships/aas-spec");
      try (java.io.OutputStream stream = content.getOutputStream()) {
        stream.write(new JsonSerializer().write(environment).getBytes(StandardCharsets.UTF_8));
      }
    }
    return output.toByteArray();
  }

  public static class LegacyProbe {
    public static void main(String[] args) throws Exception {
      Environment expected = environment();
      AASXDeserializer reader =
          new AASXDeserializer(new ByteArrayInputStream(legacyPackage(expected)));
      Environment actual = reader.read();
      assertEquals(expected, actual);
      assertSame(actual, reader.read());
      assertTrue(reader.getRelatedFiles().isEmpty());
    }
  }
}
