package com.pragma.plazoleta.infrastructure.out.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "restaurants", uniqueConstraints = @UniqueConstraint(
        name = RestaurantEntity.NIT_UNIQUE_CONSTRAINT,
        columnNames = "nit"
))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RestaurantEntity {

    public static final String NIT_UNIQUE_CONSTRAINT = "uk_restaurants_nit";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(nullable = false, length = 255, columnDefinition = "varchar(255) character set ascii collate ascii_bin")
    private String nit;

    @Column(nullable = false, length = 255)
    private String address;

    @Column(name = "phone_number", nullable = false, length = 13)
    private String phoneNumber;

    @Column(name = "logo_url", nullable = false, length = 2048)
    private String logoUrl;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;
}
