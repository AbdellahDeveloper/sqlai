package com.sqlai.core.messages;

import com.sqlai.core.logging.LogCategory;

public class StdoutMessages implements UserMessages {

    @Override
    public void info(String text) {
        LogCategory.APPLICATION.info(text);
    }

    @Override
    public void success(String text) {
        LogCategory.APPLICATION.success(text);
    }

    @Override
    public void warning(String text) {
        LogCategory.APPLICATION.warning(text);
    }

    @Override
    public void error(String text) {
        LogCategory.APPLICATION.error(text);
    }
}
