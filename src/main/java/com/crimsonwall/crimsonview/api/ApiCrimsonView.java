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
package com.crimsonwall.crimsonview.api;

import com.crimsonwall.crimsonview.ExtensionCrimsonView;
import com.crimsonwall.crimsonview.ui.CrimsonViewPanel;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.SwingUtilities;
import net.sf.json.JSONObject;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.parosproxy.paros.Constant;
import org.zaproxy.zap.extension.api.ApiAction;
import org.zaproxy.zap.extension.api.ApiException;
import org.zaproxy.zap.extension.api.ApiImplementor;
import org.zaproxy.zap.extension.api.ApiResponse;
import org.zaproxy.zap.extension.api.ApiResponseSet;
import org.zaproxy.zap.extension.api.ApiView;

/**
 * API surface for scripted screenshot capture.
 *
 * <p>Actions:
 *
 * <ul>
 *   <li>{@code renderScreenshot} — required {@code historyId}; optional {@code outputFile}
 *       (absolute path ending in .png; defaults to {@code <zap home>/crimsonhttp/screenshots/
 *       <historyId>.png}). Parent directories are created automatically.
 * </ul>
 *
 * <p>Views:
 *
 * <ul>
 *   <li>{@code lastRendered} — details of the most recent render through this API.
 * </ul>
 */
public final class ApiCrimsonView extends ApiImplementor {

    private static final Logger LOGGER = LogManager.getLogger(ApiCrimsonView.class);

    private static final String PREFIX = "crimsonview";

    private final ExtensionCrimsonView extension;

    private String lastRenderedPath = "";
    private int lastRenderedHistoryId = -1;
    private long lastRenderedBytes = 0;

    public ApiCrimsonView(ExtensionCrimsonView extension) {
        this.extension = extension;
        addApiAction(
                new ApiAction(
                        "renderScreenshot",
                        new String[] {"historyId"},
                        new String[] {"outputFile"}));
        addApiView(new ApiView("lastRendered"));
    }

    @Override
    public String getPrefix() {
        return PREFIX;
    }

    @Override
    public ApiResponse handleApiAction(String name, JSONObject params) throws ApiException {
        if (!"renderScreenshot".equals(name)) {
            throw new ApiException(ApiException.Type.BAD_ACTION, name);
        }
        String historyValue = params.optString("historyId", "").trim();
        if (historyValue.isEmpty()) {
            throw new ApiException(ApiException.Type.MISSING_PARAMETER, "historyId");
        }
        int historyId;
        try {
            historyId = Integer.parseInt(historyValue);
        } catch (NumberFormatException e) {
            throw new ApiException(ApiException.Type.BAD_FORMAT, "historyId");
        }
        if (historyId < 0) {
            throw new ApiException(ApiException.Type.ILLEGAL_PARAMETER, "historyId");
        }

        File target = resolveOutputFile(historyId, params.optString("outputFile", ""));
        render(historyId, target);
        long bytes = target.length();

        synchronized (this) {
            lastRenderedPath = target.getAbsolutePath();
            lastRenderedHistoryId = historyId;
            lastRenderedBytes = bytes;
        }

        Map<String, String> result = new LinkedHashMap<>();
        result.put("historyId", String.valueOf(historyId));
        result.put("file", target.getAbsolutePath());
        result.put("bytes", String.valueOf(bytes));
        LOGGER.info(
                "Crimson View API rendered history message {} to {}",
                historyId,
                target.getAbsolutePath());
        return new ApiResponseSet<>(name, result);
    }

    @Override
    public ApiResponse handleApiView(String name, JSONObject params) throws ApiException {
        if (!"lastRendered".equals(name)) {
            throw new ApiException(ApiException.Type.BAD_VIEW, name);
        }
        Map<String, String> result = new LinkedHashMap<>();
        synchronized (this) {
            result.put("historyId", String.valueOf(lastRenderedHistoryId));
            result.put("file", lastRenderedPath);
            result.put("bytes", String.valueOf(lastRenderedBytes));
        }
        return new ApiResponseSet<>(name, result);
    }

    private File resolveOutputFile(int historyId, String given) throws ApiException {
        File target;
        try {
            if (given == null || given.trim().isEmpty()) {
                File dir = new File(Constant.getZapHome(), "crimsonhttp/screenshots");
                target = new File(dir, historyId + ".png");
            } else {
                target = new File(given.trim()).getCanonicalFile();
            }
        } catch (Exception e) {
            throw new ApiException(ApiException.Type.ILLEGAL_PARAMETER, "outputFile");
        }
        String name = target.getName();
        if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".png")) {
            File parent = target.getParentFile();
            target = (parent != null) ? new File(parent, name + ".png") : new File(name + ".png");
        }
        // A named output file must be new. The default folder can be written again.
        boolean named = given != null && !given.trim().isEmpty();
        if (target.exists() && (target.isDirectory() || named)) {
            throw new ApiException(ApiException.Type.ILLEGAL_PARAMETER, "outputFile");
        }
        return target;
    }

    private void render(int historyId, File target) throws ApiException {
        Throwable[] failure = new Throwable[1];
        Runnable task =
                () -> {
                    try {
                        CrimsonViewPanel panel = extension.getHttpPanel();
                        panel.renderMessageScreenshotToFile(historyId, target);
                    } catch (Throwable t) {
                        failure[0] = t;
                    }
                };
        try {
            if (SwingUtilities.isEventDispatchThread()) {
                task.run();
            } else {
                SwingUtilities.invokeAndWait(task);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(ApiException.Type.INTERNAL_ERROR, "Interrupted");
        } catch (InvocationTargetException e) {
            failure[0] = e.getCause();
        }
        if (failure[0] != null) {
            LOGGER.error("API render failed for history id {}", historyId, failure[0]);
            String message =
                    failure[0].getMessage() != null
                            ? failure[0].getMessage()
                            : failure[0].getClass().getSimpleName();
            if (failure[0] instanceof java.io.IOException
                    && message != null
                    && message.contains("No history message")) {
                throw new ApiException(ApiException.Type.HREF_NOT_FOUND, message);
            }
            throw new ApiException(ApiException.Type.INTERNAL_ERROR, message);
        }
    }
}
