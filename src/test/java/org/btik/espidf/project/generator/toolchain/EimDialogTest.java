package org.btik.espidf.project.generator.toolchain;

import com.google.gson.JsonParseException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class EimDialogTest {
    private static final String VALID_CONFIG = """
            {"idfInstalled": [{"name": "v5.5", "activationScript": "/idf/export.sh", "path": "/idf"}]}
            """;

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void readsInstallationsFromAFileWithAnyName() throws Exception {
        Path path = temp.newFile("installations.txt").toPath();
        Files.writeString(path, VALID_CONFIG);

        List<EimDialog.EimIdfItemInfo> installations = EimDialog.readInstalledIdfs(path);

        assertEquals(1, installations.size());
        assertEquals("v5.5", installations.getFirst().name());
        assertEquals("/idf/export.sh", installations.getFirst().activationScript());
    }

    @Test
    public void readsConfigLargerThanOneMib() throws Exception {
        Path path = temp.newFile("large.txt").toPath();
        Files.writeString(path, " ".repeat(1024 * 1024) + VALID_CONFIG);

        List<EimDialog.EimIdfItemInfo> installations = EimDialog.readInstalledIdfs(path);

        assertEquals(1, installations.size());
        assertEquals("v5.5", installations.getFirst().name());
    }

    @Test
    public void rejectsInvalidConfigAndIncompleteEntries() throws Exception {
        Path path = temp.newFile("invalid.json").toPath();
        Files.writeString(path, "{\"idfInstalled\": {}}");
        assertThrows(JsonParseException.class, () -> EimDialog.readInstalledIdfs(path));

        Files.writeString(path, "{\"idfInstalled\": [null, {\"name\": \" \"}]}");
        assertTrue(EimDialog.readInstalledIdfs(path).isEmpty());
    }
}
