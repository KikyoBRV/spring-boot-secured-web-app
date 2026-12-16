package ku.restaurant.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

// Called when a request needs authentication but has none (401).
// The response is written by GlobalExceptionHandler, like every other error.
@Component
public class UnauthorizedEntryPointJwt implements AuthenticationEntryPoint {

    private final HandlerExceptionResolver exceptionResolver;

    public UnauthorizedEntryPointJwt(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) {
        exceptionResolver.resolveException(request, response, null, authException);
    }
}
