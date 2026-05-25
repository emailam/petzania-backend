package com.example.fauna.exception.notification;

public class NotificationNotFound extends RuntimeException {
    public NotificationNotFound(String message){
        super(message);
    }
}
