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
package com.crimsonwall.crimsonview;

import com.crimsonwall.crimsonview.api.ApiCrimsonView;
import com.crimsonwall.crimsonview.db.AnnotationTable;
import com.crimsonwall.crimsonview.redact.RedactConfig;
import com.crimsonwall.crimsonview.ui.CrimsonViewPanel;
import com.crimsonwall.crimsonview.ui.OptionsRedactPanel;
import com.crimsonwall.crimsonview.ui.PopupMenuItemOpenInCrimsonView;
import java.net.URI;
import java.net.URL;
import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.parosproxy.paros.control.Control;
import org.parosproxy.paros.control.Control.Mode;
import org.parosproxy.paros.extension.AbstractPanel;
import org.parosproxy.paros.extension.ExtensionAdaptor;
import org.parosproxy.paros.extension.ExtensionHook;
import org.parosproxy.paros.extension.SessionChangedListener;
import org.parosproxy.paros.db.Database;
import org.parosproxy.paros.db.DatabaseException;
import org.parosproxy.paros.db.DatabaseUnsupportedException;
import org.parosproxy.paros.model.Model;
import org.parosproxy.paros.model.Session;
import org.parosproxy.paros.network.HttpMessage;
import org.parosproxy.paros.view.AbstractParamPanel;
import org.zaproxy.zap.extension.httppanel.DisplayedMessageChangedListener;
import org.zaproxy.zap.extension.httppanel.Message;
import org.zaproxy.zap.utils.DisplayUtils;

/**
 * Main extension entry point for CrimsonView.
 *
 * <p>Registers the {@link CrimsonViewPanel} as a work panel and hooks into ZAP's
 * request/response display events to render messages as they are selected.
 */
public final class ExtensionCrimsonView extends ExtensionAdaptor {

    private static final Logger LOGGER = LogManager.getLogger(ExtensionCrimsonView.class);

    public static final String NAME = "ExtensionCrimsonView";

    protected static final String PREFIX = "crimsonview";

    private volatile CrimsonViewPanel httpPanel;
    private volatile OptionsRedactPanel optionsPanel;
    private volatile RedactConfig redactConfig;
    private volatile AnnotationTable annotationTable;
    /** Shows if a session change was a save or an open. */
    private final SessionData sessionData = new SessionData();

    private static ImageIcon cachedIcon;

    private final Object displayLock = new Object();
    private HttpMessage pendingDisplayMessage;
    private boolean pendingDisplayClear;
    private boolean displayScheduled;

    private final DisplayedMessageChangedListener messageChangedListener =
            new DisplayedMessageChangedListener() {
                @Override
                public void messageChanged(Message oldMessage, Message newMessage) {
                    scheduleDisplay(newMessage instanceof HttpMessage ? (HttpMessage) newMessage : null);
                }
            };

    /**
     * Coalesces rapid message-change events from both the request and response panels so only the
     * latest message is rendered. A {@code null} message clears the display.
     */
    private void scheduleDisplay(HttpMessage message) {
        synchronized (displayLock) {
            pendingDisplayMessage = message;
            pendingDisplayClear = (message == null);
            if (displayScheduled) {
                return;
            }
            displayScheduled = true;
        }
        SwingUtilities.invokeLater(
                () -> {
                    HttpMessage msg;
                    boolean clear;
                    synchronized (displayLock) {
                        msg = pendingDisplayMessage;
                        clear = pendingDisplayClear;
                        pendingDisplayMessage = null;
                        pendingDisplayClear = false;
                        displayScheduled = false;
                    }
                    try {
                        CrimsonViewPanel panel = getHttpPanel();
                        if (clear || msg == null) {
                            panel.clearDisplay();
                        } else {
                            panel.displayMessage(msg);
                        }
                    } catch (Exception e) {
                        LOGGER.warn("Error displaying HTTP message", e);
                    }
                });
    }

    public ExtensionCrimsonView() {
        super(NAME);
        setI18nPrefix(PREFIX);
    }

    @Override
    public void hook(ExtensionHook extensionHook) {
        super.hook(extensionHook);

        // API surface for scripted report evidence (CrimsonView render)
        extensionHook.addApiImplementor(new ApiCrimsonView(this));

        getRedactConfig().load();

        if (hasView()) {
            extensionHook.getHookView().addWorkPanel((AbstractPanel) getHttpPanel());
            extensionHook
                    .getHookView()
                    .addRequestPanelDisplayedMessageChangedListener(messageChangedListener);
            extensionHook
                    .getHookView()
                    .addResponsePanelDisplayedMessageChangedListener(messageChangedListener);
            extensionHook.getHookView().addOptionPanel((AbstractParamPanel) getOptionsPanel());

            // Register popup menu for History/Sites context menu
            extensionHook.getHookMenu().addPopupMenuItem(
                    new PopupMenuItemOpenInCrimsonView(this));
        }

        // Register annotation database table for session persistence
        try {
            annotationTable = new AnnotationTable();
            connectAnnotationTable(Model.getSingleton().getDb(), annotationTable);
        } catch (Exception e) {
            LOGGER.warn("Could not register annotation database table", e);
        }

        // Hook session lifecycle to flush/load annotations
        extensionHook.addSessionListener(new SessionChangedListener() {
            @Override
            public void sessionChanged(Session session) {
                // ZAP also calls this after a save. The session is then the same one.
                if (isSameSession(session)) {
                    return;
                }
                // New session loaded — clear in-memory stores and display panes
                CrimsonViewPanel panel = httpPanel;
                if (panel != null) {
                    panel.clearInMemoryStores();
                    SwingUtilities.invokeLater(panel::clearDisplay);
                }
            }

            @Override
            public void sessionAboutToChange(Session session) {
                rememberSession(Model.getSingleton().getSession());
                // Session is about to close — flush current in-memory stores to DB
                if (getRedactConfig().isPersistentAnnotations()) {
                    CrimsonViewPanel panel = httpPanel;
                    AnnotationTable table = annotationTable;
                    if (panel != null && table != null) {
                        try {
                            panel.flushAnnotationsToDb(table);
                        } catch (Exception e) {
                            LOGGER.warn("Failed to flush annotations to database", e);
                        }
                    }
                }
            }

            @Override
            public void sessionScopeChanged(Session session) {
                // no-op
            }

            @Override
            public void sessionModeChanged(Mode mode) {
                // no-op
            }
        });

        LOGGER.info("Crimson View extension hooked successfully");
    }

