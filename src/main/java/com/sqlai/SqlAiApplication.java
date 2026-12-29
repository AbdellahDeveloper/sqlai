package com.sqlai;

import static com.sqlai.core.logging.LogCategory.APPLICATION;

import java.io.IOException;
import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.DatabaseRegistry;
import com.sqlai.core.ui.constants.UiConstants;
import com.sqlai.core.ui.services.ApplicationIcon;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class SqlAiApplication extends Application {

    @Override
    public void start(Stage stage) throws IOException {
        ApplicationIcon.install(stage);
        Parent root = FXMLLoader.load(getClass().getResource("/fxml/connection-view.fxml"));
        Scene scene = new Scene(root, UiConstants.DEFAULT_SCENE_WIDTH, UiConstants.DEFAULT_SCENE_HEIGHT);

        stage.setTitle(UiConstants.APP_TITLE);
        stage.setScene(scene);
        stage.setMaximized(true);
        stage.show();
        APPLICATION.info("SQLAI started", "Java " + Runtime.version().feature());
    }

    @Override
    public void stop() {
        DatabaseRegistry.getAvailableProviders().forEach(DatabaseProvider::shutdown);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
