package com.example.nodus.config;

import com.example.nodus.exception.ApiErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI nodusOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Nodus REST API")
                        .version("1.0.0")
                        .description("REST API Nodus dengan 28 endpoint (Auth, Books, Chapters, Pages, Objects, Search). Login melalui POST /auth/login lalu masukkan token pada tombol Authorize."))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME, new SecurityScheme()
                                .name(BEARER_AUTH_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("Token")
                                .description("Masukkan token hasil response POST /auth/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH_SCHEME))
                .tags(List.of(
                        new Tag().name("Auth").description("Login, logout, dan profil user yang sedang login"),
                        new Tag().name("Books").description("Operasi CRUD dan pengurutan ulang untuk Book"),
                        new Tag().name("Chapters").description("Operasi CRUD dan pengurutan ulang untuk Chapter"),
                        new Tag().name("Pages").description("Operasi CRUD dan pengurutan ulang untuk Page"),
                        new Tag().name("Objects").description("Operasi CRUD dan pengurutan ulang untuk Object"),
                        new Tag().name("Search").description("Pencarian Full-Text lintas Book, Chapter, Page, dan Object")
                ));
    }

    @Bean
    public OpenApiCustomizer apiErrorSchemaCustomizer() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }
            ModelConverters.getInstance()
                    .readAll(ApiErrorResponse.class)
                    .forEach((name, schema) -> openApi.getComponents().addSchemas(name, schema));
        };
    }

    @Bean
    public OperationCustomizer defaultErrorResponsesCustomizer() {
        return (operation, handlerMethod) -> {
            ApiResponses responses = operation.getResponses();
            if (responses == null) {
                responses = new ApiResponses();
                operation.setResponses(responses);
            }
            addErrorResponseIfAbsent(responses, "400", "Permintaan atau input tidak valid");
            addErrorResponseIfAbsent(responses, "401", "Belum login atau token tidak valid");
            addErrorResponseIfAbsent(responses, "404", "Resource atau induk tidak ditemukan");
            addErrorResponseIfAbsent(responses, "500", "Kesalahan internal server");
            return operation;
        };
    }

    private void addErrorResponseIfAbsent(ApiResponses responses, String statusCode, String description) {
        if (!responses.containsKey(statusCode)) {
            Schema<?> errorSchema = new Schema<>().$ref("#/components/schemas/ApiErrorResponse");
            MediaType mediaType = new MediaType().schema(errorSchema);
            Content content = new Content().addMediaType("application/json", mediaType);
            responses.addApiResponse(statusCode, new ApiResponse().description(description).content(content));
        }
    }
}
