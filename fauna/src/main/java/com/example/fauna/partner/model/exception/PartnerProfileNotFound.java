package com.example.fauna.partner.model.exception;

// 404 not found
public class PartnerProfileNotFound extends RuntimeException {
    public PartnerProfileNotFound(String message) {
        super(message);
    }
}
