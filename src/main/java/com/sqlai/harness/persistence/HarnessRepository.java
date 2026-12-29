package com.sqlai.harness.persistence;

import java.util.List;
import java.util.Optional;

import com.sqlai.harness.model.HarnessConfig;

public interface HarnessRepository {

    HarnessConfig save(HarnessConfig harness);

    Optional<HarnessConfig> findById(String id);

    List<HarnessConfig> findAll();

    void deleteById(String id);
}
