package com.pragma.plazoleta.infrastructure.out.jpa.mapper;

import org.mapstruct.MappingConstants;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.time.temporal.ChronoUnit;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR, imports = ChronoUnit.class)
public interface IOrderEntityMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "items", ignore = true)
    @Mapping(target = "restaurant", source = "restaurant")
    @Mapping(target = "deliveryPinHash", ignore = true)
    @Mapping(target = "createdAt", expression = "java(order.getCreatedAt().truncatedTo(ChronoUnit.MICROS))")
    OrderEntity toEntity(Order order, RestaurantEntity restaurant);

}
