package org.btik.espidf.project.open;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class IdfSdkconfigDefaultsTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void sdkconfigTakesPrecedence() throws Exception {
        Path dir = temporaryFolder.getRoot().toPath();
        Files.writeString(dir.resolve("sdkconfig"),
                "CONFIG_IDF_TARGET=\"esp32s3\"\n", StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("sdkconfig.defaults"),
                "CONFIG_IDF_TARGET=esp32c3\n", StandardCharsets.UTF_8);

        IdfSdkconfigDefaults.ResolvedTarget resolved = IdfSdkconfigDefaults.resolve(dir);

        assertEquals("esp32s3", resolved.target());
        assertTrue(resolved.fromSdkconfig());
        assertFalse(resolved.fromDefaults());
    }

    @Test
    public void defaultsUsedAsSuggestion() throws Exception {
        Path dir = temporaryFolder.getRoot().toPath();
        Files.writeString(dir.resolve("sdkconfig.defaults"),
                "CONFIG_IDF_TARGET=esp32c3\n", StandardCharsets.UTF_8);

        IdfSdkconfigDefaults.ResolvedTarget resolved = IdfSdkconfigDefaults.resolve(dir);

        assertEquals("esp32c3", resolved.target());
        assertFalse(resolved.fromSdkconfig());
        assertTrue(resolved.fromDefaults());
    }

    @Test
    public void nothingFound() throws Exception {
        Path dir = temporaryFolder.getRoot().toPath();
        IdfSdkconfigDefaults.ResolvedTarget resolved = IdfSdkconfigDefaults.resolve(dir);
        assertNull(resolved.target());
        assertFalse(resolved.found());
    }

    @Test
    public void commentedTargetIsIgnored() throws Exception {
        Path dir = temporaryFolder.getRoot().toPath();
        Files.writeString(dir.resolve("sdkconfig.defaults"),
                "# CONFIG_IDF_TARGET=esp32\n", StandardCharsets.UTF_8);

        IdfSdkconfigDefaults.ResolvedTarget resolved = IdfSdkconfigDefaults.resolve(dir);

        assertNull(resolved.target());
    }

    @Test
    public void quotedValueWithWhitespaceIsParsed() throws Exception {
        Path dir = temporaryFolder.getRoot().toPath();
        Files.writeString(dir.resolve("sdkconfig"),
                "  CONFIG_IDF_TARGET = \"esp32p4\"  \r\n", StandardCharsets.UTF_8);

        IdfSdkconfigDefaults.ResolvedTarget resolved = IdfSdkconfigDefaults.resolve(dir);

        assertEquals("esp32p4", resolved.target());
    }

    @Test
    public void rewriteKeepsOtherLinesAndQuoteStyle() throws Exception {
        Path defaults = temporaryFolder.getRoot().toPath().resolve("sdkconfig.defaults");
        Files.writeString(defaults,
                "CONFIG_IDF_TARGET=\"esp32\"\nCONFIG_FREERTOS_HZ=1000\n", StandardCharsets.UTF_8);

        IdfSdkconfigDefaults.rewriteTarget(defaults, "esp32s3");

        String text = Files.readString(defaults, StandardCharsets.UTF_8);
        assertTrue(text.contains("CONFIG_IDF_TARGET=\"esp32s3\""));
        assertTrue(text.contains("CONFIG_FREERTOS_HZ=1000"));
        assertEquals("esp32s3", IdfSdkconfigDefaults.resolve(temporaryFolder.getRoot().toPath()).target());
    }

    @Test
    public void rewriteAppendsWhenTargetMissing() throws Exception {
        Path defaults = temporaryFolder.getRoot().toPath().resolve("sdkconfig.defaults");
        Files.writeString(defaults, "CONFIG_FREERTOS_HZ=1000", StandardCharsets.UTF_8);

        IdfSdkconfigDefaults.rewriteTarget(defaults, "esp32c6");

        String text = Files.readString(defaults, StandardCharsets.UTF_8);
        assertTrue(text.contains("CONFIG_FREERTOS_HZ=1000"));
        assertTrue(text.contains("CONFIG_IDF_TARGET=\"esp32c6\""));
    }
}
