package com.sqlai.core.ui.components.tableview.presentation;

import com.sqlai.core.ui.components.tableview.model.ColumnTypeCategory;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;
import com.sqlai.core.ui.components.tableview.model.QueryResult;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;

public class ChartPresentationStrategy implements ViewPresentationStrategy {

    private final VBox container = new VBox(8);
    private final ComboBox<String> xColCombo = new ComboBox<>();
    private final ComboBox<String> yColCombo = new ComboBox<>();
    private final CategoryAxis xAxis = new CategoryAxis();
    private final NumberAxis yAxis = new NumberAxis();
    private final BarChart<String, Number> barChart = new BarChart<>(xAxis, yAxis);

    private QueryResult currentResult;
    private List<DataColumn> currentColumns;

    public ChartPresentationStrategy() {
        xAxis.setLabel("Categories");
        yAxis.setLabel("Values");
        barChart.setAnimated(false);
        barChart.setLegendVisible(false);
        VBox.setVgrow(barChart, Priority.ALWAYS);

        HBox controls = new HBox(10);
        controls.setAlignment(Pos.CENTER_LEFT);
        controls.setPadding(new Insets(6));

        Label xLabel = new Label("X Axis (Label):");
        Label yLabel = new Label("Y Axis (Metric):");

        xColCombo.setOnAction(e -> renderChart());
        yColCombo.setOnAction(e -> renderChart());

        controls.getChildren().addAll(xLabel, xColCombo, yLabel, yColCombo);
        container.getChildren().addAll(controls, barChart);
        container.setPadding(new Insets(4));
    }

    @Override
    public String getName() {
        return "Chart";
    }

    @Override
    public String getIconLiteral() {
        return "fas-chart-pie";
    }

    @Override
    public Node getViewNode() {
        return container;
    }

    @Override
    public void updateData(QueryResult result, List<DataColumn> columns) {
        this.currentResult = result;
        this.currentColumns = columns;

        xColCombo.getItems().clear();
        yColCombo.getItems().clear();

        xColCombo.getItems().add("# Row Number");

        for (DataColumn col : columns) {
            xColCombo.getItems().add(col.getName());
            if (col.getTypeCategory() == ColumnTypeCategory.NUMBER) {
                yColCombo.getItems().add(col.getName());
            }
        }

        if (xColCombo.getItems().size() > 1) {
            xColCombo.getSelectionModel().select(1);
        } else {
            xColCombo.getSelectionModel().selectFirst();
        }

        if (!yColCombo.getItems().isEmpty()) {
            yColCombo.getSelectionModel().selectFirst();
        }

        renderChart();
    }

    private void renderChart() {
        barChart.getData().clear();
        if (currentResult == null || currentResult.rows().isEmpty() || yColCombo.getValue() == null) {
            return;
        }

        String yColName = yColCombo.getValue();
        String xColName = xColCombo.getValue();

        DataColumn yCol = currentColumns.stream()
                .filter(c -> c.getName().equals(yColName))
                .findFirst()
                .orElse(null);

        if (yCol == null) {
            return;
        }

        DataColumn xCol = currentColumns.stream()
                .filter(c -> c.getName().equals(xColName))
                .findFirst()
                .orElse(null);

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        series.setName(yColName);

        int maxPoints = Math.min(50, currentResult.rows().size());
        for (int i = 0; i < maxPoints; i++) {
            DataRow row = currentResult.rows().get(i);
            String xLabel = xCol != null
                    ? String.valueOf(row.getValue(xCol.getIndex()))
                    : "#" + (i + 1);

            Object yVal = row.getValue(yCol.getIndex());
            if (yVal instanceof Number num) {
                series.getData().add(new XYChart.Data<>(xLabel, num));
            }
        }

        xAxis.setLabel(xColName != null ? xColName : "Row");
        yAxis.setLabel(yColName);
        barChart.getData().add(series);
    }
}

