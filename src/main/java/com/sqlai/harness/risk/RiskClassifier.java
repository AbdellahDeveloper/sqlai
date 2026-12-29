package com.sqlai.harness.risk;

public interface RiskClassifier {

    RiskAssessment classify(String sql);
}
