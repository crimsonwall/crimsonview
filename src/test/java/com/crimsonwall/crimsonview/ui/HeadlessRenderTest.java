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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import com.crimsonwall.crimsonview.ExtensionCrimsonView;
import com.crimsonwall.crimsonview.redact.RedactStorage;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.parosproxy.paros.Constant;
import org.parosproxy.paros.network.HttpMessage;
import org.parosproxy.paros.network.HttpRequestHeader;
import org.zaproxy.zap.utils.I18N;

/** The API render must work on a server with no display. */
class HeadlessRenderTest {

    @TempDir static Path tempDir;

    @Test
    void screenshotRendersWithoutDisplay() throws Exception {
        CrimsonViewPanel panel = newPanel();
        assertNotNull(renderMethod().invoke(panel, message(), -1));
    }

    private static CrimsonViewPanel newPanel() {
        Constant.setZapHome(tempDir.toString());
        Constant.messages = new I18N(Locale.ENGLISH);
        Constant.messages.addMessageBundle(
                "crimsonview",
                ResourceBundle.getBundle(
                        "com.crimsonwall.crimsonview.resources.Messages", Locale.ENGLISH));
        ExtensionCrimsonView extension = new ExtensionCrimsonView();
        CrimsonViewPanel panel = new CrimsonViewPanel(extension);
        lastExtension = extension;
        return panel;
    }

    private static ExtensionCrimsonView lastExtension;

    private static HttpMessage message() throws Exception {
        return new HttpMessage(
                new HttpRequestHeader(
                        "GET https://crimsonwall.com/cb?access_token=CW-abcdefgh123456 HTTP/1.1\r\n"
                                + "Host: crimsonwall.com\r\n\r\n"));
    }

    private static Method renderMethod() throws NoSuchMethodException {
        Method render =
                CrimsonViewPanel.class.getDeclaredMethod(
                        "renderScreenshot", HttpMessage.class, int.class);
        render.setAccessible(true);
        return render;
    }

    // Proves that the render path gives the caption the redacted document.
    @Test
    void screenshotCaptionComesFromTheRedactedDocument() throws Exception {
        CrimsonViewPanel panel = newPanel();
        ExtensionCrimsonView extension = lastExtension;
        extension.getRedactConfig().setScreenshotCaption(true);
        extension.getRedactConfig().setEntries(RedactStorage.createDefaults());
        List<String> captions = new ArrayList<>();
        try (MockedStatic<CrimsonViewPanel> mocked =
                mockStatic(CrimsonViewPanel.class, CALLS_REAL_METHODS)) {
            mocked.when(() -> CrimsonViewPanel.buildCaption(any(), anyBoolean(), any()))
                    .thenAnswer(
                            call -> {
                                String caption = (String) call.callRealMethod();
                                captions.add(caption);
                                return caption;
                            });
            renderMethod().invoke(panel, message(), -1);
        }
        assertFalse(captions.isEmpty());
        assertTrue(captions.stream().noneMatch(c -> c.contains("CW-abcdefgh123456")));
    }
}
