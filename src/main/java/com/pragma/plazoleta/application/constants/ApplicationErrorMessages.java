package com.pragma.plazoleta.application.constants;

public final class ApplicationErrorMessages {

    public static final String PASSWORD_MUST_BE_AT_MOST_72_UTF_8 = "Password must be at most 72 UTF-8 bytes";
    public static final String ACTIVE_STATUS_IS_REQUIRED = "Active status is required";
    public static final String EXPECTED_A_DISH_STATUS_OBJECT = "Expected a dish status object";
    public static final String ONLY_ACTIVE_MAY_BE_SUPPLIED = "Only active may be supplied";
    public static final String ACTIVE_STATUS_MUST_BE_A_JSON_BOOLEAN = "Active status must be a JSON boolean";
    public static final String DISH_NAME_IS_REQUIRED = "Dish name is required";
    public static final String DISH_NAME_MUST_NOT_EXCEED_255_CHARACTERS =
            "Dish name must not exceed 255 characters";
    public static final String PRICE_IS_REQUIRED = "Price is required";
    public static final String PRICE_MUST_BE_GREATER_THAN_ZERO = "Price must be greater than zero";
    public static final String DESCRIPTION_IS_REQUIRED = "Description is required";
    public static final String DESCRIPTION_MUST_NOT_EXCEED_1000_CHARACTERS =
            "Description must not exceed 1000 characters";
    public static final String IMAGE_URL_IS_REQUIRED = "Image URL is required";
    public static final String IMAGE_URL_MUST_NOT_EXCEED_2048_CHARACTERS =
            "Image URL must not exceed 2048 characters";
    public static final String RESTAURANT_ID_IS_REQUIRED = "Restaurant ID is required";
    public static final String CATEGORY_ID_IS_REQUIRED = "Category ID is required";
    public static final String PRICE_MUST_BE_A_JSON_INTEGER = "Price must be a JSON integer";
    public static final String RESTAURANT_NAME_IS_REQUIRED = "Restaurant name is required";
    public static final String RESTAURANT_NAME_MUST_NOT_EXCEED_255_CHARACTERS =
            "Restaurant name must not exceed 255 characters";
    public static final String NIT_IS_REQUIRED = "NIT is required";
    public static final String NIT_MUST_NOT_EXCEED_255_DIGITS = "NIT must not exceed 255 digits";
    public static final String NIT_MUST_CONTAIN_ONLY_DIGITS = "NIT must contain only digits";
    public static final String ADDRESS_IS_REQUIRED = "Address is required";
    public static final String ADDRESS_MUST_NOT_EXCEED_255_CHARACTERS = "Address must not exceed 255 characters";
    public static final String PHONE_NUMBER_IS_REQUIRED = "Phone number is required";
    public static final String PHONE_NUMBER_MUST_NOT_EXCEED_13_CHARACTERS =
            "Phone number must not exceed 13 characters";
    public static final String INVALID_PHONE_NUMBER_FORMAT = "Invalid phone number format";
    public static final String LOGO_URL_IS_REQUIRED = "Logo URL is required";
    public static final String LOGO_URL_MUST_NOT_EXCEED_2048_CHARACTERS =
            "Logo URL must not exceed 2048 characters";
    public static final String OWNER_ID_IS_REQUIRED = "Owner ID is required";
    public static final String DELIVERY_PIN_IS_REQUIRED = "Delivery PIN is required";
    public static final String DELIVERY_PIN_MUST_CONTAIN_SIX_DIGITS = "Delivery PIN must contain six digits";
    public static final String RESTAURANT_ID_MUST_BE_POSITIVE = "Restaurant ID must be positive";
    public static final String ORDER_MUST_CONTAIN_AT_LEAST_ONE_ITEM = "Order must contain at least one item";
    public static final String ORDER_ITEM_MUST_NOT_BE_NULL = "Order item must not be null";
    public static final String UNEXPECTED_ORDER_PROPERTY = "Unexpected order property: ";
    public static final String OWNER_ID_MUST_COME_FROM_THE_AUTHENTICATED_TOKEN =
            "Owner ID must come from the authenticated token";
    public static final String EXPECTED_A_JSON_INTEGER = "Expected a JSON integer";
    public static final String DESCRIPTION_MUST_NOT_BE_BLANK = "Description must not be blank";
    public static final String DESCRIPTION_MUST_BE_A_JSON_STRING = "Description must be a JSON string";
    public static final String DISH_ID_IS_REQUIRED = "Dish ID is required";
    public static final String DISH_ID_MUST_BE_POSITIVE = "Dish ID must be positive";
    public static final String QUANTITY_IS_REQUIRED = "Quantity is required";
    public static final String QUANTITY_MUST_BE_POSITIVE = "Quantity must be positive";
    public static final String UNEXPECTED_ORDER_ITEM_PROPERTY = "Unexpected order item property: ";

    private ApplicationErrorMessages() {
    }
}
