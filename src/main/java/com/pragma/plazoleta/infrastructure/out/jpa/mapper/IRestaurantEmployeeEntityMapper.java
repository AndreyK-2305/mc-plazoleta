package com.pragma.plazoleta.infrastructure.out.jpa.mapper;

import org.mapstruct.MappingConstants;
import com.pragma.plazoleta.domain.model.RestaurantEmployee;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEmployeeEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface IRestaurantEmployeeEntityMapper {

    @Mapping(target = "restaurantId", source = "restaurant.id")
    RestaurantEmployee toDomain(RestaurantEmployeeEntity entity);
}
