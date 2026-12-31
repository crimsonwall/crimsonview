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
import java.sql.Connection;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.parosproxy.paros.Constant;
import org.parosproxy.paros.extension.ExtensionHook;
import org.parosproxy.paros.db.Database;
import org.parosproxy.paros.db.paros.ParosDatabaseServer;
import org.parosproxy.paros.model.Model;
import org.parosproxy.paros.model.Session;
import org.zaproxy.zap.utils.I18N;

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
