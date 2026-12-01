/*******************************************************************************
 * Copyright (C) 2022 the Eclipse BaSyx Authors
 *
 * Permission is hereby granted, free of charge, to any person obtaining
 * a copy of this software and associated documentation files (the
 * "Software"), to deal in the Software without restriction, including
 * without limitation the rights to use, copy, modify, merge, publish,
 * distribute, sublicense, and/or sell copies of the Software, and to
 * permit persons to whom the Software is furnished to do so, subject to
 * the following conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
 * MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE
 * LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION
 * OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION
 * WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 *
 * SPDX-License-Identifier: MIT
 ******************************************************************************/

/*
 * Copyright (c) 2021 Fraunhofer-Gesellschaft zur Foerderung der angewandten Forschung e. V.
 * Copyright (c) 2022 SAP SE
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

import java.util.ArrayList;
import java.util.List;

import org.eclipse.digitaltwin.aas4j.v3.model.Qualifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.collect.Lists;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

public class QualifierDeserializer extends ValueDeserializer<List<Qualifier>> {

  private static Logger logger = LoggerFactory.getLogger(QualifierDeserializer.class);

  @Override
  public List<Qualifier> deserialize(JsonParser parser, DeserializationContext ctxt)
      throws JacksonException {
    try {
      ObjectNode node = DeserializationHelper.getRootObjectNode(parser);

      if (!node.has("qualifier")) {
        return new ArrayList<>();
      }
      JsonNode qualifierNode = node.get("qualifier");
      if (qualifierNode.isArray()) {
        return createConstraintsFromArrayNode(ctxt, node);
      } else {
        Qualifier qualifier =
            DeserializationHelper.createInstanceFromNode(ctxt, qualifierNode, Qualifier.class);
        return Lists.newArrayList(qualifier);
      }
    } catch (ClassCastException e) {
      logger.warn(
          "Found empty qualifiers element ('<qualifiers />') in XML; recovering with an empty qualifiers list.");
      return new ArrayList<Qualifier>();
    }
  }

  private List<Qualifier> createConstraintsFromArrayNode(
      DeserializationContext ctxt, ObjectNode node) throws JacksonException {
    ArrayNode content = (ArrayNode) node.get("qualifier");
    return DeserializationHelper.createInstancesFromArrayNode(ctxt, content, Qualifier.class);
  }
}
