package com.sqlai.core.ui.services;

public interface INotificationService {

    void show(NotificationType type, String message);

    default void show(NotificationType type, String message, Throwable throwable) {
        show(type, message);
    }
}
