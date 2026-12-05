package com.pragma.plazoleta.application.validation;

import com.pragma.plazoleta.application.constants.ApplicationErrorMessages;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.RECORD_COMPONENT;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Constraint(validatedBy = BcryptPasswordLengthValidator.class)
@Target({FIELD, RECORD_COMPONENT})
@Retention(RUNTIME)
public @interface BcryptPasswordLength {

    String message() default ApplicationErrorMessages.PASSWORD_MUST_BE_AT_MOST_72_UTF_8;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
