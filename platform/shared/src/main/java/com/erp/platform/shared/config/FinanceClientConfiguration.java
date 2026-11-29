package com.erp.platform.shared.config;

import com.erp.platform.business.finance.FinanceCoaProvisioner;
import com.erp.platform.business.finance.http.HttpFinanceCoaProvisioner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class FinanceClientConfiguration {

    @Bean
    @ConditionalOnMissingBean(FinanceCoaProvisioner.class)
    public FinanceCoaProvisioner financeCoaProvisioner(
            @Value("${finance.service-uri:${FINANCE_SERVICE_URI:http://localhost:8087}}") String financeUri) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        RestClient restClient = RestClient.builder()
                .baseUrl(financeUri)
                .requestFactory(requestFactory)
                .build();
        return new HttpFinanceCoaProvisioner(restClient);
    }
}

