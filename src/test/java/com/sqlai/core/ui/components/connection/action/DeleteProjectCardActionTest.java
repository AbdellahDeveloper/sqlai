package com.sqlai.core.ui.components.connection.action;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import com.sqlai.core.project.service.ProjectService;
import com.sqlai.core.ui.components.connection.ProjectCardController;
import com.sqlai.core.ui.services.IDialogService;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DeleteProjectCardActionTest {

    @Test
    void testConfirmedDeletionDeletesProjectAndInvokesCallback() {
        AtomicReference<String> deletedName = new AtomicReference<>();
        AtomicBoolean dialogShown = new AtomicBoolean(false);
        AtomicBoolean callbackInvoked = new AtomicBoolean(false);

        ProjectService mockService = new StubProjectService() {
            @Override
            public void deleteProject(String name) {
                deletedName.set(name);
            }
        };

        IDialogService mockDialog = new IDialogService() {
            @Override
            public boolean showConfirmation(Window owner, String title, String header, String message) {
                return false;
            }

            @Override
            public boolean showConfirmation(Window owner, String title, String header, String message, String confirmButtonText, String cancelButtonText) {
                dialogShown.set(true);
                assertTrue(message.contains("irreversible"));
                return true;
            }
        };

        DeleteProjectCardAction action = new DeleteProjectCardAction(mockService, mockDialog);

        ProjectCardController controller = new ProjectCardController();
        controller.setData("MyTestProject", "root", "localhost", "MySQL");

        ProjectCardActionContext context = new ProjectCardActionContext(controller, null, () -> callbackInvoked.set(true));
        action.execute(context);

        assertTrue(dialogShown.get());
        assertEquals("MyTestProject", deletedName.get());
        assertTrue(callbackInvoked.get());
    }

    @Test
    void testCancelledDeletionDoesNotDeleteProjectOrInvokeCallback() {
        AtomicReference<String> deletedName = new AtomicReference<>();
        AtomicBoolean callbackInvoked = new AtomicBoolean(false);

        ProjectService mockService = new StubProjectService() {
            @Override
            public void deleteProject(String name) {
                deletedName.set(name);
            }
        };

        IDialogService mockDialog = new IDialogService() {
            @Override
            public boolean showConfirmation(Window owner, String title, String header, String message) {
                return false;
            }

            @Override
            public boolean showConfirmation(Window owner, String title, String header, String message, String confirmButtonText, String cancelButtonText) {
                return false;
            }
        };

        DeleteProjectCardAction action = new DeleteProjectCardAction(mockService, mockDialog);

        ProjectCardController controller = new ProjectCardController();
        controller.setData("MyTestProject", "root", "localhost", "MySQL");

        ProjectCardActionContext context = new ProjectCardActionContext(controller, null, () -> callbackInvoked.set(true));
        action.execute(context);

        assertEquals(null, deletedName.get());
        assertFalse(callbackInvoked.get());
    }

    @Test
    void testActionProviderReturnsDeleteAction() {
        DefaultProjectCardActionProvider provider = DefaultProjectCardActionProvider.getInstance();
        ProjectCardController controller = new ProjectCardController();
        List<ProjectCardAction> actions = provider.getActions(controller);

        assertNotNull(actions);
        assertEquals(1, actions.size());
        assertEquals("Delete", actions.get(0).getLabel());
        assertEquals("fas-trash-alt", actions.get(0).getIconLiteral());
    }
}
