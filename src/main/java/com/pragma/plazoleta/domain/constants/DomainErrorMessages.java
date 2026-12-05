package com.pragma.plazoleta.domain.constants;

public final class DomainErrorMessages {

    public static final String INVALID_TRACEABILITY_PUBLICATION_SETTINGS =
            "Invalid traceability publication settings";
    public static final String PAGE_MUST_BE_GREATER_THAN_OR_EQUAL_TO =
            "Page must be greater than or equal to zero";
    public static final String SIZE_MUST_BE_BETWEEN_1_AND_100 = "Size must be between 1 and 100";
    public static final String EMPLOYEE_ID_MUST_BE_POSITIVE = "Employee ID must be positive";
    public static final String ORDER_STATUS_IS_REQUIRED = "Order status is required";
    public static final String ORDER_ID_MUST_BE_POSITIVE = "Order ID must be positive";
    public static final String DELIVERY_PIN_MUST_CONTAIN_SIX_DIGITS = "Delivery PIN must contain six digits";
    public static final String ORDER_DOES_NOT_HAVE_A_DELIVERY_PIN = "Order does not have a delivery PIN";
    public static final String CUSTOMER_ID_MUST_BE_POSITIVE = "Customer ID must be positive";
    public static final String AT_LEAST_ONE_OF_PRICE_OR_DESCRIPTION_IS =
            "At least one of price or description is required";
    public static final String DESCRIPTION_MUST_BE_NON_BLANK_AND_AT_MOST =
            "Description must be non-blank and at most 1000 characters";
    public static final String YOU_DO_NOT_OWN_THIS_RESTAURANT = "You do not own this restaurant";
    public static final String RESTAURANT_NOT_FOUND = "Restaurant not found";
    public static final String A_RESTAURANT_WITH_THIS_NIT_ALREADY_EXISTS =
            "A restaurant with this NIT already exists";
    public static final String RESTAURANT_OWNER_NOT_FOUND = "Restaurant owner not found";
    public static final String ORDER_NOT_FOUND = "Order not found";
    public static final String ORDER_IS_NOT_ASSIGNED_TO_THE_AUTHENTICATED_EMPLOYEE =
            "Order is not assigned to the authenticated employee";
    public static final String RESTAURANT_NAME_MUST_NOT_CONTAIN_ONLY_DIGITS =
            "Restaurant name must not contain only digits";
    public static final String USER_MUST_HAVE_THE_OWNER_ROLE = "User must have the OWNER role";
    public static final String INVALID_EMPLOYEE_DATA_OR_EMPLOYEE_ROLE_ID =
            "Invalid employee data or EMPLOYEE role ID";
    public static final String INVALID_PRICE = "Invalid Price";
    public static final String ORDER_CONTAINS_AN_INACTIVE_DISH = "Order contains an inactive dish";
    public static final String EMPLOYEE_IS_NOT_ASSOCIATED_WITH_A_RESTAURANT =
            "Employee is not associated with a restaurant";
    public static final String EMPLOYEE_PROVISIONING_CONFLICTS_WITH_AN_EXISTING_ACCOUNT_OR =
            "Employee provisioning conflicts with an existing account or operation";
    public static final String EMPLOYEE_ALREADY_BELONGS_TO_A_DIFFERENT_RESTAURANT =
            "Employee already belongs to a different restaurant";
    public static final String ALL_DISHES_MUST_BELONG_TO_THE_SELECTED_RESTAURANT =
            "All dishes must belong to the selected restaurant";
    public static final String DISH_NOT_FOUND = "Dish not found";
    public static final String CATEGORY_NOT_FOUND = "Category not found";
    public static final String CUSTOMER_ALREADY_HAS_AN_ACTIVE_ORDER = "Customer already has an active order";
    public static final String DISH_ID_MUST_BE_POSITIVE = "Dish ID must be positive";
    public static final String DISH_QUANTITY_MUST_BE_POSITIVE = "Dish quantity must be positive";
    public static final String PERSISTED_ORDER_ID_MUST_BE_POSITIVE = "Persisted order ID must be positive";
    public static final String RESTAURANT_ID_MUST_BE_POSITIVE = "Restaurant ID must be positive";
    public static final String ORDER_MUST_CONTAIN_AT_LEAST_ONE_DISH = "Order must contain at least one dish";
    public static final String ORDER_ITEMS_MUST_NOT_BE_NULL = "Order items must not be null";
    public static final String ORDER_MUST_CONTAIN_ONLY_ONE_ITEM_PER_DISH =
            "Order must contain only one item per dish";
    public static final String ONLY_PENDING_ORDERS_CAN_BE_ASSIGNED = "Only pending orders can be assigned";
    public static final String ORDER_ALREADY_HAS_AN_ASSIGNED_EMPLOYEE = "Order already has an assigned employee";
    public static final String ONLY_ORDERS_IN_PREPARATION_CAN_BE_MARKED_AS =
            "Only orders in preparation can be marked as ready";
    public static final String ONLY_READY_ORDERS_CAN_BE_DELIVERED = "Only ready orders can be delivered";
    public static final String LO_SENTIMOS_TU_PEDIDO_YA_ESTA_EN_PREPARACION =
            "Lo sentimos, tu pedido ya está en preparación y no puede cancelarse";

    private DomainErrorMessages() {
    }
}
