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
package org.xbmc.kore.jsonrpc;

import static org.junit.Assert.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.xbmc.kore.jsonrpc.method.XBMC;
import org.xbmc.kore.jsonrpc.type.PlayerType;

@RunWith(RobolectricTestRunner.class)
public class PlaybackClockTest {
    private static PlayerType.PropertyValue properties(int speed, double tempo) throws Exception {
        PlayerType.PropertyValue value = new PlayerType.PropertyValue(new ObjectMapper().readTree(
                "{\"speed\":" + speed + ",\"time\":{\"hours\":0,\"minutes\":1,\"seconds\":0,\"milliseconds\":500}," +
                "\"totaltime\":{\"hours\":0,\"minutes\":2,\"seconds\":0,\"milliseconds\":0}}"));
        value.tempo = tempo;
        return value;
    }

    @Test
    public void timeRunsAtTheSpeedPlayed() throws Exception {
        PlayerType.PropertyValue normal = properties(1, 1), faster = properties(1, 1.5), paused = properties(0, 1.5),
                rewinding = properties(-2, 1);
        assertEquals(70500, normal.positionMillis(normal.receivedAt + 10000));
        assertEquals(75500, faster.positionMillis(faster.receivedAt + 10000));
        assertEquals(60500, paused.positionMillis(paused.receivedAt + 10000));
        assertEquals(40500, rewinding.positionMillis(rewinding.receivedAt + 10000));
    }

    @Test
    public void timeStaysWithinTheItem() throws Exception {
        PlayerType.PropertyValue value = properties(1, 1), rewinding = properties(-8, 1);
        assertEquals(120000, value.positionMillis(value.receivedAt + 600000));
        assertEquals(0, rewinding.positionMillis(rewinding.receivedAt + 600000));
    }

    @Test
    public void tempoIsNormalWhenKodiSaysNothing() {
        assertEquals(1.25, XBMC.parseTempo("1.25"), 0);
        assertEquals(1, XBMC.parseTempo(""), 0);
        assertEquals(1, XBMC.parseTempo(null), 0);
        assertEquals(1, XBMC.parseTempo("0.00"), 0);
    }
}
