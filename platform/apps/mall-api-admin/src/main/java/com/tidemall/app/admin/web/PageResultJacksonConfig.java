package com.tidemall.app.admin.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tidemall.common.core.PageResult;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes {@link PageResult#hasNext()} in JSON. The shared record only has the accessor, which
 * Jackson does not treat as a bean property, while {@code docs/08-api-conventions.md} requires
 * every admin page to render {@code items/page/size/total/hasNext}.
 */
@Configuration(proxyBeanMethods = false)
public class PageResultJacksonConfig {

    @Bean
    Jackson2ObjectMapperBuilderCustomizer pageResultHasNextCustomizer() {
        return builder -> builder.mixIn(PageResult.class, PageResultMixin.class);
    }

    abstract static class PageResultMixin {

        @JsonProperty("hasNext")
        abstract boolean hasNext();
    }
}
