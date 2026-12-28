package com.sqlai.harness.web;

public interface WebSearchProvider {
    String name();
    String search(String query) throws Exception;
}
