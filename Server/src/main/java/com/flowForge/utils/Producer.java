package com.flowForge.utils;// Service user: flowforge-app (download ca.pem file)
import java.util.Properties;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;

public final class Producer {
    public static void main(String[] args) {
        Properties props = new Properties();
        props.setProperty("bootstrap.servers", "kafka-261341e9-aashupatel369727-d5c8.b.aivencloud.com:20765");
        props.setProperty("security.protocol", "SASL_SSL");
        // Note: When running in an IDE, you may need to specify
        // the full path to certificate files
        // Example: props.setProperty("ssl.truststore.location", "/full/path/to/ca.pem");
        props.setProperty("ssl.truststore.location", "ca.pem");
        props.setProperty("ssl.truststore.type", "PEM");
        props.setProperty("sasl.mechanism", "SCRAM-SHA-256");
        props.setProperty("sasl.jaas.config", "org.apache.kafka.common.security.scram.ScramLoginModule required username=\"flowforge-app\" password=\"<redacted>\";");
        props.setProperty("key.serializer", StringSerializer.class.getName());
        props.setProperty("value.serializer", StringSerializer.class.getName());

        KafkaProducer<String, String> producer = new KafkaProducer<>(props);

        try {

            while (true) {

                String key = "hello";
                String value = "world";

                ProducerRecord<String, String> record = new ProducerRecord<String, String>("process-email-job", key, value);
                producer.send(record);

                System.out.printf("Produced: key=%s, value=%s into topic process-email-job%n", key, value);

                Thread.sleep(1000);
            }

        } catch (Exception ex) {
            System.out.println(ex);

        } finally {
            producer.flush();
            producer.close();
        }
    }
}