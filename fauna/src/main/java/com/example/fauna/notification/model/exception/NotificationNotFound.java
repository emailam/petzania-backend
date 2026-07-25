package com.example.fauna.notification.model.exception;

public class NotificationNotFound extends RuntimeException {
    public NotificationNotFound(String message){
        super(message);
    }
}
