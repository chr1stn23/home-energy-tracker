package com.chrisdev.api_gateway.route;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.http.Fault;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
public class GatewayRoutesDynamicTest {

    private static final Map<Integer, WireMockServer> mockServers = new HashMap<>();
    private final String MOCK_TOKEN = "mock-jwt-token";

    @Autowired
    private TestRestTemplate restTemplate;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeAll
    static void setupWireMocks() {
        int[] ports = {8080, 8081, 8082, 8085};

        for (int port : ports) {
            WireMockServer server = new WireMockServer(port);
            server.start();
            mockServers.put(port, server);
        }
    }

    @AfterAll
    static void teardownWireMock() {
        mockServers.values().forEach(WireMockServer::stop);
    }

    @AfterEach
    void resetWireMock() {
        mockServers.values().forEach(WireMockServer::resetAll);
    }

    @BeforeEach
    void mockSecurity() {
        Jwt mockJwt = Jwt.withTokenValue(MOCK_TOKEN)
                .header("alg", "none")
                .claim("sub", "test-user")
                .build();
        when(jwtDecoder.decode(anyString())).thenReturn(mockJwt);
    }

    @ParameterizedTest
    @CsvSource({
            "8080, /api/v1/users/123, GET, 200",
            "8081, /api/v1/devices/123, GET, 200",
            "8082, /api/v1/ingestion, POST, 201",
            "8085, /api/v1/insights/saving-tips/123, GET, 200"
    })
    void shouldRouteCorrectlyToAllServices(int targetPort, String apiPath, HttpMethod httpMethod,
            int expectedStatusCode) {
        WireMockServer targetServer = mockServers.get(targetPort);

        targetServer.stubFor(WireMock.request(httpMethod.name(), WireMock.urlEqualTo(apiPath))
                .willReturn(WireMock.aResponse()
                        .withStatus(expectedStatusCode)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"status\":\"ok\"}")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(MOCK_TOKEN);

        if (httpMethod == HttpMethod.POST) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }

        String requestBody = httpMethod == HttpMethod.POST ? "{\"mockData\": 100}" : null;
        HttpEntity<String> requestEntity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<String> response = restTemplate.exchange(
                apiPath, httpMethod, requestEntity, String.class);

        assertEquals(HttpStatus.valueOf(expectedStatusCode), response.getStatusCode());
    }

    @ParameterizedTest
    @CsvSource({
            "8080, /api/v1/users/123, GET, User service is down",
            "8081, /api/v1/devices/123, GET, Device service is down",
            "8082, /api/v1/ingestion, POST, Ingestion service is down",
            "8085, /api/v1/insights/saving-tips/123, GET, Insight service is down"
    })
    void shouldCallSpecificFallbackWhenAnyServiceFails(int targetPort, String apiPath, HttpMethod httpMethod, String expectedErrorMsg) {
        WireMockServer targetServer = mockServers.get(targetPort);

        targetServer.stubFor(WireMock.request(httpMethod.name(), WireMock.urlEqualTo(apiPath))
                .willReturn(WireMock.aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(MOCK_TOKEN);
        if (httpMethod == HttpMethod.POST) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }

        String requestBody = httpMethod == HttpMethod.POST ? "{}" : null;
        HttpEntity<String> requestEntity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<String> response = restTemplate.exchange(
                apiPath, httpMethod, requestEntity, String.class);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals(expectedErrorMsg, response.getBody());
    }

    @ParameterizedTest
    @CsvSource({
            "8080, /docs/user-service/v3/api-docs",
            "8081, /docs/device-service/v3/api-docs",
            "8082, /docs/ingestion-service/v3/api-docs",
            "8085, /docs/insight-service/v3/api-docs"
    })
    void shouldRouteToSwaggerDocsAndRewritePath(int targetPort, String docsRequestPath) {
        WireMockServer targetServer = mockServers.get(targetPort);

        targetServer.stubFor(WireMock.get(WireMock.urlEqualTo("/v3/api-docs"))
                .willReturn(WireMock.aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"openapi\":\"3.0.0\"}")));

        ResponseEntity<String> response = restTemplate.getForEntity(
                docsRequestPath, String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("{\"openapi\":\"3.0.0\"}", response.getBody());
    }
}
