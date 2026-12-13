package org.btik.espidf.project.generator.toolchain;

import com.google.gson.JsonParseException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class EimDialogTest {
    private static final String VALID_CONFIG = """
            {"idfInstalled": [{"name": "v5.5", "activationScript": "/idf/export.sh", "path": "/idf"}]}
            """;

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void requiresExactEimFileNameForManualPaths() throws Exception {
        Path config = temp.newFile("eim_idf.json").toPath();
        assertTrue(EimDialog.isEimConfigFile(config));
        assertFalse(EimDialog.isEimConfigFile(config.resolveSibling("EIM_IDF.JSON")));
        assertFalse(EimDialog.isEimConfigFile(temp.newFile("other.json").toPath()));
        assertFalse(EimDialog.isEimConfigFile(temp.newFolder("dir", "eim_idf.json").toPath()));
    }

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
    public void keepsValidInstallationsInOrderWhenSomeEntriesAreIncomplete() throws Exception {
        Path path = temp.newFile("eim_idf.json").toPath();
        Files.writeString(path, """
                {"idfInstalled": [
                    null,
                    {"name":"v5.5","activationScript":"/a/export.sh","path":"/a"},
                    {}, {"name":"  "}, 42, [],
                    {"name":"broken","path":{}}, {"name":"bad","activationScript":[]},
                    {"name":"v6.0","activationScript":"/b/export.sh","path":"/b"}
                ]}
                """);

        assertEquals(List.of("v5.5", "v6.0"), EimDialog.readInstalledIdfs(path).stream()
                .map(EimDialog.EimIdfItemInfo::name).toList());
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
