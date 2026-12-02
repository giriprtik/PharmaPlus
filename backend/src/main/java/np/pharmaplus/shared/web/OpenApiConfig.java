package np.pharmaplus.shared.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Title and auth description of the OpenAPI document. Endpoints and schemas are generated from controllers/DTOs.
 * Only served when springdoc is enabled (local/dev); see application.yml.
 */
@Configuration
class OpenApiConfig {

    @Bean
    OpenAPI pharmaPlusOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("PharmaPlus API")
                        .version("v1")
                        .description("""
                                Browser session auth: GET /api/v1/auth/csrf, then POST /api/v1/auth/login with the \
                                X-XSRF-TOKEN header (value from the XSRF-TOKEN cookie). Every write needs that header. \
                                Errors are RFC 7807 problem JSON with a stable "code"."""))
                .components(new Components()
                        .addSecuritySchemes("session", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE).name("PP_SESSION"))
                        .addSecuritySchemes("csrf", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER).name("X-XSRF-TOKEN")))
                .addSecurityItem(new SecurityRequirement().addList("session").addList("csrf"));
    }
}