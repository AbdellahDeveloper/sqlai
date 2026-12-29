package com.sqlai.harness.ui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.sqlai.harness.llm.FreePiModel;
import com.sqlai.harness.model.ModelConfig;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.ObservableSet;
import javafx.collections.transformation.FilteredList;

final class SavedModelSelection {
    private final ObservableList<ModelConfig> models = FXCollections.observableArrayList();
    private final FilteredList<ModelConfig> visible = new FilteredList<>(models);
    private final FilteredList<ModelConfig> removable = visible.filtered(model -> !FreePiModel.shared(model));
    private final Map<String, BooleanProperty> checks = new HashMap<>();
    private final ObservableSet<String> checked = FXCollections.observableSet();

    void replace(List<ModelConfig> saved) {
        var ids = saved.stream().map(ModelConfig::getId).collect(java.util.stream.Collectors.toSet());
        checks.keySet().retainAll(ids);
        checked.retainAll(ids);
        models.setAll(saved);
    }

    void search(String query) {
        visible.setPredicate(model -> model.matchesSearch(query));
    }

    ObservableList<ModelConfig> visible() {
        return visible;
    }

    ObservableList<ModelConfig> removable() {
        return removable;
    }

    ObservableSet<String> checkedIds() {
        return FXCollections.unmodifiableObservableSet(checked);
    }

    BooleanProperty checkedProperty(ModelConfig model) {
        if (FreePiModel.shared(model)) return null;
        return checks.computeIfAbsent(model.getId(), id -> {
            var property = new SimpleBooleanProperty();
            property.addListener((obs, old, selected) -> {
                if (selected) {
                    checked.add(id);
                } else {
                    checked.remove(id);
                }
            });
            return property;
        });
    }

    List<ModelConfig> selected() {
        return models.stream().filter(model -> checked.contains(model.getId())).toList();
    }

    void selectVisible() {
        removable.forEach(model -> checkedProperty(model).set(true));
    }

    void clear() {
        checks.values().forEach(property -> property.set(false));
    }
}
