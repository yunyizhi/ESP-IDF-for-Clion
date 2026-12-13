package org.btik.espidf.project.open;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class IdfProjectOpenDetectorTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private Path root() {
        return temporaryFolder.getRoot().toPath();
    }

    private void write(String relative, String content) throws Exception {
        Path file = root().resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    @Test
    public void includeProjectCmakeIsIdf() throws Exception {
        write("CMakeLists.txt", "cmake_minimum_required(VERSION 3.16)\n"
                + "include($ENV{IDF_PATH}/tools/cmake/project.cmake)\nproject(demo)\n");
        assertTrue(IdfProjectOpenDetector.isIdfProject(root()));
    }

    @Test
    public void includeIdfPathVariableIsIdf() throws Exception {
        write("CMakeLists.txt", "cmake_minimum_required(VERSION 3.16)\n"
                + "include(${IDF_PATH}/tools/cmake/project.cmake)\nproject(demo)\n");
        assertTrue(IdfProjectOpenDetector.isIdfProject(root()));
    }

    @Test
    public void idfBuildProcessIsIdf() throws Exception {
        write("CMakeLists.txt", "cmake_minimum_required(VERSION 3.16)\n"
                + "idf_build_process(esp32)\n");
        assertTrue(IdfProjectOpenDetector.isIdfProject(root()));
    }

    @Test
    public void componentRegisterInRootIsIdf() throws Exception {
        write("CMakeLists.txt", "idf_component_register(SRCS \"main.c\")\n");
        assertTrue(IdfProjectOpenDetector.isIdfProject(root()));
    }

    @Test
    public void plainCmakeProjectIsNotIdf() throws Exception {
        write("CMakeLists.txt", "cmake_minimum_required(VERSION 3.16)\nproject(bk7258)\n");
        assertFalse(IdfProjectOpenDetector.isIdfProject(root()));
    }

    @Test
    public void nestedCmakeListsIsNotEnough() throws Exception {
        write("main/CMakeLists.txt", "idf_component_register(SRCS \"main.c\")\n");
        assertFalse(IdfProjectOpenDetector.isIdfProject(root()));
    }

    @Test
    public void cmakeXmlWithProfileMeansConfigured() throws Exception {
        write(".idea/cmake.xml", "<project version=\"4\"><component name=\"CMakeSharedSettings\">"
                + "<option name=\"profiles\"><list><profile name=\"idf\"/></list></option>"
                + "</component></project>");
        assertTrue(IdfProjectOpenDetector.isAlreadyConfigured(root()));
    }

    @Test
    public void emptyCmakeXmlMeansNotConfigured() throws Exception {
        write(".idea/cmake.xml", "<project version=\"4\"/>");
        assertFalse(IdfProjectOpenDetector.isAlreadyConfigured(root()));
    }

    @Test
    public void idfSettingsWithProfileMeansConfigured() throws Exception {
        write(".idea/espidf_settings.xml", "<component name=\"ESP-IDF_SETTINGS\">"
                + "<option name=\"cmakeProfile\" value=\"idf\" /></component>");
        assertTrue(IdfProjectOpenDetector.isAlreadyConfigured(root()));
    }

    @Test
    public void buildCacheMeansConfigured() throws Exception {
        write("build/CMakeCache.txt", "CMAKE_PROJECT_NAME:STATIC=demo\n");
        assertTrue(IdfProjectOpenDetector.isAlreadyConfigured(root()));
    }

    @Test
    public void freshDirectoryIsNotConfigured() throws Exception {
        assertFalse(IdfProjectOpenDetector.isAlreadyConfigured(root()));
    }
}
