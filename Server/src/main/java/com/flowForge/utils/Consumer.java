package com.flowForge.utils;// Service user: flowforge-app (download ca.pem file)
import java.time.Duration;
import java.util.Arrays;
import java.util.Properties;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;

public final class Consumer {
    public static void main(String[] args) {
        Properties props = new Properties();
        props.setProperty("bootstrap.servers", "kafka-261341e9-aashupatel369727-d5c8.b.aivencloud.com:20765");
        props.setProperty("security.protocol", "SASL_SSL");
        // Note: When running in an IDE, you may need to specify
        // the full path to certificate files
        // Example: props.setProperty("ssl.truststore.location", "D:\Programming\SPRING\flow_forge\Server\ca.pem");
        props.setProperty("ssl.truststore.location", "ca.pem");
        props.setProperty("ssl.truststore.type", "PEM");
        props.setProperty("sasl.mechanism", "SCRAM-SHA-256");
        props.setProperty("sasl.jaas.config", "org.apache.kafka.common.security.scram.ScramLoginModule required username=\"avnadmin\" password=\"AVNS_n84GhzjnyIlBPj05q6g\";");
        props.setProperty("group.id", "process-email-job-consumer");
        props.setProperty("auto.offset.reset", "earliest");
        props.setProperty("key.deserializer", StringDeserializer.class.getName());
        props.setProperty("value.deserializer", StringDeserializer.class.getName());

        KafkaConsumer<String, String> consumer = new KafkaConsumer<String, String>(props);

        consumer.subscribe(Arrays.asList("process-email-job"));

        try {
            while (true) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(1000));
                for (ConsumerRecord<String, String> record : records) {
                    System.out.printf("Consumed: key=%s, value=%s from topic process-email-job%n", record.key(), record.value());
                }
            }

        } finally {
            consumer.close();
        }
    }
}