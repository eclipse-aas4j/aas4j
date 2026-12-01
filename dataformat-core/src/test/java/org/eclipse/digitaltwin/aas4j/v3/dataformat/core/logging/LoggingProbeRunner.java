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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Test-only subprocess support; never changes logging state in the calling JVM. */
public final class LoggingProbeRunner {
  private LoggingProbeRunner() {}

  public static String run(Class<?> probe, String level, String... arguments) throws Exception {
    return run(probe, level, Duration.ofSeconds(30), arguments);
  }

  public static String run(Class<?> probe, String level, Duration timeout, String... arguments)
      throws Exception {
    if (timeout.isNegative() || timeout.isZero()) {
      throw new IllegalArgumentException("Probe timeout must be positive");
    }
    Path output = Files.createTempFile("aas4j-logging-probe-", ".log");
    Process process = null;
    try {
      List<String> command = new ArrayList<>();
      command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
      command.add("-Dorg.slf4j.simpleLogger.defaultLogLevel=" + level);
      command.add("-Dorg.slf4j.simpleLogger.logFile=System.err");
      command.add("-Dorg.slf4j.simpleLogger.showDateTime=false");
      command.add("-Dorg.slf4j.simpleLogger.showThreadName=false");
      command.add("-Dorg.slf4j.simpleLogger.showLogName=true");
      command.add("-Dorg.slf4j.simpleLogger.levelInBrackets=true");
      command.add("-cp");
      command.add(
          System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")));
      command.add(probe.getName());
      command.addAll(List.of(arguments));
      // File redirection drains both streams without pipe-buffer deadlocks.
      process =
          new ProcessBuilder(command)
              .redirectErrorStream(true)
              .redirectOutput(output.toFile())
              .start();
      if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
        process.destroyForcibly();
        process.waitFor();
        throw new AssertionError(
            "Probe timed out: "
                + probe.getName()
                + "\n"
                + Files.readString(output, StandardCharsets.UTF_8));
      }
      String captured = Files.readString(output, StandardCharsets.UTF_8);
      if (process.exitValue() != 0) {
        throw new AssertionError(
            "Probe exited with status "
                + process.exitValue()
                + ": "
                + probe.getName()
                + "\n"
                + captured);
      }
      return captured;
    } finally {
      if (process != null && process.isAlive()) {
        process.destroyForcibly();
        process.waitFor();
      }
      Files.deleteIfExists(output);
    }
  }
}
