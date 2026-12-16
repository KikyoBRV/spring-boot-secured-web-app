package ku.restaurant.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

// Called when a logged-in user is not allowed to do something (403).
// Without it Spring answers through the container's error page, which here
// ends up as 401 even though the user IS authenticated.
@Component
public class AccessDeniedHandlerJwt implements AccessDeniedHandler {

    private final HandlerExceptionResolver exceptionResolver;

    public AccessDeniedHandlerJwt(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) {
        exceptionResolver.resolveException(request, response, null, accessDeniedException);
    }
}
