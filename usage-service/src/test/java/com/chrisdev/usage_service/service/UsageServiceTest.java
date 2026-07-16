package com.chrisdev.usage_service.service;

import com.chrisdev.kafka.event.AlertingEvent;
import com.chrisdev.kafka.event.EnergyUsageEvent;
import com.chrisdev.usage_service.client.DeviceClient;
import com.chrisdev.usage_service.client.UserClient;
import com.chrisdev.usage_service.dto.DeviceDto;
import com.chrisdev.usage_service.dto.UsageDto;
import com.chrisdev.usage_service.dto.UserDto;
import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.QueryApi;
import com.influxdb.client.WriteApiBlocking;
import com.influxdb.query.FluxRecord;
import com.influxdb.query.FluxTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class UsageServiceTest {

    @Mock
    private InfluxDBClient influxDBClient;
    @Mock
    private DeviceClient deviceClient;
    @Mock
    private UserClient userClient;
    @Mock
    private KafkaTemplate<String, AlertingEvent> kafkaTemplate;
    @Mock
    private QueryApi queryApi;
    @Mock
    private WriteApiBlocking writeApiBlocking;

    private UsageService usageService;

    @BeforeEach
    void setUp() {
        usageService = new UsageService(influxDBClient, deviceClient, userClient, kafkaTemplate);
        ReflectionTestUtils.setField(usageService, "influxBucket", "test-bucket");
        ReflectionTestUtils.setField(usageService, "influxOrg", "test-org");
    }

    private FluxTable tableWith(FluxRecord... records) {
        FluxTable table = mock(FluxTable.class);
        when(table.getRecords()).thenReturn(List.of(records));
        return table;
    }

    private FluxRecord recordWith(String deviceId, Double value) {
        FluxRecord record = mock(FluxRecord.class);
        when(record.getValueByKey("deviceId")).thenReturn(deviceId);
        if (deviceId == null) {
            when(record.getValues()).thenReturn(Map.of());
        } else {
            when(record.getValueByKey("_value")).thenReturn(value);
        }
        return record;
    }

    // aggregateDeviceEnergyUsage - isEmpty()
    @Test
    void AggregateDeviceEnergyUsage_NoData_ShouldNotProceed() {
        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of());

        usageService.aggregateDeviceEnergyUsage();

        verifyNoInteractions(deviceClient, userClient, kafkaTemplate);
    }

    @Test
    void AggregateDeviceEnergyUsage_DevicesNotFound_ShouldNotProceed() {
        FluxRecord record = recordWith("555", 500.0);
        FluxTable table = tableWith(record);

        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of(table));
        when(deviceClient.getDevicesByIds(anyList())).thenReturn(List.of());

        usageService.aggregateDeviceEnergyUsage();

        verifyNoInteractions(userClient, kafkaTemplate);
    }

    // toDeviceEnergy: deviceIdStr == null
    @Test
    void QueryDeviceEnergyLastHour_ShouldIgnoreRecordsWithoutDeviceId() {
        FluxRecord record = recordWith(null, null);
        FluxTable table = tableWith(record);

        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of(table));

        usageService.aggregateDeviceEnergyUsage();

        verifyNoInteractions(deviceClient);
    }

    // ---------- enrichWithUserIds: catch + device null/userId null ----------

    @Test
    void AggregateDeviceEnergyUsage_ShouldCleanUpEverything_IfDeviceClientFails() {
        FluxRecord record = recordWith("555", 500.0);
        FluxTable table = tableWith(record);

        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of(table));
        when(deviceClient.getDevicesByIds(anyList())).thenThrow(new RuntimeException("boom"));

        usageService.aggregateDeviceEnergyUsage();

        verifyNoInteractions(userClient, kafkaTemplate);
    }

    @Test
    void AggregateDeviceEnergyUsage_ShouldDiscardDevice_WithNullUserId() {
        FluxRecord record = recordWith("555", 500.0);
        FluxTable table = tableWith(record);

        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of(table));

        DeviceDto device = DeviceDto.builder().id(555L).userId(null).build();
        when(deviceClient.getDevicesByIds(anyList())).thenReturn(List.of(device));

        usageService.aggregateDeviceEnergyUsage();

        verifyNoInteractions(userClient);
    }

    // fetchAlertableUsers: catch + filter alerting + forEach warn
    @Test
    void AggregateDeviceEnergyUsage_ShouldIgnoreAlerts_IfUserClientFails() {
        FluxRecord record = recordWith("555", 500.0);
        FluxTable table = tableWith(record);

        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of(table));

        DeviceDto device = DeviceDto.builder().id(555L).userId(99L).build();
        when(deviceClient.getDevicesByIds(anyList())).thenReturn(List.of(device));
        when(userClient.getUsersByIds(anyList())).thenThrow(new RuntimeException("boom"));

        usageService.aggregateDeviceEnergyUsage();

        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void AggregateDeviceEnergyUsage_ShouldFilterOutUser_WithDisabledAlerting() {
        FluxRecord record = recordWith("555", 500.0);
        FluxTable table = tableWith(record);

        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of(table));

        DeviceDto device = DeviceDto.builder().id(555L).userId(99L).build();
        when(deviceClient.getDevicesByIds(anyList())).thenReturn(List.of(device));

        UserDto user = new UserDto(99L, "User", "Test", "user@test.com", "123 Street", false, 100.0);
        when(userClient.getUsersByIds(anyList())).thenReturn(List.of(user));

        usageService.aggregateDeviceEnergyUsage();

        verifyNoInteractions(kafkaTemplate); // Triggers the 'warn: not found/disabled' branch inside the forEach loop
    }

    // evaluateThresholdsAndAlert: else branch (threshold)
    @Test
    void AggregateDeviceEnergyUsage_ShouldNotPublishAlert_IfWithinThreshold() {
        FluxRecord record = recordWith("555", 50.0);
        FluxTable table = tableWith(record);

        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of(table));

        DeviceDto device = DeviceDto.builder().id(555L).userId(99L).build();
        when(deviceClient.getDevicesByIds(anyList())).thenReturn(List.of(device));

        UserDto user = new UserDto(99L, "John", "Doe", "user@test.com", "456 Street", true, 100.0);
        when(userClient.getUsersByIds(anyList())).thenReturn(List.of(user));

        usageService.aggregateDeviceEnergyUsage();

        verify(kafkaTemplate, never()).send(anyString(), any());
    }

    @Test
    void AggregateDeviceEnergyUsage_ShouldPublishAlert_IfExceedsThreshold() {
        FluxRecord record = recordWith("555", 500.0);
        FluxTable table = tableWith(record);

        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of(table));

        DeviceDto device = DeviceDto.builder().id(555L).userId(99L).build();
        when(deviceClient.getDevicesByIds(anyList())).thenReturn(List.of(device));

        UserDto user = new UserDto(99L, "Miguel", "Test", "user@test.com", "789 Street", true, 100.0);
        when(userClient.getUsersByIds(anyList())).thenReturn(List.of(user));

        usageService.aggregateDeviceEnergyUsage();

        verify(kafkaTemplate).send(eq("energy-alerts"), any(AlertingEvent.class));
    }

    // getXDaysUsageForUser: devices.isEmpty() + catch
    @Test
    void GetXDaysUsageForUser_ShouldReturnEmpty_IfNoDevicesFound() {
        when(deviceClient.getAllDevicesForUser(42L)).thenReturn(List.of());

        UsageDto result = usageService.getXDaysUsageForUser(42L, 3);

        assertThat(result.userId()).isEqualTo(42L);
        assertThat(result.devices()).isEmpty();
        verifyNoInteractions(influxDBClient);
    }

    @Test
    void GetXDaysUsageForUser_ShouldReturnEmpty_IfInfluxFails() {
        DeviceDto device = DeviceDto.builder().id(101L).userId(42L).build();
        when(deviceClient.getAllDevicesForUser(42L)).thenReturn(List.of(device));
        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenThrow(new RuntimeException("influx down"));

        UsageDto result = usageService.getXDaysUsageForUser(42L, 3);

        assertThat(result.devices()).isEmpty();
    }

    // accumulateEnergy: deviceId null + NumberFormatException
    @Test
    void GetXDaysUsageForUser_ShouldIgnoreRecord_WithInvalidDeviceId() {
        DeviceDto device = DeviceDto.builder().id(101L).userId(42L).build();
        when(deviceClient.getAllDevicesForUser(42L)).thenReturn(List.of(device));

        FluxRecord record = recordWith("not-number", 20.0);
        FluxTable table = tableWith(record);

        when(influxDBClient.getQueryApi()).thenReturn(queryApi);
        when(queryApi.query(anyString(), anyString())).thenReturn(List.of(table));

        UsageDto result = usageService.getXDaysUsageForUser(42L, 3);

        assertThat(result.devices().getFirst().energyConsumed()).isEqualTo(0.0);
    }

    // energyUsageEvent
    @Test
    void EnergyUsageEvent_ShouldWritePointToInflux() {
        when(influxDBClient.getWriteApiBlocking()).thenReturn(writeApiBlocking);

        usageService.energyUsageEvent(new EnergyUsageEvent(555L, 100.0, Instant.now()));

        verify(writeApiBlocking).writePoint(eq("test-bucket"), eq("test-org"), any());
    }

}
