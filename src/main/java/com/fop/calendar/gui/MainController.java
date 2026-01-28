package com.fop.calendar.gui;

import com.fop.calendar.CalendarService;
import com.fop.calendar.UserManager;
import com.fop.calendar.model.Event;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.Priority;
import javafx.scene.Cursor;
import javafx.scene.paint.Color;
import javafx.scene.effect.Glow;
import javafx.scene.effect.DropShadow;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Line;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.stage.Stage;
import javafx.stage.Modality;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.EventHandler;
import javafx.util.Duration;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import com.fop.calendar.model.AdditionalFields;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class MainController {
    private CalendarService calendarService; // Backend service for loading/saving/searching events
    private UserManager userManager; // Tracks the currently logged-in user
    private LocalDate currentMonth; // Month currently displayed in the calendar grid
    private LocalDate selectedDate; // Currently selected date in the calendar UI
    private VBox selectedDayBox; // UI node representing the selected day cell (for styling)
    private List<Event> currentDateEvents; // Cached events for the currently focused date
    private Set<Integer> shownReminders; // Prevents showing the same reminder popup repeatedly
    private Timeline reminderTimeline; // Periodic timer for checking reminders
    private EventHandler<KeyEvent> monthNavigationKeyHandler; // Scene-level key handler for month navigation
    
    @FXML private Label monthYearLabel; // Displays the current month/year heading
    @FXML private GridPane calendarGrid; // Calendar day grid (headers + day cells)
    @FXML private ListView<String> eventListView; // No longer in FXML, kept for compatibility
    @FXML private Button prevMonthButton, nextMonthButton, sidebarCreateEventButton; // Calendar navigation + quick-create
    @FXML private Button dateSearchButton, rangeSearchButton, searchButton, statisticsButton, logoutButton; // Sidebar actions
    @FXML private VBox upcomingEventsContainer; // Sidebar list of upcoming events (next 7 days)
    @FXML private VBox notificationsContainer; // Sidebar notifications (due reminders + soon events)

    public MainController() {
        this.currentMonth = LocalDate.now(); // Default to the current month on load
        this.shownReminders = new HashSet<>(); // Start with no reminders shown
    }
    
    public void setUserManager(UserManager userManager) {
        this.userManager = userManager; // Injected after login so we can load the right user's calendar
        try {
            if (userManager != null && userManager.isLoggedIn()) {
                String userId = userManager.getCurrentUser().getUserId(); // User-specific data folder key
                this.calendarService = new CalendarService(userId); // Load calendar scoped to this user
            } else {
                this.calendarService = new CalendarService(); // Fallback (no user context)
            }
            updateCalendarView(); // Render the month grid
            updateUpcomingEvents(); // Populate upcoming events sidebar
            updateNotifications(); // Populate notifications sidebar
            startReminderTimer(); // Start background reminder polling
        } catch (Exception e) {
            e.printStackTrace();
            System.err.println("Error initializing CalendarService: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @FXML
    public void initialize() {
        // eventListView removed from FXML, so skip context menu setup
        
        try {
            if (prevMonthButton != null) {
                prevMonthButton.setOnAction(e -> {
                    if (calendarService != null) {
                        currentMonth = currentMonth.minusMonths(1); // Move to previous month
                        clearSelectionIfNeeded(); // Clear selection if it no longer belongs to this month
                        updateCalendarView(); // Rebuild the calendar grid
                        updateUpcomingEvents(); // Keep upcoming panel in sync
                    }
                });
            }
        } catch (Exception e) {
            System.err.println("Error setting up prevMonthButton: " + e.getMessage());
            e.printStackTrace();
        }
        
        try {
            if (nextMonthButton != null) {
                nextMonthButton.setOnAction(e -> {
                    if (calendarService != null) {
                        currentMonth = currentMonth.plusMonths(1); // Move to next month
                        clearSelectionIfNeeded(); // Clear selection if it no longer belongs to this month
                        updateCalendarView(); // Rebuild the calendar grid
                        updateUpcomingEvents(); // Keep upcoming panel in sync
                    }
                });
            }
        } catch (Exception e) {
            System.err.println("Error setting up nextMonthButton: " + e.getMessage());
            e.printStackTrace();
        }
        
        try {
            if (sidebarCreateEventButton != null) {
                sidebarCreateEventButton.setOnAction(e -> {
                    if (selectedDate != null) {
                        openEventFormWithDate(selectedDate); // Pre-fill the form with the selected date
                    } else {
                        showAlert(Alert.AlertType.WARNING, "No Date Selected", "Please select a date first",
                            "Click on a date in the calendar to select it, then click 'Add Event'.");
                    }
                });
            }
        } catch (Exception e) {
            System.err.println("Error setting up sidebarCreateEventButton: " + e.getMessage());
            e.printStackTrace();
        }
        
        try {
            if (dateSearchButton != null) dateSearchButton.setOnAction(e -> openDateSearchDialog());
            if (rangeSearchButton != null) rangeSearchButton.setOnAction(e -> openRangeSearchDialog());
            if (searchButton != null) searchButton.setOnAction(e -> openSearchDialog());
            if (statisticsButton != null) statisticsButton.setOnAction(e -> showAnalytics());
            if (logoutButton != null) logoutButton.setOnAction(e -> handleLogout());
        } catch (Exception e) {
            System.err.println("Error setting up other buttons: " + e.getMessage());
            e.printStackTrace();
        }

        setupMonthNavigationShortcuts(); // Enable LEFT/RIGHT arrow month switching
    }

    private void setupMonthNavigationShortcuts() {
        if (calendarGrid == null) return;

        if (monthNavigationKeyHandler == null) {
            monthNavigationKeyHandler = event -> {
                if (calendarService == null) return;
                if (event.isAltDown() || event.isControlDown() || event.isMetaDown()) return;
                if (event.getTarget() instanceof TextInputControl) return; // Don't hijack cursor movement while typing

                if (event.getCode() == KeyCode.LEFT) {
                    currentMonth = currentMonth.minusMonths(1);
                    clearSelectionIfNeeded();
                    updateCalendarView();
                    updateUpcomingEvents();
                    event.consume();
                } else if (event.getCode() == KeyCode.RIGHT) {
                    currentMonth = currentMonth.plusMonths(1);
                    clearSelectionIfNeeded();
                    updateCalendarView();
                    updateUpcomingEvents();
                    event.consume();
                }
            };
        }

        calendarGrid.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null) {
                oldScene.removeEventFilter(KeyEvent.KEY_PRESSED, monthNavigationKeyHandler);
            }
            if (newScene != null) {
                newScene.addEventFilter(KeyEvent.KEY_PRESSED, monthNavigationKeyHandler);
            }
        });
    }

    private void clearSelectionIfNeeded() {
        if (selectedDate != null && (selectedDate.getMonthValue() != currentMonth.getMonthValue() ||
            selectedDate.getYear() != currentMonth.getYear())) {
            selectedDate = null; // Selected date is outside the newly displayed month
            selectedDayBox = null; // Drop the reference to the previously selected cell
        }
    }

    private void updateCalendarView() {
        if (calendarService == null || monthYearLabel == null || calendarGrid == null) return;
        
        monthYearLabel.setText(currentMonth.getMonth().toString().toUpperCase() + " " + currentMonth.getYear()); // Header text
        calendarGrid.getChildren().clear(); // Clear previous month cells
        calendarGrid.getColumnConstraints().clear(); // Reset sizing rules before rebuilding
        
        // Set column constraints to allow responsive layout
        for (int i = 0; i < 7; i++) {
            ColumnConstraints colConstraints = new ColumnConstraints();
            colConstraints.setHgrow(javafx.scene.layout.Priority.ALWAYS); // Each day column expands evenly
            colConstraints.setPercentWidth(100.0 / 7.0); // 7 equal-width columns
            colConstraints.setMinWidth(80); // Prevent columns from becoming too small
            calendarGrid.getColumnConstraints().add(colConstraints);
        }
        
        String[] dayNames = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
        for (int i = 0; i < 7; i++) {
            Label header = new Label(dayNames[i]);
            header.getStyleClass().add("calendar-header-day");
            if (i == 0 || i == 6) header.getStyleClass().add("weekend-header"); // Only header text for Sun/Sat is red
            calendarGrid.add(header, i, 0);
        }
        
        LocalDate firstDay = currentMonth.withDayOfMonth(1);
        int startOffset = firstDay.getDayOfWeek().getValue() % 7; // Map Monday=1..Sunday=7 into Sunday=0..Saturday=6
        int daysInMonth = firstDay.lengthOfMonth(); // How many day cells to render
        int row = 1, col = startOffset; // Row 0 reserved for weekday headers
        
        for (int day = 1; day <= daysInMonth; day++) {
            LocalDate date = LocalDate.of(currentMonth.getYear(), currentMonth.getMonthValue(), day);
            List<Event> dayEvents = calendarService.searchByDate(date); // Load events for this day (to decorate cell)
            boolean hasEvents = !dayEvents.isEmpty(); // Used for styling + click behavior
            boolean isToday = date.equals(LocalDate.now()); // Used to highlight today's date
            
            VBox dayBox = new VBox();
            dayBox.getStyleClass().add("calendar-day");
            Label dayLabel = new Label(String.valueOf(day));
            dayLabel.getStyleClass().add("calendar-day-label");
            
            if (hasEvents) {
                dayBox.getStyleClass().add("has-events");
                dayLabel.getStyleClass().add("has-events");
            }
            
            if (isToday) {
                dayBox.getStyleClass().add("today");
            }
            
            dayBox.getChildren().add(dayLabel);
            dayBox.setMinSize(80, 70);
            dayBox.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            
            if (selectedDate != null && date.equals(selectedDate) && !hasEvents) {
                dayBox.getStyleClass().add("selected");
                dayLabel.getStyleClass().add("selected");
                selectedDayBox = dayBox; // Track selected cell so we can remove style later
            }
            
            final LocalDate clickDate = date;
            dayBox.setOnMouseClicked(e -> selectDate(clickDate, dayBox)); // Single-click selects date or opens events dialog
            GridPane.setHgrow(dayBox, javafx.scene.layout.Priority.ALWAYS);
            GridPane.setVgrow(dayBox, javafx.scene.layout.Priority.ALWAYS);
            calendarGrid.add(dayBox, col, row);
            //Backend implementation of searchByDate(LocalDate date)
            col++;
            if (col > 6) {
                col = 0;
                row++;
            }
        }
        
        if (selectedDate != null && selectedDate.getMonthValue() == currentMonth.getMonthValue() &&
            selectedDate.getYear() == currentMonth.getYear()) {
            updateEventList(selectedDate); // Keep cached list aligned with current selection
        } else {
            updateEventList(currentMonth.withDayOfMonth(1)); // Default cache to first day of the month
        }
    }

    private void selectDate(LocalDate date, VBox dayBox) {
        if (calendarService == null) return;
        List<Event> dateEvents = calendarService.searchByDate(date);
        boolean hasEvents = !dateEvents.isEmpty(); // If there are events, we show the list dialog instead of selecting
        
        if (hasEvents) {
            selectedDate = date; // Treat this date as selected for downstream actions
            showEventsForDateDialog(date, dateEvents); // Show events with Edit/Delete actions
            return;
        }
        
        if (selectedDayBox != null && selectedDate != null) {
            selectedDayBox.getStyleClass().remove("selected");
            if (selectedDayBox.getChildren().size() > 0) {
                Label prevLabel = (Label) selectedDayBox.getChildren().get(0);
                prevLabel.getStyleClass().remove("selected");
            }
        }
        
        selectedDate = date;
        selectedDayBox = dayBox; // Remember selected node for style cleanup
        
        dayBox.getStyleClass().add("selected");
        if (dayBox.getChildren().size() > 0) {
            Label label = (Label) dayBox.getChildren().get(0);
            label.getStyleClass().add("selected");
        }
        
        updateEventList(date); // Refresh cached list for the selected date
    }
    
    private void setupEventListContextMenu() {
        // eventListView removed from UI, so context menu setup is no longer needed
    }
    
    private void handleDeleteEvent(Event event) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Delete Event");
        confirm.setHeaderText("Confirm Deletion");
        confirm.setContentText("Are you sure you want to delete the event:\n\"" + event.getTitle() + "\"?");
        
        confirm.showAndWait().ifPresent(buttonType -> {
            if (buttonType == ButtonType.OK && calendarService.deleteEvent(event.getEventId())) {
                showAlert(Alert.AlertType.INFORMATION, "Success", "Event Deleted", "The event has been deleted successfully.");
                updateCalendarView();
                updateUpcomingEvents();
                if (selectedDate != null) updateEventList(selectedDate);
            }
        });
    }
    
    private void updateEventList(LocalDate date) {
        if (calendarService == null) return;
        currentDateEvents = calendarService.searchByDate(date); // Cache events for context menus / future UI hooks
        // eventListView removed from UI, but keep currentDateEvents for context menu if needed
    }
    
    private void openEventFormWithDate(LocalDate date) {
        openEventForm(null, date != null ? date : (selectedDate != null ? selectedDate : LocalDate.now())); // Choose best preselected date
    }

    private void startReminderTimer() {
        if (reminderTimeline != null) {
            reminderTimeline.stop(); // Avoid multiple timers running concurrently
        }
        
        reminderTimeline = new Timeline(new KeyFrame(Duration.seconds(10), e -> checkAndShowReminders())); // Poll reminders every 10s
        reminderTimeline.setCycleCount(Timeline.INDEFINITE); // Run continuously while on main screen
        reminderTimeline.play(); // Start polling
        
        checkAndShowReminders(); // Also run immediately once on startup
    }
    
    private void checkAndShowReminders() {
        if (calendarService == null) return;
        
        List<Event> dueReminders = calendarService.checkIndividualReminders(); // Events whose reminder time is due
        
        for (Event event : dueReminders) {
            if (!shownReminders.contains(event.getEventId())) {
                shownReminders.add(event.getEventId()); // Mark as shown so we don't spam popups
                javafx.application.Platform.runLater(() -> {
                    showReminderPopup(event); // UI popup must run on FX Application Thread
                    updateNotifications(); // Refresh sidebar notifications after showing
                });
            }
        }
        
        LocalDateTime now = LocalDateTime.now();
        shownReminders.removeIf(eventId -> {
            Event e = calendarService.getEventById(eventId);
            return e == null || e.getStartDateTime().isBefore(now); // Drop reminders for deleted/past events
        });
        
        javafx.application.Platform.runLater(() -> updateNotifications()); // Keep sidebar in sync
    }
    
    private void showReminderPopup(Event event) {
        AdditionalFields fields = calendarService.getAdditionalFields(event.getEventId());
        
        StringBuilder content = new StringBuilder();
        content.append("Event: ").append(event.getTitle()).append("\n\n");
        content.append("Time: ").append(event.getStartDateTime().toLocalDate())
            .append(" ").append(event.getStartDateTime().toLocalTime())
            .append(" - ").append(event.getEndDateTime().toLocalTime()).append("\n\n");
        
        if (fields != null && fields.getLocation() != null && !fields.getLocation().isEmpty()) {
            content.append("Location: ").append(fields.getLocation()).append("\n\n");
        }
        
        if (event.getDescription() != null && !event.getDescription().isEmpty()) {
            content.append("Description: ").append(event.getDescription()).append("\n");
        }
        
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Event Reminder");
        alert.setHeaderText("Reminder: " + event.getTitle());
        alert.setContentText(content.toString());
        alert.setResizable(true);
        alert.getDialogPane().setPrefWidth(500);
        alert.showAndWait();
    }

    private void openEventForm(Event event) {
        openEventForm(event, null);
    }
    
    private void openEventForm(Event event, LocalDate preSelectedDate) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/fop/calendar/eventform.fxml"));
            Parent root = loader.load();
            EventFormController controller = loader.getController();
            controller.setCalendarService(calendarService); // Allow form to save/update events
            controller.setMainController(this); // Let form trigger refresh after save
            if (preSelectedDate != null) controller.setSelectedDate(preSelectedDate); // Pre-fill date chooser
            controller.setEvent(event); // Null=create, non-null=edit existing event
            
            Stage stage = new Stage();
            stage.setTitle(event == null ? "Create Event" : "Edit Event");
            stage.setScene(new Scene(root, 600, 650));
            stage.show();
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Error", "Failed to open event form", "An error occurred: " + e.getMessage());
        }
    }
