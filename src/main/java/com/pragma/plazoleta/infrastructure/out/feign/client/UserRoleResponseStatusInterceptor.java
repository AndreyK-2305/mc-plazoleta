package com.pragma.plazoleta.infrastructure.out.feign.client;

import com.pragma.plazoleta.infrastructure.exception.UserServiceResponseException;
import feign.InvocationContext;
import feign.ResponseInterceptor;

public class UserRoleResponseStatusInterceptor implements ResponseInterceptor {

    @Override
    public Object intercept(InvocationContext context, Chain chain) throws Exception {
        int status = context.response().status();
        // Feign would otherwise decode any 2xx response as a role.
        if (status > 200 && status < 300) {
            throw new UserServiceResponseException("Unexpected users service HTTP status: " + status);
        }
        return chain.next(context);
    }
}
