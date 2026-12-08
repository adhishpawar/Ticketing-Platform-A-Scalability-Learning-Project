package com.ticketing.event;

import com.ticketing.shared.ApiException;
import org.springframework.http.HttpStatus;

public class CategoryNotFoundException extends ApiException {

    public CategoryNotFoundException(long categoryId) {
        super(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category " + categoryId + " does not exist");
    }
}
