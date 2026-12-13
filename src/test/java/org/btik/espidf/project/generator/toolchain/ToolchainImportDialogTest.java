package org.btik.espidf.project.generator.toolchain;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.btik.espidf.project.generator.toolchain.ToolchainImportDialog.isIdfInstallation;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ToolchainImportDialogTest {
    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void requiresAnInstallationContainingIdfPy() throws Exception {
        assertFalse(isIdfInstallation(null));
        assertFalse(isIdfInstallation(" "));
        assertFalse(isIdfInstallation("bad\0path"));
        Path root = temp.getRoot().toPath().resolve("esp idf");
        assertFalse(isIdfInstallation(root.toString()));
        Files.createDirectories(root.resolve("tools"));
        assertFalse(isIdfInstallation(root.toString()));
        Files.createFile(root.resolve("tools/idf.py"));
        assertTrue(isIdfInstallation(root.toString()));
    }
}
