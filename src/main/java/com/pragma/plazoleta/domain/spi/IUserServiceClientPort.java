package com.pragma.plazoleta.domain.spi;

import java.util.Optional;

public interface IUserServiceClientPort {

    /**
     * Returns the user's role, or an empty result when the user does not exist.
     * Lookup failures propagate to the caller.
     */
    Optional<String> findRoleByUserId(Long userId);
}
