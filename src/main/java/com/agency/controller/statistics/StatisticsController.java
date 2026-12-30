package com.agency.controller.statistics;

import com.agency.exception.BusinessException;
import com.agency.exception.DataAccessException;
import com.agency.model.StatisticsReport;
import com.agency.service.StatisticsExportService;
import com.agency.service.StatisticsService;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

public class StatisticsController {

    private static final Logger LOGGER = Logger.getLogger(StatisticsController.class.getName());
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.FRENCH);
    private final StatisticsService statisticsService = new StatisticsService();
    private final StatisticsExportService statisticsExportService = new StatisticsExportService();
    private boolean loading;
    private boolean exporting;
    private StatisticsReport displayedReport;
    private LocalDate displayedFrom;
    private LocalDate displayedTo;

    @FXML
    private DatePicker fromDatePicker;

    @FXML
    private DatePicker toDatePicker;

    @FXML
    private Button applyButton;

    @FXML
    private Button refreshButton;

    @FXML
    private Button exportCsvButton;

    @FXML
    private Button exportPdfButton;

    @FXML
    private Label statusLabel;

    @FXML
    private Label reservationCountLabel;

    @FXML
    private Label confirmedCountLabel;

    @FXML
    private Label cancelledCountLabel;

    @FXML
    private Label reservedAmountLabel;

    @FXML
    private Label receivedAmountLabel;

    @FXML
    private BarChart<String, Number> destinationChart;

    @FXML
    private CategoryAxis destinationAxis;

    @FXML
    private NumberAxis destinationAmountAxis;

    @FXML
    private LineChart<String, Number> monthlyChart;

    @FXML
    private CategoryAxis monthAxis;

    @FXML
    private NumberAxis monthlyAmountAxis;

    @FXML
    private void initialize() {
        LocalDate today = LocalDate.now();
        fromDatePicker.setValue(today.withDayOfMonth(1));
        toDatePicker.setValue(today);
        destinationAxis.setCategories(FXCollections.observableArrayList());
        monthAxis.setCategories(FXCollections.observableArrayList());
        loadStatistics();
    }

    @FXML
    private void applyFilters() {
        loadStatistics();
    }

    @FXML
    private void refreshStatistics() {
        loadStatistics();
    }

    private void loadStatistics() {
        if (loading) {
            return;
        }
        LocalDate from = fromDatePicker.getValue();
        LocalDate to = toDatePicker.getValue();
        loading = true;
        updateBusyState();
        statusLabel.setStyle("-fx-text-fill: #53657d;");
        statusLabel.setText("Chargement des statistiques...");

        Task<StatisticsReport> task = new Task<>() {
            @Override
            protected StatisticsReport call() {
                return statisticsService.loadStatistics(from, to);
            }
        };
        task.setOnSucceeded(event -> {
            loading = false;
            displayedReport = task.getValue();
            displayedFrom = from;
            displayedTo = to;
            updateBusyState();
            display(task.getValue());
            statusLabel.setText("Période du " + from + " au " + to);
        });
        task.setOnFailed(event -> {
            loading = false;
            updateBusyState();
            Throwable failure = task.getException();
            statusLabel.setStyle("-fx-text-fill: #b42318;");
            if (failure instanceof BusinessException) {
                statusLabel.setText(failure.getMessage());
            } else if (failure instanceof DataAccessException) {
                LOGGER.log(Level.WARNING, "Erreur de lecture des statistiques.", failure);
                statusLabel.setText("Impossible de charger les statistiques. Vérifiez la base de données.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue lors du chargement des statistiques.", failure);
                statusLabel.setText("Une erreur inattendue est survenue.");
            }
        });
        Thread thread = new Thread(task, "statistics-load");
        thread.setDaemon(true);
        thread.start();
    }

    private void display(StatisticsReport report) {
        StatisticsReport.Summary summary = report.summary();
        reservationCountLabel.setText(Long.toString(summary.reservationCount()));
        confirmedCountLabel.setText(Long.toString(summary.confirmedReservationCount()));
        cancelledCountLabel.setText(Long.toString(summary.cancelledReservationCount()));
        reservedAmountLabel.setText(formatAmount(summary.reservedAmount()));
        receivedAmountLabel.setText(formatAmount(summary.receivedAmount()));

        destinationAxis.setCategories(FXCollections.observableArrayList(
                report.destinationSales().stream()
                        .map(StatisticsReport.DestinationSales::destination)
                        .toList()));
        XYChart.Series<String, Number> reservedSeries = new XYChart.Series<>();
        reservedSeries.setName("Montant réservé");
        XYChart.Series<String, Number> receivedSeries = new XYChart.Series<>();
        receivedSeries.setName("Montant encaissé");
        for (StatisticsReport.DestinationSales sales : report.destinationSales()) {
            reservedSeries.getData().add(new XYChart.Data<>(
                    sales.destination(), sales.reservedAmount().doubleValue()));
            receivedSeries.getData().add(new XYChart.Data<>(
                    sales.destination(), sales.receivedAmount().doubleValue()));
        }
        destinationChart.getData().clear();
        destinationChart.getData().add(reservedSeries);
        destinationChart.getData().add(receivedSeries);

        monthAxis.setCategories(FXCollections.observableArrayList(
                report.monthlySales().stream()
                        .map(sales -> formatMonth(sales.month()))
                        .toList()));
        XYChart.Series<String, Number> monthlyReserved = new XYChart.Series<>();
        monthlyReserved.setName("Montant réservé");
        XYChart.Series<String, Number> monthlyReceived = new XYChart.Series<>();
        monthlyReceived.setName("Montant encaissé");
        for (StatisticsReport.MonthlySales sales : report.monthlySales()) {
            String month = formatMonth(sales.month());
            monthlyReserved.getData().add(new XYChart.Data<>(month, sales.reservedAmount().doubleValue()));
            monthlyReceived.getData().add(new XYChart.Data<>(month, sales.receivedAmount().doubleValue()));
        }
        monthlyChart.getData().clear();
        monthlyChart.getData().add(monthlyReserved);
        monthlyChart.getData().add(monthlyReceived);
    }

    private String formatMonth(String month) {
        return MONTH_FORMAT.format(YearMonth.parse(month));
    }

    private String formatAmount(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(amount).replace('\u00A0', ' ').replace('\u202F', ' ') + " TND";
    }

    @FXML
    private void exportCsv() {
        export(".csv");
    }

    @FXML
    private void exportPdf() {
        export(".pdf");
    }

    private void export(String extension) {
        if (displayedReport == null || loading || exporting) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exporter les statistiques");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                extension.equals(".csv") ? "Fichier CSV" : "Document PDF", "*" + extension));
        chooser.setInitialFileName("statistiques_" + displayedFrom + "_" + displayedTo + extension);
        Window owner = applyButton.getScene() == null ? null : applyButton.getScene().getWindow();
        java.io.File selected = chooser.showSaveDialog(owner);
        if (selected == null) {
            return;
        }
        Path destination = Path.of(selected.getAbsolutePath());
        if (!destination.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(extension)) {
            destination = destination.resolveSibling(destination.getFileName() + extension);
        }
        Path target = destination;
        StatisticsReport report = displayedReport;
        LocalDate from = displayedFrom;
        LocalDate to = displayedTo;
        exporting = true;
        updateBusyState();
        statusLabel.setStyle("-fx-text-fill: #53657d;");
        statusLabel.setText("Export des statistiques en cours...");

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws IOException {
                if (extension.equals(".csv")) {
                    statisticsExportService.exportCsv(report, from, to, target);
                } else {
                    statisticsExportService.exportPdf(report, from, to, target);
                }
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            exporting = false;
            updateBusyState();
            statusLabel.setText("Export terminé : " + target.getFileName());
        });
        task.setOnFailed(event -> {
            exporting = false;
            updateBusyState();
            Throwable failure = task.getException();
            statusLabel.setStyle("-fx-text-fill: #b42318;");
            if (failure instanceof BusinessException) {
                statusLabel.setText(failure.getMessage());
            } else if (failure instanceof IOException) {
                LOGGER.log(Level.WARNING, "Erreur lors de l'export des statistiques.", failure);
                statusLabel.setText("Impossible d'écrire le fichier. Vérifiez le chemin et les permissions.");
            } else {
                LOGGER.log(Level.SEVERE, "Erreur inattendue lors de l'export des statistiques.", failure);
                statusLabel.setText("Une erreur inattendue est survenue pendant l'export.");
            }
        });
        Thread thread = new Thread(task, "statistics-export");
        thread.setDaemon(true);
        thread.start();
    }

    private void updateBusyState() {
        boolean busy = loading || exporting;
        fromDatePicker.setDisable(busy);
        toDatePicker.setDisable(busy);
        applyButton.setDisable(busy);
        refreshButton.setDisable(busy);
        exportCsvButton.setDisable(busy || displayedReport == null);
        exportPdfButton.setDisable(busy || displayedReport == null);
    }
}
