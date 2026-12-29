package com.sqlai.core.ui.components.terminal;

import static com.sqlai.core.logging.LogCategory.TERMINAL;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import com.kodedu.terminalfx.TerminalLook;
import com.kodedu.terminalfx.TerminalSession;
import com.kodedu.terminalfx.TerminalView;
import com.kodedu.terminalfx.local.LocalShell;
import com.kodedu.terminalfx.local.LocalShellSpec;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * Multi-terminal container with a terminal viewport on the left/center and a
 * list of active terminals on the right supporting creation, renaming, and termination.
 */
public class TerminalManagerPane extends SplitPane {

	private final ExecutorService workers;
	private final StackPane terminalHost = new StackPane();
	private final ObservableList<TerminalEntry> entries = FXCollections.observableArrayList();
	private final ListView<TerminalEntry> terminalListView = new ListView<>(entries);
	private final VBox emptyState = new VBox(10);
	private int nextTerminalIndex = 1;

	public TerminalManagerPane(ExecutorService workers) {
		this.workers = workers;

		setupEmptyState();
		terminalHost.getChildren().add(emptyState);
		VBox sidebar = buildSidebar();
		SplitPane.setResizableWithParent(sidebar, false);
		getItems().addAll(terminalHost, sidebar);
		setDividerPositions(0.8);

		sceneProperty().flatMap(javafx.scene.Scene::windowProperty)
				.flatMap(javafx.stage.Window::showingProperty).subscribe(showing -> {
					if (Boolean.TRUE.equals(showing) && nextTerminalIndex == 1 && !workers.isShutdown()) {
						createTerminal();
					}
				});
	}

	/**
	 * Creates and selects a new terminal session.
	 */
	public void createTerminal() {
		String defaultName = "Terminal " + nextTerminalIndex++;
		TerminalView view = new TerminalView(createDefaultLook());

		view.onCopy(text -> {
			ClipboardContent content = new ClipboardContent();
			content.putString(text);
			Clipboard.getSystemClipboard().setContent(content);
		});
		view.onPasteRequested(() -> view.paste(Clipboard.getSystemClipboard().getString()));

		TerminalSession session = new TerminalSession(
				view,
				new LocalShell(createDefaultShellSpec(), workers),
				workers);

		TerminalEntry entry = new TerminalEntry(defaultName, view, session);

		session.onExit(how -> Platform.runLater(() -> {
			TERMINAL.info("Shell exited", defaultName);
			view.write("\r\n[process " + how + "]\r\n");
		}));

		view.setVisible(false);
		view.setManaged(false);
		terminalHost.getChildren().add(view);
		entries.add(entry);

		session.start();
		TERMINAL.info("Terminal opened", defaultName);
		terminalListView.getSelectionModel().select(entry);
	}

	/**
	 * Terminates the given terminal session and removes it from the list.
	 */
	public void terminateTerminal(TerminalEntry entry) {
		if (entry == null) {
			return;
		}
		int index = entries.indexOf(entry);
		if (index < 0) {
			return;
		}

		boolean wasSelected = terminalListView.getSelectionModel().getSelectedItem() == entry;
		entries.remove(entry);
		terminalHost.getChildren().remove(entry.view);
		entry.session.close();

		if (entries.isEmpty()) {
			updateEmptyStateVisibility();
		} else if (wasSelected) {
			int nextIndex = Math.min(index, entries.size() - 1);
			terminalListView.getSelectionModel().select(nextIndex);
		}
	}

	/**
	 * Closes all active terminal sessions.
	 */
	public void closeAll() {
		for (TerminalEntry entry : entries) {
			entry.session.close();
		}
		entries.clear();
		terminalHost.getChildren().setAll(emptyState);
		updateEmptyStateVisibility();
	}

	private VBox buildSidebar() {
		Label headerLabel = new Label("Terminals");

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);

		Button addButton = createIconButton(FontAwesomeSolid.PLUS, "New Terminal");
		addButton.setOnAction(e -> createTerminal());

		HBox header = new HBox(6, headerLabel, spacer, addButton);
		header.setAlignment(Pos.CENTER_LEFT);
		header.setPadding(new Insets(4, 6, 4, 8));

		terminalListView.setCellFactory(lv -> new TerminalListCell(this::terminateTerminal));
		terminalListView.getSelectionModel().selectedItemProperty().addListener((obs, oldEntry, newEntry) -> {
			for (TerminalEntry entry : entries) {
				boolean active = entry == newEntry;
				entry.view.setVisible(active);
				entry.view.setManaged(active);
			}
			updateEmptyStateVisibility();
			if (newEntry != null) {
				Platform.runLater(newEntry.view::focusTerminal);
			}
		});
		VBox.setVgrow(terminalListView, Priority.ALWAYS);

