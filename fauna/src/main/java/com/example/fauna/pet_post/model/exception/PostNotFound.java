package com.example.fauna.pet_post.model;

// 404 not found
public class PostNotFound extends RuntimeException {
    public PostNotFound(String message) {
        super(message);
    }
}
