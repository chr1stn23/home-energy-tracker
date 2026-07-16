package com.chrisdev.usage_service.service;

import com.chrisdev.kafka.event.AlertingEvent;
import com.chrisdev.kafka.event.EnergyUsageEvent;
import com.chrisdev.usage_service.client.DeviceClient;
import com.chrisdev.usage_service.client.UserClient;
import com.chrisdev.usage_service.dto.DeviceDto;
import com.chrisdev.usage_service.dto.UsageDto;
import com.chrisdev.usage_service.dto.UserDto;
import com.chrisdev.usage_service.model.DeviceEnergy;
import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.QueryApi;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;
import com.influxdb.query.FluxRecord;
import com.influxdb.query.FluxTable;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class UsageService {

    private static final String ENERGY_MEASUREMENT = "energy_usage";
    private static final String ENERGY_FIELD = "energyConsumed";
    private static final String DEVICE_TAG = "deviceId";
    private static final String ALERT_TOPIC = "energy-alerts";
    private static final Duration AGGREGATION_WINDOW = Duration.ofHours(1);
    private static final String ALERT_MESSAGE = "Energy consumption threshold exceeded!";

    private final InfluxDBClient influxDBClient;
    private final DeviceClient deviceClient;
    private final UserClient userClient;
    private final KafkaTemplate<String, AlertingEvent> kafkaTemplate;

    @Value("${influx.bucket}")
    private String influxBucket;
    @Value("${influx.org}")
    private String influxOrg;

    public UsageService(InfluxDBClient influxDBClient, DeviceClient deviceClient, UserClient userClient,
            KafkaTemplate<String, AlertingEvent> kafkaTemplate) {
        this.influxDBClient = influxDBClient;
        this.deviceClient = deviceClient;
        this.userClient = userClient;
        this.kafkaTemplate = kafkaTemplate;
    }

    @KafkaListener(topics = "energy-usage", groupId = "usage-service")
    public void energyUsageEvent(EnergyUsageEvent energyUsageEvent) {
        Point point = Point.measurement(ENERGY_MEASUREMENT)
                .addTag(DEVICE_TAG, String.valueOf(energyUsageEvent.deviceId()))
                .addField(ENERGY_FIELD, energyUsageEvent.energyConsumed())
                .time(energyUsageEvent.timestamp(), WritePrecision.MS);
        influxDBClient.getWriteApiBlocking().writePoint(influxBucket, influxOrg, point);
    }

    // Established every 10 seconds only for testing purposes
    @Scheduled(cron = "*/10 * * * * *")
    public void aggregateDeviceEnergyUsage() {
        List<DeviceEnergy> deviceEnergies = queryDeviceEnergyLastHour();
        if (deviceEnergies.isEmpty()) {
            log.info("No energy usage data found for the past hour");
            return;
        }

        enrichWithUserIds(deviceEnergies);

        Map<Long, List<DeviceEnergy>> userDeviceEnergyMap = groupByUser(deviceEnergies);
        if (userDeviceEnergyMap.isEmpty()) {
            log.info("No device energy usage with a resolvable user to evaluate this cycle.");
            return;
        }

        Map<Long, UserDto> alertableUsers = fetchAlertableUsers(userDeviceEnergyMap.keySet());
        evaluateThresholdsAndAlert(userDeviceEnergyMap, alertableUsers);
    }

    /**
     * Queries InfluxDB for total energy consumed per device over the aggregation window.
     */
    private List<DeviceEnergy> queryDeviceEnergyLastHour() {
        Instant now = Instant.now();
        Instant windowStart = now.minus(AGGREGATION_WINDOW);

        String fluxQuery = buildAggregationQuery(windowStart, now);

        QueryApi queryApi = influxDBClient.getQueryApi();
        List<FluxTable> tables = queryApi.query(fluxQuery, influxOrg);

        List<DeviceEnergy> deviceEnergies = tables.stream()
                .flatMap(table -> table.getRecords().stream())
                .map(this::toDeviceEnergy)
                .flatMap(Optional::stream)
                .collect(Collectors.toList());
        log.info("Aggregated device energy over the past hour: {}", deviceEnergies);
        return deviceEnergies;
    }

    private String buildAggregationQuery(Instant start, Instant stop) {
        return String.format("""
                from (bucket: "%s")
                |> range(start: time(v: "%s"), stop: time(v: "%s"))
                |> filter(fn: (r) => r["_measurement"] == "%s")
                |> filter(fn: (r) => r["_field"] == "%s")
                |> group(columns: ["%s"])
                |> sum(column: "_value")
                """, influxBucket, start, stop, ENERGY_MEASUREMENT, ENERGY_FIELD, DEVICE_TAG);
    }

    private Optional<DeviceEnergy> toDeviceEnergy(FluxRecord record) {
        String deviceIdStr = (String) record.getValueByKey(DEVICE_TAG);
        if (deviceIdStr == null) {
            log.warn("Flux record missing deviceId tag, skipping: {}", record.getValues());
            return Optional.empty();
        }

        Object rawValue = record.getValueByKey("_value");
        double energyConsumed = rawValue instanceof Number number ? number.doubleValue() : 0.0;

        return Optional.of(DeviceEnergy.builder()
                .deviceId(Long.parseLong(deviceIdStr))
                .energyConsumed(energyConsumed)
                .build());
    }

    /**
     * Fetches all owning devices in a single batch call and attaches userId to each
     * DeviceEnergy. Entries whose device could not be resolved are removed.
     */
    private void enrichWithUserIds(List<DeviceEnergy> deviceEnergies) {
        List<Long> deviceIds = deviceEnergies.stream()
                .map(DeviceEnergy::getDeviceId)
                .distinct()
                .toList();

        Map<Long, DeviceDto> devicesById;
        try {
            devicesById = deviceClient.getDevicesByIds(deviceIds).stream()
                    .collect(Collectors.toMap(DeviceDto::id, d -> d));
        } catch (Exception e) {
            log.error("Failed to fetch devices batch for ids: {}", deviceIds, e);
            deviceEnergies.clear();
            return;
        }

        deviceEnergies.removeIf(deviceEnergy -> {
            DeviceDto device = devicesById.get(deviceEnergy.getDeviceId());
            if (device == null || device.userId() == null) {
                log.warn("Device not found or has no owner for ID: {}", deviceEnergy.getDeviceId());
                return true;
            }
            deviceEnergy.setUserId(device.userId());
            return false;
        });
    }

    private Map<Long, List<DeviceEnergy>> groupByUser(List<DeviceEnergy> deviceEnergies) {
        Map<Long, List<DeviceEnergy>> map = deviceEnergies.stream()
                .collect(Collectors.groupingBy(DeviceEnergy::getUserId));
        log.info("User-Device Energy Map: {}", map);
        return map;
    }

    /**
     * Fetches all candidate users in a single batch call and keeps only those with
     * alerting enabled
     */
    private Map<Long, UserDto> fetchAlertableUsers(Set<Long> userIds) {
        List<UserDto> users;
        try {
            users = userClient.getUsersByIds(List.copyOf(userIds));
        } catch (Exception e) {
            log.error("Failed to fetch users batch for ids: {}", userIds, e);
            return Map.of();
        }

        Map<Long, UserDto> alertableUsers = users.stream()
                .filter(user -> user.id() != null && user.alerting())
                .collect(Collectors.toMap(UserDto::id, u -> u));

        userIds.stream()
                .filter(id -> !alertableUsers.containsKey(id))
                .forEach(id -> log.warn("User not found or alerting disabled for ID: {}", id));

        log.info("Alertable Users: {}", alertableUsers.keySet());
        return alertableUsers;
    }

    private void evaluateThresholdsAndAlert(Map<Long, List<DeviceEnergy>> userDeviceEnergyMap,
            Map<Long, UserDto> alertableUsers) {
        for (Map.Entry<Long, UserDto> entry : alertableUsers.entrySet()) {
            Long userId = entry.getKey();
            UserDto user = entry.getValue();
            List<DeviceEnergy> devices = userDeviceEnergyMap.get(userId);

            double totalConsumption = devices.stream()
                    .mapToDouble(DeviceEnergy::getEnergyConsumed)
                    .sum();

            if (totalConsumption > user.energyAlertingThreshold()) {
                publishAlert(user, totalConsumption);
            } else {
                log.info("User ID {} is within the energy threshold! Total Consumption: {}, Threshold: {}", userId,
                        totalConsumption, user.energyAlertingThreshold());
            }
        }
    }

    private void publishAlert(UserDto user, double totalConsumption) {
        log.info("ALERT: User ID {} has exceeded the energy threshold! Total Consumption: {}, Threshold: {}", user.id(),
                totalConsumption, user.energyAlertingThreshold());

        AlertingEvent alertingEvent = AlertingEvent.builder()
                .userId(user.id())
                .message(ALERT_MESSAGE)
                .threshold(user.energyAlertingThreshold())
                .energyConsumed(totalConsumption)
                .email(user.email())
                .build();

        kafkaTemplate.send(ALERT_TOPIC, alertingEvent);
    }

    /**
     * Returns per-device energy usage for a user over the last X days.
     */
    public UsageDto getXDaysUsageForUser(Long userId, int days) {
        log.info("Getting usage for user ID {} for the last {} days", userId, days);
        List<DeviceDto> devices = deviceClient.getAllDevicesForUser(userId);
        if (devices.isEmpty()) {
            return emptyUsage(userId);
        }

        Map<Long, Double> energyByDevice;
        try {
            energyByDevice = queryEnergyByDeviceForUser(devices, days);
        } catch (Exception e) {
            log.error("Failed to query Influx for user {} usage over {} days: {}", userId, days, e.getMessage());
            return emptyUsage(userId);
        }

        log.info("Aggregated energy consumption for userId {}: {}", userId, energyByDevice);

        List<DeviceDto> devicesWithUsage = devices.stream()
                .map(device ->
                        withEnergyConsumed(device, energyByDevice.getOrDefault(device.id(), 0.0)))
                .toList();

        return UsageDto.builder()
                .userId(userId)
                .devices(devicesWithUsage)
                .build();
    }

    private Map<Long, Double> queryEnergyByDeviceForUser(List<DeviceDto> devices, int days) {
        Instant now = Instant.now();
        Instant start = now.minus(Duration.ofDays(days));

        String deviceFilter = buildDeviceIdFilter(devices);
        String fluxQuery = buildUserUsageQuery(start, now, deviceFilter);

        QueryApi queryApi = influxDBClient.getQueryApi();
        List<FluxTable> tables = queryApi.query(fluxQuery, influxOrg);

        Map<Long, Double> aggregateMap = new HashMap<>();
        for (FluxTable table : tables) {
            for (FluxRecord record : table.getRecords()) {
                accumulateEnergy(record, aggregateMap);
            }
        }

        return aggregateMap;
    }

    private String buildDeviceIdFilter(List<DeviceDto> devices) {
        return devices.stream()
                .map(DeviceDto::id)
                .filter(Objects::nonNull)
                .map(id -> String.format("r[\"%s\"] == \"%s\"", DEVICE_TAG, id))
                .collect(Collectors.joining(" or "));
    }

    private String buildUserUsageQuery(Instant start, Instant stop, String deviceFilter) {
        return String.format("""
                from(bucket: "%s")
                |> range(start: time(v: "%s"), stop: time(v: "%s"))
                |> filter(fn: (r) => r["_measurement"] == "%s")
                |> filter(fn: (r) => r["_field"] == "%s")
                |> filter(fn: (r) => %s)
                |> group(columns: ["%s"])
                |> sum(column: "_value")
                """, influxBucket, start, stop, ENERGY_MEASUREMENT, ENERGY_FIELD, deviceFilter, DEVICE_TAG);
    }

    private void accumulateEnergy(FluxRecord record, Map<Long, Double> aggregateMap) {
        Object deviceIdObj = record.getValueByKey(DEVICE_TAG);
        if (deviceIdObj == null) return;

        double energyConsumed = record.getValueByKey("_value") instanceof Number number
                ? number.doubleValue()
                : 0.0;

        try {
            Long deviceId = Long.parseLong(deviceIdObj.toString());
            aggregateMap.merge(deviceId, energyConsumed, Double::sum);
        } catch (NumberFormatException e) {
            log.warn("Failed to parse deviceId from flux record: {}", deviceIdObj);
        }
    }

    private DeviceDto withEnergyConsumed(DeviceDto device, double energyConsumed) {
        return DeviceDto.builder()
                .id(device.id())
                .name(device.name())
                .type(device.type())
                .location(device.location())
                .userId(device.userId())
                .energyConsumed(energyConsumed)
                .build();
    }

    private UsageDto emptyUsage(Long userId) {
        return UsageDto.builder()
                .userId(userId)
                .devices(List.of())
                .build();
    }
}
