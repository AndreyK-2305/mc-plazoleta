package com.pragma.plazoleta.infrastructure.exception;

public class UserServiceResponseException extends RuntimeException {

    public UserServiceResponseException(String message) {
        super(message);
    }

    public UserServiceResponseException(Throwable cause) {
        super("Invalid response from users service", cause);
    }
}
