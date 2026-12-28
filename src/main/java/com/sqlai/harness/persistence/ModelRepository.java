package com.sqlai.harness.persistence;

import java.util.List;
import java.util.Optional;

import com.sqlai.harness.model.ModelConfig;

public interface ModelRepository {

    ModelConfig save(ModelConfig model);

    default List<ModelConfig> saveAll(List<ModelConfig> models) {
        for (ModelConfig model : models) {
            save(model);
        }
        return models;
    }

    Optional<ModelConfig> findById(String id);

    List<ModelConfig> findAll();

    Optional<ModelConfig> findDefault();

    default void deleteById(String id) {
        if (id != null && !id.isBlank()) {
            deleteByIds(List.of(id));
        }
    }

    void deleteByIds(List<String> ids);
}
