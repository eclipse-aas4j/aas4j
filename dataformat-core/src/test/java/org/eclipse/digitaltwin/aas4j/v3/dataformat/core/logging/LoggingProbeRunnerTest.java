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
package org.eclipse.digitaltwin.aas4j.v3.dataformat.core.logging;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.time.Duration;

import org.junit.Test;

public class LoggingProbeRunnerTest {
  @Test
  public void successfulProbeHasExplicitSettingsWithoutChangingParent() throws Exception {
    String key = "org.slf4j.simpleLogger.defaultLogLevel";
    String original = System.getProperty(key);
    assertEquals("", LoggingProbeRunner.run(SuccessProbe.class, "debug"));
    assertEquals(original, System.getProperty(key));
  }

  @Test
  public void failedAssertionsIncludeExitStatusAndCause() throws Exception {
    AssertionError failure =
        assertThrows(
            AssertionError.class, () -> LoggingProbeRunner.run(FailureProbe.class, "info"));
    assertTrue(failure.getMessage().contains("exited with status"));
    assertTrue(failure.getMessage().contains("controlled probe assertion"));
  }

  @Test
  public void timeoutTerminatesProbe() throws Exception {
    AssertionError failure =
        assertThrows(
            AssertionError.class,
            () -> LoggingProbeRunner.run(TimeoutProbe.class, "info", Duration.ofMillis(500)));
    assertTrue(failure.getMessage().contains("timed out"));
  }

  @Test
  public void providerFiltersAtEachThreshold() throws Exception {
    for (String level : new String[] {"info", "debug", "trace"}) {
      String output = LoggingProbeRunner.run(LevelProbe.class, level);
      assertTrue(output.contains("[INFO]"));
      assertTrue(output.contains("[WARN]"));
      assertTrue(output.contains("[ERROR]"));
      assertEquals(!level.equals("info"), output.contains("[DEBUG]"));
      assertEquals(level.equals("trace"), output.contains("[TRACE]"));
      assertFalse(output.contains("multiple SLF4J providers"));
    }
  }

  public static class LevelProbe {
    public static void main(String[] args) {
      org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger(LevelProbe.class);
      logger.trace("probe trace");
      logger.debug("probe debug");
      logger.info("probe info");
      logger.warn("probe warn");
      logger.error("probe error");
    }
  }

  public static class SuccessProbe {
    public static void main(String[] args) {
      assertEquals("debug", System.getProperty("org.slf4j.simpleLogger.defaultLogLevel"));
      assertEquals("System.err", System.getProperty("org.slf4j.simpleLogger.logFile"));
      assertEquals("false", System.getProperty("org.slf4j.simpleLogger.showDateTime"));
      assertEquals("false", System.getProperty("org.slf4j.simpleLogger.showThreadName"));
    }
  }

  public static class FailureProbe {
    public static void main(String[] args) {
      throw new AssertionError("controlled probe assertion");
    }
  }

  public static class TimeoutProbe {
    public static void main(String[] args) throws Exception {
      Thread.sleep(60_000);
    }
  }
}
