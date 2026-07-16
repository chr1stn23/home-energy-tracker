package com.chrisdev.usage_service.client;

import com.chrisdev.usage_service.dto.UserBatchRequest;
import com.chrisdev.usage_service.dto.UserDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class UserClientTest {

    @Mock
    private RestClient.Builder builder;
    @Mock
    private RestClient restClient;
    @Mock
    private RestClient.RequestBodyUriSpec postSpec;
    @Mock
    private RestClient.ResponseSpec responseSpec;

    private UserClient userClient;

    @BeforeEach
    void setUp() {
        when(builder.baseUrl(anyString())).thenReturn(builder);
        when(builder.build()).thenReturn(restClient);
        userClient = new UserClient(builder, "http://localhost/api/v1/users");
    }

    // getUsersByIds - null
    @Test
    void getUsersByIds_ShouldReturnEmpty_ifListIsNull() {
        List<UserDto> result = userClient.getUsersByIds(null);

        assertThat(result).isEmpty();
        verifyNoInteractions(restClient);
    }

    // getUsersByIds - empty
    @Test
    void getUsersByIds_ShouldReturnEmpty_ifListIsEmpty() {
        List<UserDto> result = userClient.getUsersByIds(List.of());

        assertThat(result).isEmpty();
        verifyNoInteractions(restClient);
    }

    // getUsersByIds - happy path
    @Test
    @SuppressWarnings("unchecked")
    void getUsersByIds_ShouldReturnUsers_IfUsersFound() {
        UserDto user = new UserDto(99L, "John", "Doe", "user@test.com", "123 Street", true, 100.0);

        when(restClient.post()).thenReturn(postSpec);
        when(postSpec.uri("/batch")).thenReturn(postSpec);
        when(postSpec.body(any(UserBatchRequest.class))).thenReturn(postSpec);
        when(postSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(any(ParameterizedTypeReference.class))).thenReturn(List.of(user));

        List<UserDto> result = userClient.getUsersByIds(List.of(99L));

        assertThat(result).containsExactly(user);
    }

    // getUsersByIds - body returns null
    @Test
    @SuppressWarnings("unchecked")
    void getUsersByIds_ShouldReturnEmpty_IfResponseBodyIsNull() {
        when(restClient.post()).thenReturn(postSpec);
        when(postSpec.uri("/batch")).thenReturn(postSpec);
        when(postSpec.body(any(UserBatchRequest.class))).thenReturn(postSpec);
        when(postSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(any(ParameterizedTypeReference.class))).thenReturn(null);

        List<UserDto> result = userClient.getUsersByIds(List.of(99L));

        assertThat(result).isEmpty();
    }
}
