package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class CategoryNotFoundException extends DomainException {
    public CategoryNotFoundException() {
        super(DomainErrorMessages.CATEGORY_NOT_FOUND);
    }
}