    /**
     * Registers the table and connects it to the open database. ZAP opens the database before it
     * calls hook. The listener does not get that first event.
     */
    static void connectAnnotationTable(Database db, AnnotationTable table)
            throws DatabaseException, DatabaseUnsupportedException {
        db.addDatabaseListener(table);
        table.databaseOpen(db.getDatabaseServer());
        table.follow(db::getDatabaseServer);
    }

    /** Stores the data of the current session. */
    void rememberSession(Session session) {
        if (session != null) {
            sessionData.remember(session);
        }
    }

    /** Returns true when ZAP holds the data that was last stored, as after a save. */
    boolean isSameSession(Session session) {
        boolean same = sessionData.isSame(session);
        sessionData.remember(session);
        return same;
    }

    /** Connects the annotation table. The listener alone does not see the open database. */
    @Override
    public void databaseOpen(Database db) throws DatabaseException, DatabaseUnsupportedException {
        AnnotationTable table = annotationTable;
        if (table != null) {
            table.databaseOpen(db.getDatabaseServer());
        }
    }

    @Override
    public boolean canUnload() {
        return true;
    }

    @Override
    public void unload() {
        super.unload();
        CrimsonViewPanel panel = httpPanel;
        AnnotationTable table = annotationTable;
        if (panel != null && table != null && redactConfig != null
                && redactConfig.isPersistentAnnotations()) {
            try {
                panel.flushAnnotationsToDb(table);
            } catch (Exception e) {
                LOGGER.warn("Failed to flush annotations before unload", e);
            }
        }
        if (table != null) {
            try {
                Model.getSingleton().getDb().removeDatabaseListener(table);
            } catch (Exception ignored) {
            }
        }
        if (panel != null) {
            panel.cleanup();
        }
        httpPanel = null;
        optionsPanel = null;
        redactConfig = null;
        annotationTable = null;
    }

    @Override
    public String getAuthor() {
        return "Renico Koen / crimsonwall.com";
    }

    @Override
    public String getDescription() {
        return getMessages().getString("crimsonview.desc");
    }

    @Override
    public URL getURL() {
        try {
            return URI.create("https://github.com/crimsonwall/crimsonview").toURL();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Returns the main HTTP display panel, creating it lazily on first access.
     *
     * @return the {@link CrimsonViewPanel} instance
     */
    public synchronized CrimsonViewPanel getHttpPanel() {
        if (httpPanel == null) {
            httpPanel = new CrimsonViewPanel(this);
        }
        return httpPanel;
    }

    /** Returns the already-created panel, or {@code null}. */
    public CrimsonViewPanel getExistingHttpPanel() {
        return httpPanel;
    }

    /**
     * Returns the options/settings panel, creating it lazily on first access.
     *
     * @return the {@link OptionsRedactPanel} instance
     */
    public synchronized OptionsRedactPanel getOptionsPanel() {
        if (optionsPanel == null) {
            optionsPanel = new OptionsRedactPanel(this);
        }
        return optionsPanel;
    }

    /**
     * Returns the redaction configuration, creating it lazily on first access.
     *
     * @return the {@link RedactConfig} instance
     */
    public synchronized RedactConfig getRedactConfig() {
        if (redactConfig == null) {
            redactConfig = new RedactConfig();
        }
        return redactConfig;
    }

    /**
     * Returns the annotation database table, or {@code null} if not yet registered.
     *
     * @return the {@link AnnotationTable} instance
     */
    public AnnotationTable getAnnotationTable() {
        return annotationTable;
    }

    /**
     * Re-renders the currently displayed message using the latest redaction config.
     * Called after options are saved to reflect changes immediately.
     */
    public void refreshCurrentMessage() {
        CrimsonViewPanel panel = httpPanel;
        if (panel != null) {
            panel.refresh();
        }
    }

    /**
     * Returns the scaled add-on icon, loading it once and caching it.
     *
     * @return the panel icon
     */
    public static synchronized ImageIcon getIcon() {
        if (cachedIcon == null) {
            cachedIcon =
                    new ImageIcon(
                            DisplayUtils.getScaledIcon(
                                            ExtensionCrimsonView.class.getResource(
                                                    "crimsonview-icon.png"))
                                    .getImage());
        }
        return cachedIcon;
    }
}
