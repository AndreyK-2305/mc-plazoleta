package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.infrastructure.out.jpa.entity.CategoryEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CategoryInitializer implements CommandLineRunner {

    private final ICategoryRepository categoryRepository;

    @Override
    public void run(String... args) {

        createCategoryIfNotExists(
                "FAST_FOOD", "Fast food dishes");

        createCategoryIfNotExists(
                "MAIN_COURSE", "Main course dishes");

        createCategoryIfNotExists(
                "DRINKS", "Beverages");

        createCategoryIfNotExists(
                "DESSERTS", "Sweet dishes");

        createCategoryIfNotExists(
                "STARTERS", "Appetizers");
    }

    private void createCategoryIfNotExists(
            String name,
            String description
    ) {
        if (!categoryRepository.existsByName(name)) {
            categoryRepository.save(
                    new CategoryEntity(null, name, description)
            );
        }
    }
}