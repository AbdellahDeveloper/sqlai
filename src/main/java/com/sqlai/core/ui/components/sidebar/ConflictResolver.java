package com.sqlai.core.ui.components.sidebar;

import java.io.File;

@FunctionalInterface
public interface ConflictResolver {
    ConflictChoice resolve(File source, File destination, boolean isMultiple);
}