		VBox sidebar = new VBox(header, terminalListView);
		sidebar.setPrefWidth(220);
		sidebar.setMinWidth(140);
		return sidebar;
	}

	private void setupEmptyState() {
		Label message = new Label("No active terminals");

		Button newBtn = new Button("New Terminal");
		newBtn.setGraphic(new FontIcon(FontAwesomeSolid.PLUS));
		newBtn.setOnAction(e -> createTerminal());

		emptyState.setAlignment(Pos.CENTER);
		emptyState.getChildren().addAll(message, newBtn);
	}

	private void updateEmptyStateVisibility() {
		boolean empty = entries.isEmpty();
		emptyState.setVisible(empty);
		emptyState.setManaged(empty);
	}

	private static TerminalLook createDefaultLook() {
		return TerminalLook.light();
	}

	private static LocalShellSpec createDefaultShellSpec() {
		LocalShellSpec defaultSpec = LocalShellSpec.defaultShell();
		Map<String, String> env = new HashMap<>(defaultSpec.environment());
		env.putIfAbsent("TERM", "xterm-256color");
		env.putIfAbsent("COLORTERM", "truecolor");
		env.putIfAbsent("CLICOLOR", "1");
		env.putIfAbsent("FORCE_COLOR", "1");
		if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
			env.put("PROMPT", "$E[36m$P$E[32m$G$E[0m ");
		}
		return new LocalShellSpec(
				defaultSpec.command(),
				defaultSpec.directory(),
				env,
				"xterm-256color");
	}

	private static Button createIconButton(FontAwesomeSolid iconType, String tooltipText) {
		FontIcon icon = new FontIcon(iconType);
		icon.setIconSize(12);

		Button button = new Button();
		button.setGraphic(icon);
		button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
		button.setTooltip(new Tooltip(tooltipText));
		button.setFocusTraversable(false);
		return button;
	}

	/**
	 * Represents a single terminal instance in the list.
	 */
	public static final class TerminalEntry {
		private final StringProperty name = new SimpleStringProperty();
		private final TerminalView view;
		private final TerminalSession session;

		private TerminalEntry(String name, TerminalView view, TerminalSession session) {
			this.name.set(name);
			this.view = view;
			this.session = session;
		}

		public String getName() {
			return name.get();
		}

		public void setName(String value) {
			if (value != null && !value.isBlank()) {
				name.set(value.trim());
			}
		}

		public StringProperty nameProperty() {
			return name;
		}
	}

	private static final class TerminalListCell extends ListCell<TerminalEntry> {
		private final HBox row = new HBox(6);
		private final FontIcon terminalIcon = new FontIcon(FontAwesomeSolid.TERMINAL);
		private final Label nameLabel = new Label();
		private final TextField nameField = new TextField();
		private final Button terminateButton = createIconButton(FontAwesomeSolid.TRASH, "Terminate Terminal");
		private boolean editing;

		private TerminalListCell(Consumer<TerminalEntry> onTerminate) {
			terminalIcon.setIconSize(12);

			nameLabel.setMaxWidth(Double.MAX_VALUE);
			HBox.setHgrow(nameLabel, Priority.ALWAYS);

			nameField.setVisible(false);
			nameField.setManaged(false);
			HBox.setHgrow(nameField, Priority.ALWAYS);

			row.setAlignment(Pos.CENTER_LEFT);
			row.getChildren().addAll(terminalIcon, nameLabel, nameField, terminateButton);

			setContentDisplay(ContentDisplay.GRAPHIC_ONLY);

			nameLabel.setOnMouseClicked(e -> {
				if (e.getClickCount() == 2 && getItem() != null) {
					startEditing();
					e.consume();
				}
			});
			terminateButton.setOnAction(e -> {
				TerminalEntry item = getItem();
				if (item != null) {
					onTerminate.accept(item);
				}
			});

			nameField.setOnKeyPressed(e -> {
				if (e.getCode() == KeyCode.ENTER) {
					commitEditName();
					e.consume();
				} else if (e.getCode() == KeyCode.ESCAPE) {
					cancelEditName();
					e.consume();
				}
			});
			nameField.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
				if (wasFocused && !isFocused && editing) {
					commitEditName();
				}
			});
		}

		@Override
		protected void updateItem(TerminalEntry item, boolean empty) {
			super.updateItem(item, empty);
			nameLabel.textProperty().unbind();
			if (empty || item == null) {
				setGraphic(null);
				return;
			}
			editing = false;
			nameField.setVisible(false);
			nameField.setManaged(false);
			nameLabel.setVisible(true);
			nameLabel.setManaged(true);
			nameLabel.textProperty().bind(item.nameProperty());
			setGraphic(row);
		}

		private void startEditing() {
			TerminalEntry item = getItem();
			if (item == null) {
				return;
			}
			editing = true;
			nameField.setText(item.getName());
			nameLabel.setVisible(false);
			nameLabel.setManaged(false);
			nameField.setVisible(true);
			nameField.setManaged(true);
			Platform.runLater(() -> {
				nameField.requestFocus();
				nameField.selectAll();
			});
		}

		private void commitEditName() {
			if (!editing) {
				return;
			}
			editing = false;
			TerminalEntry item = getItem();
			if (item != null) {
				item.setName(nameField.getText());
			}
			nameField.setVisible(false);
			nameField.setManaged(false);
			nameLabel.setVisible(true);
			nameLabel.setManaged(true);
		}

		private void cancelEditName() {
			editing = false;
			nameField.setVisible(false);
			nameField.setManaged(false);
			nameLabel.setVisible(true);
			nameLabel.setManaged(true);
		}
	}
}
