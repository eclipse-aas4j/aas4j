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
package org.eclipse.digitaltwin.aas4j.v3.dataformat.xml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.stream.Stream;

import org.eclipse.digitaltwin.aas4j.v3.dataformat.core.DeserializationException;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.core.SerializationException;
import org.eclipse.digitaltwin.aas4j.v3.dataformat.core.logging.LoggingProbeRunner;
import org.eclipse.digitaltwin.aas4j.v3.model.Environment;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xml.sax.SAXException;

import junitparams.JUnitParamsRunner;
import junitparams.Parameters;
import junitparams.naming.TestCaseName;

@RunWith(JUnitParamsRunner.class)
public class XmlValidationTest {

  private static Logger logger = LoggerFactory.getLogger(XmlValidationTest.class);

  private static XmlSchemaValidator validator;
  private static final String TEST_FILES_DIR = "target/test-classes/examples";

  @BeforeClass
  public static void prepareValidator() throws SAXException {
    validator = new XmlSchemaValidator();
  }

  @Test
  @Parameters({
    "src/test/resources/minimum.xml",
    "src/test/resources/Example_AAS_ServoDCMotor - Simplified.xml",
    "src/test/resources/test_demo_full_example.xml"
  })
  // import from admin-shell.io -> is actually V3
  // -> fix name, as soon as it is fixed externally
  public void validateValidXml(String file) throws IOException {
    Set<String> errors = validateXmlFile(file);
    logErrors(file, errors);
    assertTrue(errors.isEmpty());
  }

  @Test
  @Parameters({
    "src/test/resources/invalidXmlExample.xml",
    "src/test/resources/ServoDCMotor_invalid.xml"
  })
  public void validateInvalidXml(String file) throws IOException {
    Set<String> errors = validateXmlFile(file);
    logger.debug("Expected invalid XML fixture '{}': {}", file, errors);
    assertEquals("Validation result for invalid fixture " + file + ": " + errors, 1, errors.size());
  }

  @Test
  public void validateXmlWithUtf8Bom() throws IOException {
    String xml =
        "\uFEFF"
            + new String(
                Files.readAllBytes(Paths.get("src/test/resources/minimum.xml")),
                StandardCharsets.UTF_8);
    Set<String> errors = validator.validateSchema(xml);
    logErrors("src/test/resources/minimum.xml (UTF-8 BOM)", errors);
    assertTrue(errors.isEmpty());
  }

  @Test
  @Parameters(method = "fileProvider")
  @TestCaseName("{0}")
  public void validateExampleXml(String filePath)
      throws DeserializationException, SerializationException, IOException {

    String initialXml = new String(Files.readAllBytes(Paths.get(filePath)));

    Environment environment = new XmlDeserializer().read(initialXml);
    String serializedEnv = new XmlSerializer().write(environment);

    Set<String> serializedEnvValidationError = validateSerializedXmlFile(serializedEnv);
    logErrors(filePath, serializedEnvValidationError);

    assertTrue(serializedEnvValidationError.isEmpty());
  }

  @Test
  public void fixtureProviderFailureLogsCauseAndKeepsEmptyFallback() throws Exception {
    String output = LoggingProbeRunner.run(FixtureFailureProbe.class, "info");
    assertTrue(output.contains("[ERROR]"));
    assertTrue(
        output.contains("Could not enumerate XML fixtures in 'target/test-classes/examples'"));
    assertTrue(output.contains("java.io.IOException: controlled fixture enumeration failure"));
  }

  public static class FixtureFailureProbe {
    public static void main(String[] args) throws Exception {
      Class.forName(
          XmlValidationTest.class.getName()); // Initialize logging before mocking file operations.
      Method provider = XmlValidationTest.class.getDeclaredMethod("fileProvider");
      provider.setAccessible(true);
      try (MockedStatic<Files> files = Mockito.mockStatic(Files.class)) {
        files
            .when(() -> Files.walk(Paths.get(TEST_FILES_DIR)))
            .thenThrow(new IOException("controlled fixture enumeration failure"));
        Object[] fallback = (Object[]) provider.invoke(null);
        assertEquals(0, fallback.length);
      }
    }
  }

  private void logErrors(String validatedFileName, Set<String> errors) {
    if (errors.isEmpty()) {
      return;
    }
    for (String error : errors) {
      logger.error("Unexpected validation error for file '{}': {}", validatedFileName, error);
    }
  }

  private Set<String> validateXmlFile(String file) throws IOException {
    String serializedEnvironment = new String(Files.readAllBytes(Paths.get(file)));
    return validator.validateSchema(serializedEnvironment);
  }

  private Set<String> validateSerializedXmlFile(String serializedXml) {
    return validator.validateSchema(serializedXml);
  }

  // This method supplies the file paths of aas-spec-metamodel XML examples files from the test
  // directory to the above test.
  private static Object[] fileProvider() {
    try (Stream<Path> paths = Files.walk(Paths.get(TEST_FILES_DIR))) {
      return paths
          .filter(Files::isRegularFile)
          .filter(p -> p.toString().endsWith(".xml"))
          .map(Path::toAbsolutePath)
          .map(Path::toString)
          .toArray();
    } catch (IOException e) {
      logger.error("Could not enumerate XML fixtures in '{}'", TEST_FILES_DIR, e);
      return new String[0];
    }
  }
}
