package org.btik.espidf.project.open;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 打开已有 ESP-IDF 项目功能的开关。
 */
@State(name = "ESP_IDF_OPEN_PROJECT_SETTINGS",
        storages = {@Storage("espidf_open_project.xml")})
public class IdfOpenProjectSettings implements PersistentStateComponent<IdfOpenProjectSettings.State> {

    public static class State {
        public boolean interceptionEnabled = true;
        public boolean askOnCommandLineOpen = false;
    }

    private State state = new State();

    public static boolean isInterceptionEnabled() {
        return getInstance().state.interceptionEnabled;
    }

    public static boolean isAskOnCommandLineOpen() {
        return getInstance().state.askOnCommandLineOpen;
    }

    private static IdfOpenProjectSettings getInstance() {
        return ApplicationManager.getApplication().getService(IdfOpenProjectSettings.class);
    }

    @Override
    public @Nullable State getState() {
        return state;
    }

    @Override
    public void loadState(@NotNull State state) {
        this.state = state;
    }
}
