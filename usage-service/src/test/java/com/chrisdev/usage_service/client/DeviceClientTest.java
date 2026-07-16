package com.chrisdev.usage_service.client;

import com.chrisdev.usage_service.dto.DeviceBatchRequest;
import com.chrisdev.usage_service.dto.DeviceDto;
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
public class DeviceClientTest {

    @Mock
    private RestClient.Builder builder;
    @Mock
    private RestClient restClient;
    @Mock
    private RestClient.RequestBodyUriSpec postSpec;
    @SuppressWarnings({"rawtypes"})
    @Mock
    private RestClient.RequestHeadersUriSpec getSpec;
    @Mock
    private RestClient.ResponseSpec responseSpec;

    private DeviceClient deviceClient;

    @BeforeEach
    void setUp() {
        when(builder.baseUrl(anyString())).thenReturn(builder);
        when(builder.build()).thenReturn(restClient);
        deviceClient = new DeviceClient(builder, "http://localhost/api/v1/devices");
    }

    // getDevicesByIds - null
    @Test
    void getDevicesByIds_ShouldReturnEmpty_ifListIsNull() {
        List<DeviceDto> result = deviceClient.getDevicesByIds(null);
        assertThat(result).isEmpty();
        verifyNoInteractions(restClient);
    }

    // getDevicesByIds - empty
    @Test
    void getDevicesByIds_ShouldReturnEmpty_ifListIsEmpty() {
        List<DeviceDto> result = deviceClient.getDevicesByIds(List.of());
        assertThat(result).isEmpty();
        verifyNoInteractions(restClient);
    }

    // getDevicesByIds - happy path
    @Test
    @SuppressWarnings("unchecked")
    void getDevicesByIds_ShouldReturnDevices_IfDevicesFound() {
        DeviceDto device = DeviceDto.builder().id(1L).userId(99L).build();

        when(restClient.post()).thenReturn(postSpec);
        when(postSpec.uri("/batch")).thenReturn(postSpec);
        when(postSpec.body(any(DeviceBatchRequest.class))).thenReturn(postSpec);
        when(postSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(any(ParameterizedTypeReference.class)))
                .thenReturn(List.of(device));

        List<DeviceDto> result = deviceClient.getDevicesByIds(List.of(1L));

        assertThat(result).containsExactly(device);
    }

    // getDevicesByIds - body returns null
    @Test
    @SuppressWarnings("unchecked")
    void getDevicesByIds_ShouldReturnEmpty_IfResponseBodyIsNull() {
        when(restClient.post()).thenReturn(postSpec);
        when(postSpec.uri("/batch")).thenReturn(postSpec);
        when(postSpec.body(any(DeviceBatchRequest.class))).thenReturn(postSpec);
        when(postSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(any(ParameterizedTypeReference.class)))
                .thenReturn(null);
        List<DeviceDto> result = deviceClient.getDevicesByIds(List.of(1L));

        assertThat(result).isEmpty();
    }

    // getAllDevicesForUser - userId null
    @Test
    void getAllDevicesForUser_ShouldReturnEmpty_IfUserIdIsNull() {
        List<DeviceDto> result = deviceClient.getAllDevicesForUser(null);

        assertThat(result).isEmpty();
        verifyNoInteractions(restClient);
    }

    // getAllDevicesForUser - happy path
    @Test
    @SuppressWarnings("unchecked")
    void getAllDevicesForUser_ShouldReturnDevices_IfDevicesFound() {
        DeviceDto device = DeviceDto.builder().id(101L).userId(42L).build();

        when(restClient.get()).thenReturn(getSpec);
        when(getSpec.uri("/user/{userId}", 42L)).thenReturn(getSpec);
        when(getSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(any(ParameterizedTypeReference.class)))
                .thenReturn(List.of(device));

        List<DeviceDto> result = deviceClient.getAllDevicesForUser(42L);

        assertThat(result).containsExactly(device);
    }

    // getAllDevicesForUser - body returns null
    @Test
    @SuppressWarnings("unchecked")
    void getAllDevicesForUser_ShouldReturnEmpty_IfResponseBodyIsNull() {
        when(restClient.get()).thenReturn(getSpec);
        when(getSpec.uri("/user/{userId}", 42L)).thenReturn(getSpec);
        when(getSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(any(ParameterizedTypeReference.class)))
                .thenReturn(null);

        List<DeviceDto> result = deviceClient.getAllDevicesForUser(42L);

        assertThat(result).isEmpty();
    }
}
