package com.ticketing.event;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class CategoryAlreadyExistsException extends ApiException {

    public CategoryAlreadyExistsException(String name) {
        super(HttpStatus.CONFLICT, "CATEGORY_EXISTS", "Category '" + name + "' already exists");
    }
}
