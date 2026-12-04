package com.pragma.plazoleta.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class Restaurant {

    private Long id;
    private String name;
    private String nit;
    private String address;
    private String phoneNumber;
    private String logoUrl;
    private Long ownerId;

    public boolean hasOnlyNumericName() {
        return name != null
                && name.strip().matches("\\d+");
    }
}
