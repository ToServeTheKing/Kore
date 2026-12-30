/*
 * Copyright 2026 XBMC Foundation. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.xbmc.kore.jsonrpc.method;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.xbmc.kore.jsonrpc.ApiException;
import org.xbmc.kore.jsonrpc.ApiMethod;

import java.util.HashMap;
import java.util.Map;

/**
 * JSON RPC methods in XBMC.*, which read what Kodi's skins can show, for what no other method tells
 */
public class XBMC {
    /** How fast the item plays, such as "1.25" */
    public static final String PLAYER_PLAY_SPEED = "Player.PlaySpeed";
    /** Whether the tempo of the item can be changed */
    public static final String PLAYER_TEMPO_ENABLED = "Player.TempoEnabled";

    /** The tempo in a {@link #PLAYER_PLAY_SPEED} label, or 1 if it isn't one */
    public static double parseTempo(String label) {
        try {
            final double tempo = Double.parseDouble(label);
            return (tempo > 0) ? tempo : 1;
        } catch (NullPointerException | NumberFormatException e) {
            return 1;
        }
    }

    /** Reads info labels, returning them by name */
    public static final class GetInfoLabels extends ApiMethod<Map<String, String>> {
        public final static String METHOD_NAME = "XBMC.GetInfoLabels";

        public GetInfoLabels(String... labels) {
            super();
            addParameterToRequest("labels", labels);
        }

        @Override
        public String getMethodName() { return METHOD_NAME; }

        @Override
        public Map<String, String> resultFromJson(ObjectNode jsonObject) throws ApiException {
            final JsonNode result = jsonObject.get(RESULT_NODE);
            final Map<String, String> labels = new HashMap<>();
            result.fieldNames().forEachRemaining(name -> labels.put(name, result.get(name).asText()));
            return labels;
        }
    }

    /** Reads info booleans, returning them by name */
    public static final class GetInfoBooleans extends ApiMethod<Map<String, Boolean>> {
        public final static String METHOD_NAME = "XBMC.GetInfoBooleans";

        public GetInfoBooleans(String... booleans) {
            super();
            addParameterToRequest("booleans", booleans);
        }

        @Override
        public String getMethodName() { return METHOD_NAME; }

        @Override
        public Map<String, Boolean> resultFromJson(ObjectNode jsonObject) throws ApiException {
            final JsonNode result = jsonObject.get(RESULT_NODE);
            final Map<String, Boolean> booleans = new HashMap<>();
            result.fieldNames().forEachRemaining(name -> booleans.put(name, result.get(name).asBoolean()));
            return booleans;
        }
    }
}
