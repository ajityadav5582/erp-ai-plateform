package com.erpai.integration.ird.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Bean("irdRestClient")
    @Primary
    public RestClient irdRestClient(IrdProperties properties) {
        return RestClient.builder()
                .baseUrl(properties.getUrl())
                .build();
    }

    @Bean("paymentRestClient")
    public RestClient paymentRestClient() {
        return RestClient.builder().build();
    }
}
