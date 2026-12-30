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
package org.xbmc.kore.jsonrpc.notification;

/**
 * The VideoLibrary.* notifications the app reacts to. Whichever it is, the answer is to compare the library with
 * the media center's again, so what they carry isn't read
 */
public class VideoLibrary {
    /** An item was added or changed, such as its watched state */
    public static class OnUpdate {
        public static final String NOTIFICATION_NAME = "VideoLibrary.OnUpdate";
    }

    /** An item was removed */
    public static class OnRemove {
        public static final String NOTIFICATION_NAME = "VideoLibrary.OnRemove";
    }

    /** A scan for new items ended */
    public static class OnScanFinished {
        public static final String NOTIFICATION_NAME = "VideoLibrary.OnScanFinished";
    }

    /** A clean up of missing items ended */
    public static class OnCleanFinished {
        public static final String NOTIFICATION_NAME = "VideoLibrary.OnCleanFinished";
    }
}
