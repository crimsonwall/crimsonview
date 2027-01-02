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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.crimsonwall.crimsonview.db.AnnotationTable;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.parosproxy.paros.Constant;
import org.parosproxy.paros.extension.ExtensionHook;
import org.parosproxy.paros.db.Database;
import org.parosproxy.paros.db.paros.ParosDatabase;
import org.parosproxy.paros.db.paros.ParosDatabaseServer;
import org.parosproxy.paros.extension.option.DatabaseParam;
import org.parosproxy.paros.model.Model;
import org.parosproxy.paros.model.Session;
import org.parosproxy.paros.model.SiteMap;
import org.zaproxy.zap.utils.I18N;
import org.zaproxy.zap.utils.ZapXmlConfiguration;

/** A save must not clear the annotations of the open session. */
class SessionSaveTest {

    @Test
    void saveKeepsTheSameSessionAndOpenDoesNot() {
        ExtensionCrimsonView extension = new ExtensionCrimsonView();
        Session session = mock(Session.class);
        when(session.getSessionId()).thenReturn(1000L);
        extension.rememberSession(session);
        assertTrue(extension.isSameSession(session));
        when(session.getSessionId()).thenReturn(2000L);
        assertFalse(extension.isSameSession(session));
        assertFalse(extension.isSameSession(null));
    }

    /** A "Save as" copy has the ID of the original. ZAP builds a new Sites tree at each open. */
    @Test
    void openingTheOriginalFromItsCopyIsAnotherSession() {
        ExtensionCrimsonView extension = new ExtensionCrimsonView();
        Session session = mock(Session.class);
        when(session.getSessionId()).thenReturn(1000L);
        SiteMap copyTree = mock(SiteMap.class);
        when(session.getSiteTree()).thenReturn(copyTree);
        extension.rememberSession(session);
        SiteMap originalTree = mock(SiteMap.class);
        when(session.getSiteTree()).thenReturn(originalTree);
        assertFalse(extension.isSameSession(session));
    }

    // The test fails when hook does not connect the table.
    @Test
    void hookConnectsTheTable(@TempDir Path home) throws Exception {
        Constant.setZapHome(home.toString());
        Constant.messages = new I18N(Locale.ENGLISH);
        Connection conn = DriverManager.getConnection("jdbc:hsqldb:mem:crimson-h2", "SA", "");
        ParosDatabaseServer server = mock(ParosDatabaseServer.class);
        when(server.getSingletonConnection()).thenReturn(conn);
        when(server.getNewConnection()).thenReturn(conn);
        Database db = mock(Database.class);
        when(db.getDatabaseServer()).thenReturn(server);
        Model model = mock(Model.class);
        when(model.getDb()).thenReturn(db);
        ExtensionCrimsonView extension = new ExtensionCrimsonView();

        try (MockedStatic<Model> mocked = mockStatic(Model.class)) {
            mocked.when(Model::getSingleton).thenReturn(model);
            extension.hook(mock(ExtensionHook.class));
        }
        AnnotationTable table = extension.getAnnotationTable();
        table.insert(8, true, "MANUAL_REDACT", 0, 6, 0, null, "CW-two");

        assertEquals(1, table.selectByHistoryId(8).size());
    }

    /**
     * "Save as" in ZAP 2.17.1 closes the database, copies its files to the new name and opens the
     * copy. The close removes all database listeners. ZAP then calls databaseOpen of each
     * extension. This test does the same steps with the ZAP database classes.
     */
    @Test
    void annotationsGoToTheNewSessionFileAtSaveAs(@TempDir Path dir) throws Exception {
        ParosDatabase db = newSession(dir);
        AnnotationTable table = new AnnotationTable();
        ExtensionCrimsonView.connectAnnotationTable(db, table);
        table.insert(9, true, "HIGHLIGHT", 0, 6, 0, null, "CW-before-save");

        db.close(false, false);
        copy(dir, "crimson-first", "crimson-second");
        db.open(dir.resolve("crimson-second.session").toString());
        table.databaseOpen(db.getDatabaseServer());
        table.insert(10, true, "HIGHLIGHT", 0, 6, 0, null, "CW-after-save");
        db.close(false, false);

        db.open(dir.resolve("crimson-second.session").toString());
        assertEquals(1, rows(db, 9));
        assertEquals(1, rows(db, 10));
        db.close(false, false);
    }

    /**
     * "Snapshot session" also closes the database and opens it again. ZAP tells no extension then.
     */
    @Test
    void annotationsAfterASnapshotStay(@TempDir Path dir) throws Exception {
        ParosDatabase db = newSession(dir);
        AnnotationTable table = new AnnotationTable();
        ExtensionCrimsonView.connectAnnotationTable(db, table);

        db.close(false, false);
        copy(dir, "crimson-first", "crimson-snapshot");
        db.open(dir.resolve("crimson-first.session").toString());
        table.insert(11, true, "HIGHLIGHT", 0, 6, 0, null, "CW-after-snapshot");

        assertEquals(1, rows(db, 11));
        assertEquals(1, table.selectByHistoryId(11).size());
        db.close(false, false);
    }

    /** Opens a new session database, as ZAP does: from its empty database script. */
    private static ParosDatabase newSession(Path dir) throws Exception {
        Constant.setZapHome(dir.resolve("home").toString());
        Constant.messages = new I18N(Locale.ENGLISH);
        DatabaseParam options = new DatabaseParam();
        options.load(new ZapXmlConfiguration());
        ParosDatabase db = new ParosDatabase();
        db.setDatabaseOptions(options);
        try (InputStream script =
                Constant.class.getResourceAsStream("/org/zaproxy/zap/resources/zapdb.script")) {
            Files.copy(script, dir.resolve("crimson-first.session.script"));
        }
        db.open(dir.resolve("crimson-first.session").toString());
        return db;
    }

    /** Copies the database files to a new name. */
    private static void copy(Path dir, String from, String to) throws Exception {
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.toList()) {
                String name = file.getFileName().toString();
                if (name.startsWith(from + ".session")) {
                    Files.copy(file, dir.resolve(name.replace(from, to)));
                }
            }
        }
    }

    /** Reads the rows of one history record with a new connection. */
    private static int rows(ParosDatabase db, int historyId) throws Exception {
        ParosDatabaseServer server = (ParosDatabaseServer) db.getDatabaseServer();
        try (Connection c = server.getNewConnection();
                var statement = c.createStatement();
                var result =
                        statement.executeQuery(
                                "SELECT * FROM crimsonview_annotations WHERE history_id = "
                                        + historyId)) {
            int n = 0;
            while (result.next()) {
                n++;
            }
            return n;
        }
    }

    // Uses an in-memory database. ZAP opens the database before it calls hook.
    @Test
    void tableIsConnectedToTheDatabaseThatIsAlreadyOpen() throws Exception {
        Connection conn = DriverManager.getConnection("jdbc:hsqldb:mem:crimson-h1", "SA", "");
        ParosDatabaseServer server = mock(ParosDatabaseServer.class);
        when(server.getSingletonConnection()).thenReturn(conn);
        when(server.getNewConnection()).thenReturn(conn);
        Database db = mock(Database.class);
        when(db.getDatabaseServer()).thenReturn(server);
        AnnotationTable table = new AnnotationTable();

        ExtensionCrimsonView.connectAnnotationTable(db, table);
        table.insert(7, true, "MANUAL_REDACT", 0, 6, 0, null, "CW-one");

        verify(db).addDatabaseListener(table);
        assertEquals(1, table.selectByHistoryId(7).size());
    }
}
