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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.digitaltwin.aas4j.v3.dataformat.core.internal.util.ReflectionHelper;
import org.eclipse.digitaltwin.aas4j.v3.model.AnnotatedRelationshipElement;
import org.eclipse.digitaltwin.aas4j.v3.model.Property;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultAnnotatedRelationshipElement;
import org.eclipse.digitaltwin.aas4j.v3.model.impl.DefaultProperty;
import org.junit.Test;

public class ReflectionHelperLoggingTest {
  @Test
  public void restorationFailurePreservesCauseAndNormalRestoration() throws Exception {
    for (String level : new String[] {"info", "debug", "trace"}) {
      String output = LoggingProbeRunner.run(RestorationProbe.class, level);
      assertTrue(output.contains("[ERROR]"));
      assertTrue(output.contains("Could not restore field 'VALUES'"));
      assertTrue(output.contains(FinalListHolder.class.getName()));
      assertTrue(output.contains("java.lang.IllegalAccessException"));
    }
  }

  @Test
  public void discoveryAndSelectionStayBelowInfo() throws Exception {
    String info = LoggingProbeRunner.run(DiscoveryProbe.class, "info");
    assertFalse(info.contains("using default implementation class"));
    assertFalse(info.contains("implements more than one AAS interface"));
    String debug = LoggingProbeRunner.run(DiscoveryProbe.class, "debug");
    assertTrue(debug.contains("[DEBUG]"));
    assertTrue(debug.contains("using default implementation class 'DefaultProperty'"));
    assertTrue(debug.contains("implements more than one AAS interface"));
    assertFalse(debug.contains("[ERROR]"));
  }

  public static class DiscoveryProbe {
    public static void main(String[] args) {
      assertSame(
          AnnotatedRelationshipElement.class,
          ReflectionHelper.getAasInterface(DefaultAnnotatedRelationshipElement.class));
      assertSame(Property.class, ReflectionHelper.getAasInterface(DefaultProperty.class));
      assertSame(DefaultProperty.class, ReflectionHelper.getDefaultImplementation(Property.class));
    }
  }

  public static class ListHolder {
    private List<String> values = new ArrayList<>();
  }

  public static class FinalListHolder {
    private static final List<String> VALUES = new ArrayList<>();
  }

  public static class RestorationProbe {
    public static void main(String[] args) throws Exception {
      ListHolder holder = new ListHolder();
      List<String> original = holder.values;
      List<Runnable> resets = ReflectionHelper.setEmptyListsToNull(holder);
      assertEquals(1, resets.size());
      assertNull(holder.values);
      resets.get(0).run();
      assertSame(original, holder.values);

      Field field = FinalListHolder.class.getDeclaredField("VALUES");
      field.setAccessible(true);
      Method factory =
          ReflectionHelper.class.getDeclaredMethod(
              "createResetRunnable", Object.class, Field.class);
      factory.setAccessible(true);
      Runnable reset = (Runnable) factory.invoke(null, new FinalListHolder(), field);
      reset.run(); // Setting a static final field fails locally; the runnable must not throw.
      assertSame(FinalListHolder.VALUES, field.get(null));
    }
  }
}