// data search dialog methods
    private void openDateSearchDialog() {
        if (calendarService == null) return;
        Dialog<LocalDate> dialog = new Dialog<>();
        dialog.setTitle("Search Events by Date");
        dialog.setHeaderText("Select a date to view events");
        
        HBox dateContainer = new HBox(15);
        dateContainer.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        
        TextField dateField = new TextField();
        dateField.setPromptText("MM/DD/YYYY");
        dateField.setPrefWidth(200);
        dateField.getStyleClass().add("dialog-date-field");
        
        DatePicker hiddenDatePicker = new DatePicker();
        hiddenDatePicker.setValue(LocalDate.now());
        hiddenDatePicker.setVisible(false); // Keep DatePicker off-screen (we only want its popup)
        hiddenDatePicker.setManaged(false); // Don't let layout reserve space for it
        hiddenDatePicker.getStyleClass().add("dialog-date-picker");
        hiddenDatePicker.valueProperty().addListener((obs, oldDate, newDate) -> {
            if (newDate != null) {
                dateField.setText(newDate.format(java.time.format.DateTimeFormatter.ofPattern("M/d/yyyy")));
            }
        });
        
        Button calendarButton = new Button();
        calendarButton.setGraphic(createCalendarIcon());
        calendarButton.getStyleClass().add("dialog-calendar-button");
        calendarButton.setTooltip(new Tooltip("Open calendar picker"));
        calendarButton.setOnAction(e -> {
            // Add the hidden date picker to the dialog pane so it can show its popup
            if (hiddenDatePicker.getParent() == null) {
                dialog.getDialogPane().getChildren().add(hiddenDatePicker); // Attach once so popup has a scene
            }
            hiddenDatePicker.show(); // Open the calendar popup
        });
        
        dateContainer.getChildren().addAll(dateField, calendarButton);
        
        dialog.getDialogPane().setContent(dateContainer);
        ButtonType searchButtonType = new ButtonType("Search", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(searchButtonType, ButtonType.CANCEL);
        
        dialog.getDialogPane().setStyle("-fx-background-color: #000000;");
        dialog.getDialogPane().getStylesheets().add(getClass().getResource("/com/fop/calendar/styles.css").toExternalForm());
        dialog.getDialogPane().getStyleClass().add("dialog-yellow-black");
        
        dialog.setResultConverter(buttonType -> {
            if (buttonType == searchButtonType) {
                try {
                    String dateText = dateField.getText();
                    if (dateText.isEmpty()) {
                        dateText = LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("M/d/yyyy"));
                    }
                    return LocalDate.parse(dateText, java.time.format.DateTimeFormatter.ofPattern("M/d/yyyy")); // Convert text to LocalDate
                } catch (Exception e) {
                    showAlert(Alert.AlertType.ERROR, "Invalid Date", "Please enter a valid date (MM/DD/YYYY)", "");
                    return null;
                }
            }
            return null;
        });
        dialog.showAndWait().ifPresent(this::showDateSearchResults);
    }
    
    private void showDateSearchResults(LocalDate date) {
        List<Event> events = calendarService.searchByDate(date);// executes the data search
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Events on " + date.toString());
        alert.setHeaderText("Found " + events.size() + " event(s) on " + date.toString());
        
        Label contentLabel = new Label();
        contentLabel.setStyle("-fx-text-fill: #FFC107; -fx-font-size: 12pt;");
        contentLabel.setWrapText(true);
        
        if (events.isEmpty()) {
            contentLabel.setText("No events found for this date.");
        } else {
            StringBuilder content = new StringBuilder();
            for (Event event : events) {
                content.append("• ").append(event.getTitle()).append(" - ")
                    .append(event.getStartDateTime().toLocalTime()).append(" to ")
                    .append(event.getEndDateTime().toLocalTime());
                if (event.getDescription() != null && !event.getDescription().isEmpty()) {
                    content.append("\n  ").append(event.getDescription());
                }
                content.append("\n\n");
            }
            contentLabel.setText(content.toString());
        }
        
        ScrollPane scrollPane = new ScrollPane(contentLabel);
        scrollPane.setFitToWidth(true);
        scrollPane.setPrefViewportHeight(300);
        scrollPane.setPrefViewportWidth(450);
        scrollPane.setStyle("-fx-background-color: #000000;");
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        
        alert.getDialogPane().setContent(scrollPane);
        alert.getDialogPane().setStyle("-fx-background-color: #000000;");
        alert.getDialogPane().getStylesheets().add(getClass().getResource("/com/fop/calendar/styles.css").toExternalForm());
        alert.getDialogPane().getStyleClass().add("dialog-yellow-black");
        alert.setResizable(true);
        alert.getDialogPane().setPrefWidth(500);
        alert.showAndWait();
    }

    private void openRangeSearchDialog() {
        if (calendarService == null) return;
        Dialog<javafx.util.Pair<LocalDate, LocalDate>> dialog = new Dialog<>();
        dialog.setTitle("Search Events by Date Range");
        dialog.setHeaderText("Select a date range to view events");
        
        VBox content = new VBox(15);
        
        Label startLabel = new Label("Start Date:");
        startLabel.setStyle("-fx-text-fill: #FFC107; -fx-font-size: 12pt;");
        HBox startDateContainer = new HBox(15);
        startDateContainer.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        TextField startDateField = new TextField();
        startDateField.setPromptText("MM/DD/YYYY");
        startDateField.setPrefWidth(200);
        startDateField.getStyleClass().add("dialog-date-field");
        DatePicker hiddenStartDatePicker = new DatePicker();
        hiddenStartDatePicker.setValue(LocalDate.now());
        hiddenStartDatePicker.setVisible(false); // Hidden (popup only)
        hiddenStartDatePicker.setManaged(false); // No layout space
        hiddenStartDatePicker.getStyleClass().add("dialog-date-picker");
        hiddenStartDatePicker.valueProperty().addListener((obs, oldDate, newDate) -> {
            if (newDate != null) {
                startDateField.setText(newDate.format(java.time.format.DateTimeFormatter.ofPattern("M/d/yyyy")));
            }
        });
        
        Button startCalendarButton = new Button();
        startCalendarButton.setGraphic(createCalendarIcon());
        startCalendarButton.getStyleClass().add("dialog-calendar-button");
        startCalendarButton.setTooltip(new Tooltip("Open calendar picker"));
        startCalendarButton.setOnAction(e -> {
            if (hiddenStartDatePicker.getParent() == null) {
                dialog.getDialogPane().getChildren().add(hiddenStartDatePicker); // Attach once so popup can show
            }
            hiddenStartDatePicker.show();
        });
        startDateContainer.getChildren().addAll(startDateField, startCalendarButton);
        
        Label endLabel = new Label("End Date:");
        endLabel.setStyle("-fx-text-fill: #FFC107; -fx-font-size: 12pt;");
        HBox endDateContainer = new HBox(15);
        endDateContainer.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        TextField endDateField = new TextField();
        endDateField.setPromptText("MM/DD/YYYY");
        endDateField.setPrefWidth(200);
        endDateField.getStyleClass().add("dialog-date-field");
        DatePicker hiddenEndDatePicker = new DatePicker();
        hiddenEndDatePicker.setValue(LocalDate.now().plusDays(7));
        hiddenEndDatePicker.setVisible(false); // Hidden (popup only)
        hiddenEndDatePicker.setManaged(false); // No layout space
        hiddenEndDatePicker.getStyleClass().add("dialog-date-picker");
        hiddenEndDatePicker.valueProperty().addListener((obs, oldDate, newDate) -> {
            if (newDate != null) {
                endDateField.setText(newDate.format(java.time.format.DateTimeFormatter.ofPattern("M/d/yyyy")));
            }
        });
        
        Button endCalendarButton = new Button();
        endCalendarButton.setGraphic(createCalendarIcon());
        endCalendarButton.getStyleClass().add("dialog-calendar-button");
        endCalendarButton.setTooltip(new Tooltip("Open calendar picker"));
        endCalendarButton.setOnAction(e -> {
            if (hiddenEndDatePicker.getParent() == null) {
                dialog.getDialogPane().getChildren().add(hiddenEndDatePicker); // Attach once so popup can show
            }
            hiddenEndDatePicker.show();
        });
        endDateContainer.getChildren().addAll(endDateField, endCalendarButton);
        
        content.getChildren().addAll(startLabel, startDateContainer, endLabel, endDateContainer);
        dialog.getDialogPane().setContent(content);
        ButtonType searchButtonType = new ButtonType("Search", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(searchButtonType, ButtonType.CANCEL);
        
        dialog.getDialogPane().setStyle("-fx-background-color: #000000;");
        dialog.getDialogPane().getStylesheets().add(getClass().getResource("/com/fop/calendar/styles.css").toExternalForm());
        dialog.getDialogPane().getStyleClass().add("dialog-yellow-black");
        
        dialog.setResultConverter(buttonType -> {
            if (buttonType == searchButtonType) {
                try {
                    String startText = startDateField.getText();
                    String endText = endDateField.getText();
                    if (startText.isEmpty()) startText = LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("M/d/yyyy"));
                    if (endText.isEmpty()) endText = LocalDate.now().plusDays(7).format(java.time.format.DateTimeFormatter.ofPattern("M/d/yyyy"));
                    
                    LocalDate startDate = LocalDate.parse(startText, java.time.format.DateTimeFormatter.ofPattern("M/d/yyyy"));
                    LocalDate endDate = LocalDate.parse(endText, java.time.format.DateTimeFormatter.ofPattern("M/d/yyyy"));
                    
                    if (!startDate.isAfter(endDate)) {
                        return new javafx.util.Pair<>(startDate, endDate); // Valid range: start <= end
                    } else {
                        showAlert(Alert.AlertType.ERROR, "Invalid Date Range", "Please select a valid date range.",
                            "Start date must be before or equal to end date.");
                        return null;
                    }
                } catch (Exception e) {
                    showAlert(Alert.AlertType.ERROR, "Invalid Date", "Please enter valid dates (MM/DD/YYYY)", "");
                    return null;
                }
            }
            return null;
        });
        dialog.showAndWait().ifPresent(pair -> showRangeSearchResults(pair.getKey(), pair.getValue()));
    }
    
    private void showRangeSearchResults(LocalDate startDate, LocalDate endDate) {
        List<Event> events = calendarService.searchByDateRange(startDate, endDate);
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Events from " + startDate + " to " + endDate);
        alert.setHeaderText("Found " + events.size() + " event(s) from " + startDate + " to " + endDate);
        
        Label contentLabel = new Label();
        contentLabel.setStyle("-fx-text-fill: #FFC107; -fx-font-size: 12pt;");
        contentLabel.setWrapText(true);
        
        if (events.isEmpty()) {
            contentLabel.setText("No events found in this date range.");
        } else {
            StringBuilder content = new StringBuilder();
            for (Event event : events) {
                content.append("• ").append(event.getTitle()).append(" - ")
                    .append(event.getStartDateTime().toLocalDate()).append(" ")
                    .append(event.getStartDateTime().toLocalTime()).append(" to ")
                    .append(event.getEndDateTime().toLocalTime());
                if (event.getDescription() != null && !event.getDescription().isEmpty()) {
                    content.append("\n  ").append(event.getDescription());
                }
                content.append("\n\n");
            }
            contentLabel.setText(content.toString());
        }
        
        ScrollPane scrollPane = new ScrollPane(contentLabel);
        scrollPane.setFitToWidth(true);
        scrollPane.setPrefViewportHeight(300);
        scrollPane.setPrefViewportWidth(550);
        scrollPane.setStyle("-fx-background-color: #000000;");
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        
        alert.getDialogPane().setContent(scrollPane);
        alert.getDialogPane().setStyle("-fx-background-color: #000000;");
        alert.getDialogPane().getStylesheets().add(getClass().getResource("/com/fop/calendar/styles.css").toExternalForm());
        alert.getDialogPane().getStyleClass().add("dialog-yellow-black");
        alert.setResizable(true);
        alert.getDialogPane().setPrefWidth(600);
        alert.showAndWait();
    }

    private void openSearchDialog() {
        if (calendarService == null) return;
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Advanced Search Events");
        dialog.setHeaderText("Search by Title");
        
        VBox dialogContent = new VBox(10);
        Label headerLabel = new Label("Enter keyword to search:");
        headerLabel.getStyleClass().add("dialog-header-label");
        
        TextField keywordField = new TextField();
        keywordField.setPromptText("Enter event title keyword...");
        keywordField.setPrefWidth(300);
        keywordField.getStyleClass().add("dialog-date-field");
        
        dialogContent.getChildren().addAll(headerLabel, keywordField);
        dialog.getDialogPane().setContent(dialogContent);
        
        ButtonType searchButtonType = new ButtonType("Search", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(searchButtonType, ButtonType.CANCEL);
        
        dialog.getDialogPane().setStyle("-fx-background-color: #000000;");
        dialog.getDialogPane().getStylesheets().add(getClass().getResource("/com/fop/calendar/styles.css").toExternalForm());
        dialog.getDialogPane().getStyleClass().add("dialog-yellow-black");
        
        dialog.setResultConverter(buttonType -> {
            if (buttonType == searchButtonType) {
                String keyword = keywordField.getText().trim();
                if (keyword.isEmpty()) {
                    showAlert(Alert.AlertType.WARNING, "Empty Keyword", "Please enter a keyword to search.", "");
                    return null;
                }
                return keyword; // Return the keyword for the caller to search
            }
            return null;
        });
        
        dialog.showAndWait().ifPresent(keyword -> showSearchResults(calendarService.searchByTitle(keyword)));
    }

    private void showSearchResults(List<Event> results) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Advanced Search Results");
        alert.setHeaderText("Found " + results.size() + " event(s)");
        
        Label contentLabel = new Label();
        contentLabel.setStyle("-fx-text-fill: #FFC107; -fx-font-size: 12pt;");
        contentLabel.setWrapText(true);
        
        StringBuilder content = new StringBuilder();
        if (results.isEmpty()) {
            content.append("No events found matching your search.");
        } else {
            for (Event event : results) {
                content.append("• ").append(event.getTitle())
                    .append(" - ").append(event.getStartDateTime().toLocalDate()).append(" ")
                    .append(event.getStartDateTime().toLocalTime()).append(" to ")
                    .append(event.getEndDateTime().toLocalTime());
                if (event.getDescription() != null && !event.getDescription().isEmpty()) {
                    content.append("\n  ").append(event.getDescription());
                }
                content.append("\n\n");
            }
        }
        contentLabel.setText(content.toString());
        
        ScrollPane scrollPane = new ScrollPane(contentLabel);
        scrollPane.setFitToWidth(true);
        scrollPane.setPrefViewportHeight(300);
        scrollPane.setPrefViewportWidth(550);
        scrollPane.setStyle("-fx-background-color: #000000;");
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        
        alert.getDialogPane().setContent(scrollPane);
        alert.getDialogPane().setStyle("-fx-background-color: #000000;");
        alert.getDialogPane().getStylesheets().add(getClass().getResource("/com/fop/calendar/styles.css").toExternalForm());
        alert.getDialogPane().getStyleClass().add("dialog-yellow-black");
        alert.setResizable(true);
        alert.getDialogPane().setPrefWidth(600);
        alert.showAndWait();
    }

    private void showAnalytics() {
        if (calendarService == null) return;
        
        Stage analyticsStage = new Stage();
        analyticsStage.setTitle("Calendar Analytics Dashboard");
        analyticsStage.initModality(Modality.APPLICATION_MODAL);
        
        VBox root = new VBox(20);
        root.setPadding(new Insets(30));
        root.setStyle("-fx-background-color: #000000;");
        
        // Title
        Label titleLabel = new Label("Calendar Analytics Dashboard");
        titleLabel.setStyle("-fx-text-fill: #FFC107; -fx-font-size: 24pt; -fx-font-weight: bold;");
        root.getChildren().add(titleLabel);
        
        // Event count cards
        VBox cardsContainer = new VBox(15);
        cardsContainer.setAlignment(Pos.CENTER);
        
        // Total Events Card (centered, red glowing border)
        StackPane totalEventsCard = createStatCard("Total Events", String.valueOf(calendarService.getTotalEvents()), "#FF4444"); // Top-level count
        cardsContainer.getChildren().add(totalEventsCard);
        
        // Upcoming and Past Events Cards (side by side)
        HBox bottomCards = new HBox(15);
        bottomCards.setAlignment(Pos.CENTER);
        StackPane upcomingCard = createStatCard("Upcoming Events", String.valueOf(calendarService.getUpcomingEventsCount()), "#FFC107"); // Future events
        StackPane pastCard = createStatCard("Past Events", String.valueOf(calendarService.getPastEventsCount()), "#FFC107"); // Already ended
        bottomCards.getChildren().addAll(upcomingCard, pastCard);
        cardsContainer.getChildren().add(bottomCards);
        
        root.getChildren().add(cardsContainer);
        
        // Separator line
        Region separator = new Region();
        separator.setPrefHeight(2);
        separator.setStyle("-fx-background-color: #FFFFFF;");
        separator.setMaxWidth(Double.MAX_VALUE);
        root.getChildren().add(separator);
        
        // Category Breakdown
        Label categoryLabel = new Label("Category Breakdown:");
        categoryLabel.setStyle("-fx-text-fill: #FFFFFF; -fx-font-size: 14pt; -fx-font-weight: bold;");
        root.getChildren().add(categoryLabel);
        
        VBox categoryContainer = new VBox(10);
        categoryContainer.setPadding(new Insets(10));
        categoryContainer.setStyle("-fx-background-color: #000000; -fx-background-radius: 5; -fx-min-height: 150;");
        
        Map<String, Long> categoryBreakdown = calendarService.getCategoryBreakdown();
        if (categoryBreakdown.isEmpty()) {
            Label noCategories = new Label("No categories assigned");
            noCategories.setStyle("-fx-text-fill: #FFFFFF; -fx-font-size: 12pt;");
            categoryContainer.getChildren().add(noCategories);
        } else {
            for (Map.Entry<String, Long> entry : categoryBreakdown.entrySet()) {
                Label categoryItem = new Label(entry.getKey() + ": " + entry.getValue() + " event(s)");
                categoryItem.setStyle("-fx-text-fill: #FFFFFF; -fx-font-size: 12pt;");
                categoryContainer.getChildren().add(categoryItem);
            }
        }
        root.getChildren().add(categoryContainer);
        
        // Close Button
        HBox buttonContainer = new HBox();
        buttonContainer.setAlignment(Pos.BOTTOM_RIGHT);
        Button closeButton = new Button("Close");
        closeButton.setStyle("-fx-background-color: #FFC107; -fx-text-fill: #000000; -fx-font-size: 12pt; -fx-font-weight: bold; -fx-padding: 10 30; -fx-background-radius: 5;");
        closeButton.setOnAction(e -> analyticsStage.close());
        buttonContainer.getChildren().add(closeButton);
        root.getChildren().add(buttonContainer);
        
        Scene scene = new Scene(root, 600, 500);
        analyticsStage.setScene(scene);
        analyticsStage.show();
    }
    
    private javafx.scene.Node createCalendarIcon() {
        StackPane iconPane = new StackPane();
        iconPane.setPrefSize(24, 24);
        
        // Calendar base (rectangle) - transparent fill, black border
        Rectangle base = new Rectangle(20, 18);
        base.setFill(Color.TRANSPARENT);
        base.setStroke(Color.BLACK);
        base.setStrokeWidth(2);
        
        // Calendar top (binding) - black fill
        Rectangle binding = new Rectangle(20, 4);
        binding.setFill(Color.BLACK);
        binding.setTranslateY(-7);
        
        // Calendar lines (days) - black
        Line line1 = new Line(-6, -2, -6, 6);
        line1.setStroke(Color.BLACK);
        line1.setStrokeWidth(1.5);
        
        Line line2 = new Line(0, -2, 0, 6);
        line2.setStroke(Color.BLACK);
        line2.setStrokeWidth(1.5);
        
        Line line3 = new Line(6, -2, 6, 6);
        line3.setStroke(Color.BLACK);
        line3.setStrokeWidth(1.5);
        
        // Horizontal lines - black
        Line hLine1 = new Line(-8, 1, 8, 1);
        hLine1.setStroke(Color.BLACK);
        hLine1.setStrokeWidth(1.5);
        
        Line hLine2 = new Line(-8, 5, 8, 5);
        hLine2.setStroke(Color.BLACK);
        hLine2.setStrokeWidth(1.5);
        
        iconPane.getChildren().addAll(base, binding, line1, line2, line3, hLine1, hLine2);
        return iconPane;
    }
    
    private StackPane createStatCard(String label, String value, String borderColor) {
        VBox cardContent = new VBox(10);
        cardContent.setAlignment(Pos.CENTER);
        cardContent.setPadding(new Insets(20));
        cardContent.setStyle("-fx-background-color: #000000; -fx-background-radius: 8;");
        
        Label labelText = new Label(label);
        labelText.setStyle("-fx-text-fill: #FFFFFF; -fx-font-size: 14pt; -fx-font-weight: normal;");
        
        Label valueText = new Label(value);
        valueText.setStyle("-fx-text-fill: #FFFFFF; -fx-font-size: 48pt; -fx-font-weight: bold; -fx-font-family: 'Arial', 'Helvetica', sans-serif;");
        
        cardContent.getChildren().addAll(labelText, valueText);
        
        StackPane card = new StackPane(cardContent);
        card.setStyle(String.format(
            "-fx-background-color: transparent; -fx-border-color: %s; -fx-border-width: 3; -fx-border-radius: 8;",
            borderColor
        ));
        
        // Add glowing effect
        Glow glow = new Glow(0.8);
        DropShadow shadow = new DropShadow();
        shadow.setColor(Color.web(borderColor));
        shadow.setRadius(15);
        shadow.setSpread(0.5);
        glow.setInput(shadow);
        card.setEffect(glow);
        
        // Make Total Events card wider
        if (label.equals("Total Events")) {
            card.setPrefWidth(300);
            card.setPrefHeight(140);
        } else {
            card.setPrefWidth(220);
            card.setPrefHeight(140);
        }
        
        return card;
    }

    private void handleLogout() {
        if (reminderTimeline != null) {
            reminderTimeline.stop(); // Stop reminder polling when leaving the screen
        }
        shownReminders.clear(); // Clear reminder state so next login starts clean

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Logout");
        confirm.setHeaderText("Confirm Logout");
        confirm.setContentText("Are you sure you want to logout? Your events are saved automatically.");
        
        confirm.showAndWait().ifPresent(buttonType -> {
            if (buttonType == ButtonType.OK) {
                if (userManager != null) userManager.logout();
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/fop/calendar/login.fxml"));
                    Stage stage = (Stage) logoutButton.getScene().getWindow();
                    stage.setScene(new Scene(loader.load(), 400, 350));
                    stage.setTitle("Login");
                } catch (Exception e) { }
            }
        });
    }

    public void refreshCalendar() {
        updateCalendarView();
        updateUpcomingEvents();
        updateNotifications();
    }
    
    private void updateNotifications() {
        if (notificationsContainer == null || calendarService == null) return;
        
        notificationsContainer.getChildren().clear();
        
        List<Event> dueReminders = calendarService.checkIndividualReminders(); // Reminders that should trigger "now"
        List<Event> upcomingSoon = calendarService.getUpcomingEvents(24); // Events in next 24 hours
        
        if (dueReminders.isEmpty() && upcomingSoon.isEmpty()) {
            Label noNotificationsLabel = new Label("No notifications");
            noNotificationsLabel.getStyleClass().add("notification-item");
            noNotificationsLabel.setStyle("-fx-text-fill: #A0A0A0; -fx-font-size: 10pt;");
            notificationsContainer.getChildren().add(noNotificationsLabel);
            return;
        }
        
        // Show active reminders first
        for (Event event : dueReminders) {
            HBox notificationBox = new HBox(10);
            notificationBox.getStyleClass().add("notification-item");
            notificationBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            notificationBox.setStyle("-fx-padding: 8; -fx-background-color: #FFC107; -fx-background-radius: 5;");
            
            Label iconLabel = new Label("🔔");
            iconLabel.setStyle("-fx-text-fill: #000000; -fx-font-size: 14pt;");
            
            VBox notificationInfo = new VBox(3);
            Label titleLabel = new Label(event.getTitle());
            titleLabel.setStyle("-fx-text-fill: #000000; -fx-font-size: 11pt; -fx-font-weight: bold;");
            
            String timeStr = event.getStartDateTime().toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
            Label timeLabel = new Label("Now - " + timeStr);
            timeLabel.setStyle("-fx-text-fill: #000000; -fx-font-size: 9pt;");
            
            notificationInfo.getChildren().addAll(titleLabel, timeLabel);
            notificationBox.getChildren().addAll(iconLabel, notificationInfo);
            
            // Make clickable to open event
            notificationBox.setCursor(Cursor.HAND);
            notificationBox.setOnMouseClicked(e -> {
                if (e.getClickCount() == 1) {
                    openEventForm(event); // Open event for quick viewing/editing
                }
            });
            
            notificationsContainer.getChildren().add(notificationBox);
        }
        
        // Show upcoming events soon (within 24 hours)
        for (Event event : upcomingSoon) {
            if (dueReminders.stream().anyMatch(e -> e.getEventId() == event.getEventId())) {
                continue; // Skip if already shown as reminder
            }
            
            HBox notificationBox = new HBox(10);
            notificationBox.getStyleClass().add("notification-item");
            notificationBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            notificationBox.setStyle("-fx-padding: 8; -fx-background-color: #2D2D2D; -fx-background-radius: 5;");
            
            Label iconLabel = new Label("⏰");
            iconLabel.setStyle("-fx-text-fill: #FFC107; -fx-font-size: 14pt;");
            
            VBox notificationInfo = new VBox(3);
            Label titleLabel = new Label(event.getTitle());
            titleLabel.setStyle("-fx-text-fill: #FFFFFF; -fx-font-size: 11pt; -fx-font-weight: bold;");
            
            long hoursUntil = java.time.Duration.between(LocalDateTime.now(), event.getStartDateTime()).toHours();
            String timeStr = event.getStartDateTime().toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
            String timeUntil = hoursUntil > 0 ? "In " + hoursUntil + "h (" + timeStr + ")" : "Soon (" + timeStr + ")";
            Label timeLabel = new Label(timeUntil);
            timeLabel.setStyle("-fx-text-fill: #E0E0E0; -fx-font-size: 9pt;");
            
            notificationInfo.getChildren().addAll(titleLabel, timeLabel);
            notificationBox.getChildren().addAll(iconLabel, notificationInfo);
            
            // Make clickable to open event
            notificationBox.setCursor(Cursor.HAND);
            notificationBox.setOnMouseClicked(e -> {
                if (e.getClickCount() == 1) {
                    openEventForm(event); // Open event for quick viewing/editing
                }
            });
            
            notificationsContainer.getChildren().add(notificationBox);
        }
    }
    
    private void updateUpcomingEvents() {
        if (upcomingEventsContainer == null || calendarService == null) return;
        
        upcomingEventsContainer.getChildren().clear();
        
        LocalDate today = LocalDate.now();
        LocalDate sevenDaysLater = today.plusDays(7);
        List<Event> upcomingEvents = calendarService.searchByDateRange(today, sevenDaysLater); // Pull events within the next week
        
        List<Event> futureEvents = upcomingEvents.stream()
            .filter(e -> e.getStartDateTime().isAfter(LocalDateTime.now()))
            .sorted(java.util.Comparator.comparing(Event::getStartDateTime))
            .collect(java.util.stream.Collectors.toList());
        
        if (futureEvents.isEmpty()) {
            Label noEventsLabel = new Label("No upcoming events in the next 7 days.");
            noEventsLabel.getStyleClass().add("upcoming-event-item");
            noEventsLabel.setStyle("-fx-text-fill: #A0A0A0;");
            upcomingEventsContainer.getChildren().add(noEventsLabel);
        } else {
            for (Event event : futureEvents) {
                HBox eventBox = new HBox(10);
                eventBox.getStyleClass().add("upcoming-event-item");
                eventBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                eventBox.setCursor(Cursor.HAND);
                
                // Add hover effect
                eventBox.setOnMouseEntered(e -> {
                    eventBox.setStyle("-fx-background-color: #2D2D2D; -fx-background-radius: 5; -fx-padding: 5;");
                });
                eventBox.setOnMouseExited(e -> {
                    eventBox.setStyle("-fx-background-color: transparent;");
                });
                
                // Add click handler to open event form for editing
                eventBox.setOnMouseClicked(e -> {
                    if (e.getClickCount() == 1) {
                        openEventForm(event); // Click upcoming event to edit/view
                    }
                });
                
                Label iconLabel = new Label("•");
                iconLabel.setStyle("-fx-text-fill: #FFEB3B; -fx-font-size: 16pt; -fx-font-weight: bold;");
                
                String dateStr = event.getStartDateTime().toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("MMM d"));
                String eventText = dateStr + " - " + event.getTitle();
                
                Label eventLabel = new Label(eventText);
                eventLabel.setStyle("-fx-text-fill: #E0E0E0; -fx-font-size: 11pt; -fx-font-weight: bold;");
                
                eventBox.getChildren().addAll(iconLabel, eventLabel);
                upcomingEventsContainer.getChildren().add(eventBox);
            }
        }
    }

    private void showEventsForDateDialog(LocalDate date, List<Event> events) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Events for " + date.toString());
        dialog.getDialogPane().setStyle("-fx-background-color: #000000;");
        dialog.getDialogPane().getStyleClass().add("dialog-yellow-black");
        
        try {
            dialog.getDialogPane().getStylesheets().add(getClass().getResource("/com/fop/calendar/styles.css").toExternalForm());
        } catch (Exception e) {
            // CSS file not found, continue without it
        }
        
        VBox content = new VBox(10);
        content.setSpacing(10);
        content.setStyle("-fx-padding: 15;");
        
        Label headerLabel = new Label("Events on " + date.format(java.time.format.DateTimeFormatter.ofPattern("MMMM d, yyyy")));
        headerLabel.setStyle("-fx-text-fill: #FFC107; -fx-font-size: 16pt; -fx-font-weight: bold;");
        content.getChildren().add(headerLabel);
        
        if (events.isEmpty()) {
            Label noEventsLabel = new Label("No events on this date.");
            noEventsLabel.setStyle("-fx-text-fill: #A0A0A0;");
            content.getChildren().add(noEventsLabel);
        } else {
            ScrollPane scrollPane = new ScrollPane();
            scrollPane.setFitToWidth(true);
            scrollPane.setPrefHeight(300);
            scrollPane.getStyleClass().add("dialog-scroll-pane");
            
            VBox eventsList = new VBox(8);
            eventsList.setStyle("-fx-padding: 10;");
            
            for (int i = 0; i < events.size(); i++) {
                Event event = events.get(i);
                HBox eventRow = new HBox(15);
                eventRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                eventRow.setStyle("-fx-padding: 10; -fx-background-color: #2D2D2D; -fx-background-radius: 5;");
                
                VBox eventInfo = new VBox(5);
                HBox.setHgrow(eventInfo, Priority.ALWAYS);
                
                Label eventTitle = new Label((i + 1) + ". " + event.getTitle());
                eventTitle.setStyle("-fx-text-fill: #FFFFFF; -fx-font-size: 14pt; -fx-font-weight: bold;");
                
                String timeStr = event.getStartDateTime().toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) + 
                               " - " + event.getEndDateTime().toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
                Label eventTime = new Label(timeStr);
                eventTime.setStyle("-fx-text-fill: #E0E0E0; -fx-font-size: 12pt;");
                
                if (event.getDescription() != null && !event.getDescription().isEmpty()) {
                    Label eventDesc = new Label(event.getDescription());
                    eventDesc.setStyle("-fx-text-fill: #A0A0A0; -fx-font-size: 11pt;");
                    eventDesc.setWrapText(true);
                    eventInfo.getChildren().add(eventTitle);
                    eventInfo.getChildren().add(eventTime);
                    eventInfo.getChildren().add(eventDesc);
                } else {
                    eventInfo.getChildren().add(eventTitle);
                    eventInfo.getChildren().add(eventTime);
                }
                
                HBox buttonBox = new HBox(10);
                buttonBox.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
                
                Button editButton = new Button("Edit");
                editButton.getStyleClass().add("button");
                editButton.setStyle("-fx-background-color: #FFC107; -fx-text-fill: #000000; -fx-font-weight: bold; -fx-padding: 8 15;");
                editButton.setOnAction(e -> {
                    dialog.close();
                    openEventForm(event);
                });
                
                Button deleteButton = new Button("Delete");
                deleteButton.getStyleClass().add("button");
                deleteButton.setStyle("-fx-background-color: #DC3545; -fx-text-fill: #FFFFFF; -fx-font-weight: bold; -fx-padding: 8 15;");
                deleteButton.setOnAction(e -> {
                    dialog.close();
                    handleDeleteEvent(event);
                });
                
                buttonBox.getChildren().addAll(editButton, deleteButton);
                eventRow.getChildren().addAll(eventInfo, buttonBox);
                eventsList.getChildren().add(eventRow);
            }
            
            scrollPane.setContent(eventsList);
            content.getChildren().add(scrollPane);
        }
        
        Button closeButton = new Button("Close");
        closeButton.getStyleClass().add("button");
        closeButton.setStyle("-fx-background-color: #555555; -fx-text-fill: #FFFFFF; -fx-padding: 8 20;");
        closeButton.setOnAction(e -> dialog.close());
        
        HBox buttonContainer = new HBox(10);
        buttonContainer.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        buttonContainer.setStyle("-fx-padding: 10 0 0 0;");
        buttonContainer.getChildren().add(closeButton);
        content.getChildren().add(buttonContainer);
        
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    private Optional<ButtonType> showAlert(Alert.AlertType type, String title, String header, String content) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        return alert.showAndWait();
    }
}
