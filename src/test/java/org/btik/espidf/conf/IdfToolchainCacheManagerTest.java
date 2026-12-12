package org.btik.espidf.conf;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.btik.espidf.conf.IdfToolchainCacheManager.computeStamp;
import static org.btik.espidf.conf.IdfToolchainCacheManager.requireScriptStamp;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

public class IdfToolchainCacheManagerTest {
    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void computesCompatibleStampForReadableFile() throws Exception {
        Path script = temp.newFile("export.sh").toPath();
        Files.writeString(script, "export IDF_PATH=/idf\n");

        String expected = Files.getLastModifiedTime(script).toMillis() + "_" + Files.size(script);
        assertEquals(expected, requireScriptStamp(script.toString()));
        assertEquals(expected, computeStamp(script.toString()));
    }

    @Test
    public void rejectsMissingFilesDirectoriesAndInvalidPaths() throws Exception {
        Path directory = temp.newFolder("scripts").toPath();
        String missingFile = directory.resolve("export.sh").toString();

        assertNull(computeStamp(missingFile));
        assertThrows(IdfToolchainCacheManager.ScriptFileException.class, () -> requireScriptStamp(missingFile));
        assertThrows(IdfToolchainCacheManager.ScriptFileException.class, () -> requireScriptStamp(directory.toString()));
        assertThrows(IdfToolchainCacheManager.ScriptFileException.class, () -> requireScriptStamp("bad\0path"));
    }
}
