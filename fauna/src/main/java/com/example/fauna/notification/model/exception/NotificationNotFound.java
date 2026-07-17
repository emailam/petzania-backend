package com.example.fauna.notification;

public class NotificationNotFound extends RuntimeException {
    public NotificationNotFound(String message){
        super(message);
    }
}
