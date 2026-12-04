package com.pragma.plazoleta.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class Dish {
    private Long id;
    private String name;
    private Integer price;
    private String description;
    private String imageUrl;
    private Long restaurantId;
    private Long categoryId;

    @Builder.Default
    private boolean active = true;

    public boolean validPrice(){
        return price !=null && price > 0;
    }
}
