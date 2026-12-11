package com.sqlai.harness.persistence;

import java.util.List;
import java.util.Optional;

import com.sqlai.harness.model.ModelConfig;

public interface ModelRepository {

    ModelConfig save(ModelConfig model);

    Optional<ModelConfig> findById(String id);

    List<ModelConfig> findAll();

    Optional<ModelConfig> findDefault();

    void deleteById(String id);
}
