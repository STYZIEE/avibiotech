package com.example.avibiotech.config;

import com.example.avibiotech.service.AlertService;
import com.example.avibiotech.model.TelemetryRecord;
import com.example.avibiotech.service.TelemetryRepository;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.core.MessageProducer;
import org.springframework.integration.mqtt.core.DefaultMqttPahoClientFactory;
import org.springframework.integration.mqtt.core.MqttPahoClientFactory;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Configuration
public class MqttConsumerConfig {

    @Value("${mqtt.broker.url}")
    private String brokerUrl;

    @Autowired(required = false)
    private AlertService alertService;

    @Autowired
    private TelemetryRepository telemetryRepository;

    private static final Map<String, Map<String, String>> allNodesTelemetry = new ConcurrentHashMap<>();
    public  static final Map<String, String> liveTelemetry = new ConcurrentHashMap<>();

    static {
        liveTelemetry.put("temperature", "0.0");
        liveTelemetry.put("humidity",    "0.0");
        liveTelemetry.put("gas",         "0");
        ensureNodeInLiveTelemetry("ESP32-01");
    }

    private MqttPahoMessageDrivenChannelAdapter adapterRef;

    public static void ensureNodeInLiveTelemetry(String nodeId) {
        allNodesTelemetry.computeIfAbsent(nodeId, k -> {
            Map<String, String> m = new ConcurrentHashMap<>();
            m.put("temperature", "0.0");
            m.put("humidity",    "0.0");
            m.put("gas",         "0");
            return m;
        });
    }

    public static boolean hasLiveTelemetry(String nodeId) {
        Map<String, String> d = allNodesTelemetry.get(nodeId);
        if (d == null) return false;
        return !d.get("temperature").equals("0.0")
            || !d.get("humidity").equals("0.0")
            || !d.get("gas").equals("0");
    }

    public static Map<String, String> getTelemetryForNode(String nodeId) {
        return allNodesTelemetry.getOrDefault(nodeId, new ConcurrentHashMap<>());
    }

    public static Map<String, Map<String, String>> getAllNodesTelemetry() {
        return allNodesTelemetry;
    }

    public void subscribeToTopic(String topic) {
        if (adapterRef == null) return;
        try { adapterRef.addTopic(topic); System.out.println("[MQTT] Subscribed: " + topic); }
        catch (Exception e) { /* already subscribed */ }
    }

    @Bean
    public MqttPahoClientFactory mqttClientFactory() {
        DefaultMqttPahoClientFactory factory = new DefaultMqttPahoClientFactory();
        MqttConnectOptions opts = new MqttConnectOptions();
        opts.setServerURIs(new String[]{ brokerUrl });
        opts.setAutomaticReconnect(true);
        opts.setCleanSession(true);
        opts.setConnectionTimeout(10);
        opts.setKeepAliveInterval(30);
        factory.setConnectionOptions(opts);
        return factory;
    }

    @Bean
    public MessageChannel mqttInputChannel() { return new DirectChannel(); }

    @Bean
    public MessageProducer inboundChannelAdapter() {
        MqttPahoMessageDrivenChannelAdapter adapter =
                new MqttPahoMessageDrivenChannelAdapter(
                        "avibiotech-" + System.currentTimeMillis(),
                        mqttClientFactory(), "avibiotech/node1/#");
        adapter.setCompletionTimeout(10000);
        adapter.setConverter(new DefaultPahoMessageConverter());
        adapter.setOutputChannel(mqttInputChannel());
        this.adapterRef = adapter;
        return adapter;
    }

    @Bean
    public MessageHandler mqttMessageHandler() {
        return message -> {
            String topic   = message.getHeaders().get("mqtt_receivedTopic", String.class);
            String payload = message.getPayload().toString().trim();
            if (topic == null || payload.isEmpty()) return;

            String[] parts = topic.split("/");
            if (parts.length < 3) return;

            String topicSegment = parts[1];
            String metricType   = parts[2];
            String nodeId       = resolveNodeId(topicSegment);

            ensureNodeInLiveTelemetry(nodeId);
            allNodesTelemetry.get(nodeId).put(metricType, payload);
            if ("node1".equals(topicSegment)) liveTelemetry.put(metricType, payload);

            // ── Handle status topic (e.g. avibiotech/node01/status = "ONLINE") ─
            if ("status".equals(metricType)) {
                System.out.println("[MQTT] Status: " + nodeId + " → " + payload);
                // Update live telemetry so dashboard shows node as ONLINE
                allNodesTelemetry.get(nodeId).put("status", payload);
                // Save to SQLite for Firebase sync
                try {
                    TelemetryRecord statusRecord = new TelemetryRecord(
                        nodeId, payload, System.currentTimeMillis());
                    telemetryRepository.save(statusRecord);
                } catch (Exception e) {
                    System.err.println("[MQTT] Status save error: " + e.getMessage());
                }
                return; // status is not numeric — skip alert evaluation
            }

            // ── Numeric sensor reading ────────────────────────────────────
            double numValue;
            try { numValue = Double.parseDouble(payload); }
            catch (NumberFormatException e) {
                System.err.println("[MQTT] Non-numeric payload on " + topic + ": " + payload);
                return;
            }

            // ── Compute sensor status (SAFE / WARNING / CRITICAL) ────────
            String sensorStatus = "SAFE";
            if (alertService != null) {
                sensorStatus = alertService.getSensorStatus(metricType, numValue);
                // Also evaluate and create alert if threshold exceeded
                alertService.evaluateAndAlert(nodeId, metricType, numValue);
            }

            // ── Save to SQLite buffer with status (synced to Firebase every 30s) ──
            try {
                TelemetryRecord record = new TelemetryRecord(
                    nodeId, metricType, numValue, sensorStatus,
                    System.currentTimeMillis());
                telemetryRepository.save(record);
            } catch (Exception e) {
                System.err.println("[MQTT] Local save error: " + e.getMessage());
            }
        };
    }

    private String resolveNodeId(String topicSegment) {
        if (topicSegment.matches("node(\\d+)")) {
            return String.format("ESP32-%02d", Integer.parseInt(topicSegment.replaceAll("[^0-9]", "")));
        }
        return topicSegment.toUpperCase();
    }
}
