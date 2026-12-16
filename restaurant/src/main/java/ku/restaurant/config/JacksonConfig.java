package ku.restaurant.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;

// A Page is sent to the client as a stable DTO shape:
//   { "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }
// instead of serializing Spring's internal PageImpl class directly.
@Configuration
@EnableSpringDataWebSupport(pageSerializationMode =
        EnableSpringDataWebSupport.PageSerializationMode.VIA_DTO
)
public class JacksonConfig {
}
