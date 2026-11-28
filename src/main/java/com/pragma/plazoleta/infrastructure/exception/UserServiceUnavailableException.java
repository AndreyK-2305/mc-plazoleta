package com.pragma.plazoleta.infrastructure.exception;

public class UserServiceUnavailableException extends RuntimeException {

    public UserServiceUnavailableException(Throwable cause) {
        super("Users service is unavailable", cause);
    }
}
