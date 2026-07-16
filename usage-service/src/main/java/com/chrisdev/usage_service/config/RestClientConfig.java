package com.chrisdev.usage_service.config;

import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import java.net.http.HttpClient;

@Configuration
public class RestClientConfig {

    @Bean(destroyMethod = "close")
    public HttpClient httpClient() {
        return HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    }

    @Bean
    public RestClientCustomizer http1RestClientCustomizer(HttpClient httpClient) {
        return builder ->
                builder.requestFactory(new JdkClientHttpRequestFactory(httpClient));
    }
}
