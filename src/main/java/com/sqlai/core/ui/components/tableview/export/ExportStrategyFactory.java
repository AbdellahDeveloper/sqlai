package com.sqlai.core.ui.components.tableview.export;

import java.util.EnumMap;
import java.util.Map;

public final class ExportStrategyFactory {

    private static final Map<ExportFormat, DataExportStrategy> STRATEGIES = new EnumMap<>(ExportFormat.class);

    static {
        STRATEGIES.put(ExportFormat.CSV, new CsvExportStrategy());
        STRATEGIES.put(ExportFormat.JSON, new JsonExportStrategy());
        STRATEGIES.put(ExportFormat.SQL_INSERT, new SqlInsertExportStrategy());
        STRATEGIES.put(ExportFormat.TSV, new TsvExportStrategy());
    }

    private ExportStrategyFactory() {
    }

    public static DataExportStrategy getStrategy(ExportFormat format) {
        return STRATEGIES.getOrDefault(format, STRATEGIES.get(ExportFormat.CSV));
    }
}

