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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.crimsonwall.crimsonview.ExtensionCrimsonView;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;
import org.parosproxy.paros.Constant;
import org.zaproxy.zap.utils.I18N;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JCheckBox;
import javax.swing.JRadioButton;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Grey buttons must have the colours of the panel in the look of ZAP, in both themes. */
class DisabledButtonLookTest {

    @TempDir Path home;

    @Test
    void greyButtonsHaveThePanelColours() throws Exception {
        Constant.setZapHome(home.toString());
        // Start the constants now. A later start replaces the messages.
        Constant.getInstance();
        Constant.messages = new I18N(Locale.ENGLISH);
        Constant.messages.addMessageBundle(
                "crimsonview",
                ResourceBundle.getBundle(
                        "com.crimsonwall.crimsonview.resources.Messages", Locale.ENGLISH));
        LookAndFeel before = UIManager.getLookAndFeel();
        List<String> wrong = new ArrayList<>();
        int[] found = {0};
        SwingUtilities.invokeAndWait(
                () -> {
                    try {
                        flatLook();
                        ExtensionCrimsonView extension = new ExtensionCrimsonView();
                        CrimsonViewPanel panel = new CrimsonViewPanel(extension);
                        for (boolean light : new boolean[] {false, true}) {
                            extension.getRedactConfig().setLightModeEnabled(light);
                            panel.refresh();
                            paint(panel, light ? "light" : "dark");
                            found[0] += check(panel, !light, wrong);
                        }
                        UIManager.setLookAndFeel(before);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
        assertTrue(found[0] > 0, "No grey button");
        assertEquals(List.of(), wrong);
    }

    /** Installs the look of ZAP, from the ZAP installation when it is there. */
    private static void flatLook() throws Exception {
        File jar = new File("/home/renico/ZAP_2.17.1/lib/flatlaf-3.8.jar");
        // The parent has no FlatLaf, so that the classes come from this file.
        ClassLoader loader =
                jar.isFile()
                        ? new URLClassLoader(
                                new URL[] {jar.toURI().toURL()},
                                ClassLoader.getPlatformClassLoader())
                        : DisabledButtonLookTest.class.getClassLoader();
        LookAndFeel look =
                (LookAndFeel)
                        loader.loadClass("com.formdev.flatlaf.FlatLightLaf")
                                .getDeclaredConstructor()
                                .newInstance();
        Thread thread = Thread.currentThread();
        ClassLoader before = thread.getContextClassLoader();
        thread.setContextClassLoader(loader);
        try {
            UIManager.setLookAndFeel(look);
        } finally {
            thread.setContextClassLoader(before);
        }
        UIManager.getLookAndFeelDefaults().put("ClassLoader", loader);
    }

    /**
     * Paints each grey button. Adds the text of a button that has a light block on the dark theme,
     * or a dark block on the light theme. Returns the number of grey buttons.
     */
    private static int check(Component c, boolean dark, List<String> wrong) {
        int found = 0;
        if (c instanceof AbstractButton b
                && !(c instanceof JCheckBox)
                && !(c instanceof JRadioButton)
                && b.getText() != null
                && !b.getText().isEmpty()
                && !b.isEnabled()) {
            b.setSize(b.getPreferredSize());
            BufferedImage image =
                    new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            b.paint(g);
            g.dispose();
            Color colour = new Color(image.getRGB(4, b.getHeight() / 2));
            int light = Math.max(colour.getRed(), Math.max(colour.getGreen(), colour.getBlue()));
            if (dark ? light > 128 : light < 160) {
                wrong.add((dark ? "dark " : "light ") + b.getText() + " " + light);
            }
            found++;
        }
        if (c instanceof Container container) {
            for (Component child : container.getComponents()) {
                found += check(child, dark, wrong);
            }
        }
        return found;
    }

    /** Writes an image of the panel, so that a person can look at it. */
    private static void paint(Component c, String name) {
        c.setSize(1200, 500);
        layout(c);
        layout(c);
        BufferedImage image = new BufferedImage(1200, 500, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        c.printAll(g);
        g.dispose();
        try {
            new File("build/ui-look").mkdirs();
            ImageIO.write(image, "png", new File("build/ui-look/" + name + ".png"));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void layout(Component c) {
        c.doLayout();
        if (c instanceof Container container) {
            for (Component child : container.getComponents()) {
                layout(child);
            }
        }
    }
}
