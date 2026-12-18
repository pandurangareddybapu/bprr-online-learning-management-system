package com.bprr.lms.catalog.internal.search;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
class SearchConfig {
    @Bean
    CourseSearch courseSearch(@Value("${lms.search.engine}") String engine, @Value("${lms.search.opensearch-url}") String url,
                              @Value("${lms.search.index}") String index, NamedParameterJdbcTemplate jdbc, RestClient.Builder rest) {
        return switch (engine) {
            case "opensearch" -> new OpenSearchCourseSearch(rest, url, index);
            case "postgres" -> new PostgresCourseSearch(jdbc);
            default -> throw new IllegalStateException("Unknown lms.search.engine " + engine);
        };
    }
}
