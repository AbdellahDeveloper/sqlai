package com.sqlai.core.ui.components.tableview.presentation;

import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;
import com.sqlai.core.ui.components.tableview.model.QueryResult;
import javafx.scene.Node;

import java.util.List;

public interface ViewPresentationStrategy {

    String getName();

    String getIconLiteral();

    Node getViewNode();

    void updateData(QueryResult result, List<DataColumn> columns);

    default void onSelectedRowChanged(DataRow row) {
    }
}

