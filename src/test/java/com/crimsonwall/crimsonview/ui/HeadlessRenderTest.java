/*
 * CrimsonView - Document-Ready HTTP Screenshots for ZAP.
 *
 * Renico Koen / Crimson Wall / 2026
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
package com.crimsonwall.crimsonview.ui;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.crimsonwall.crimsonview.ExtensionCrimsonView;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.parosproxy.paros.Constant;
import org.parosproxy.paros.network.HttpMessage;
import org.parosproxy.paros.network.HttpRequestHeader;
import org.zaproxy.zap.utils.I18N;

/** The API render must work on a server with no display. */
class HeadlessRenderTest {

    @TempDir static Path tempDir;

    @Test
    void screenshotRendersWithoutDisplay() throws Exception {
        System.setProperty("java.awt.headless", "true");
        Constant.setZapHome(tempDir.toString());
        Constant.messages = new I18N(Locale.ENGLISH);
        Constant.messages.addMessageBundle(
                "crimsonview",
                ResourceBundle.getBundle(
                        "com.crimsonwall.crimsonview.resources.Messages", Locale.ENGLISH));
        CrimsonViewPanel panel = new CrimsonViewPanel(new ExtensionCrimsonView());
        HttpMessage message =
                new HttpMessage(
                        new HttpRequestHeader(
                                "GET https://crimsonwall.com/ HTTP/1.1\r\n"
                                        + "Host: crimsonwall.com\r\n\r\n"));
        Method render =
                CrimsonViewPanel.class.getDeclaredMethod(
                        "renderScreenshot", HttpMessage.class, int.class);
        render.setAccessible(true);
        assertNotNull(render.invoke(panel, message, -1));
    }
}
