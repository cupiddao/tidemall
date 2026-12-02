package com.tidemall.app.admin.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tidemall.common.core.PageResult;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageResultJacksonConfigTest {

    @Test
    void pageResultRendersHasNext() throws Exception {
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new PageResultJacksonConfig().pageResultHasNextCustomizer().customize(builder);
        ObjectMapper mapper = builder.build();

        String hasNext = mapper.writeValueAsString(new PageResult<>(List.of(), 1, 20, 100));
        String lastPage = mapper.writeValueAsString(new PageResult<>(List.of(), 1, 20, 20));

        assertThat(hasNext).contains("\"hasNext\":true").contains("\"total\":100");
        assertThat(lastPage).contains("\"hasNext\":false");
    }
}
