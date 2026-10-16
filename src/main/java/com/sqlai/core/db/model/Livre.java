package com.isoi.sqlstudio.model;

import java.math.BigDecimal;

public record Livre(int id, String titre, String auteur, BigDecimal prix, boolean disponible) { }