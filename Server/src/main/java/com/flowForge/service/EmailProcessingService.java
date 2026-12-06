
package com.flowForge.service;

import com.flowForge.entity.model.EmailJob;
import com.flowForge.enums.JobStatus;
import com.flowForge.enums.Status;
import com.flowForge.utils.EmailRenderer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class EmailProcessingService {

    private final JobService jobService;
    private final EmailRenderer emailRenderer;
    private final RestClient restClient;
    private final String senderEmail;

    public EmailProcessingService(
            JobService jobService,
            EmailRenderer emailRenderer,
            @Value("${sender.email}") String senderEmail,
            @Value("${brevo.mail.api.key}") String brevoApiKey
    ) {
        this.jobService = jobService;
        this.emailRenderer = emailRenderer;
        this.senderEmail = senderEmail;

        this.restClient = RestClient.builder()
                .baseUrl("https://api.brevo.com/v3")
                .defaultHeader("api-key", brevoApiKey)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    @RetryableTopic(
            attempts = "3",
            backOff = @BackOff(
                    delay = 5000,
                    multiplier = 3.0,
                    maxDelay = 45000
            ),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(
            topics = "process-email-job",
            groupId = "process-email-job-group"
    )
    public void consume(String uuid) {

        log.info("Received email job: {}", uuid);

        UUID jobId = UUID.fromString(uuid);

        EmailJob fetchedJob = jobService.getEmailJobById(jobId);

        if (fetchedJob == null || fetchedJob.getId() == null) {
            log.warn("Email job not found: {}", jobId);
            return;
        }

        if (EnumSet.of(
                JobStatus.FAILED,
                JobStatus.CANCELLED,
                JobStatus.SUCCEEDED
        ).contains(fetchedJob.getStatus())) {
            log.info("Skipping terminal job: {}", jobId);
            return;
        }

        fetchedJob.setStartedAt(LocalDateTime.now());
        fetchedJob.setStatus(JobStatus.PROCESSING);
        fetchedJob.setAttemptCount(fetchedJob.getAttemptCount() + 1);

        fetchedJob = (EmailJob) jobService.updateJob(fetchedJob);

        log.info("Processing email job: {}", jobId);

        try {

            sendEmail(fetchedJob);

            fetchedJob.setCompletedAt(LocalDateTime.now());
            fetchedJob.setResult(Status.SUCCESS);
            fetchedJob.setStatus(JobStatus.SUCCEEDED);
            fetchedJob.setErrorMessage(null);

            jobService.updateJob(fetchedJob);

            log.info("Email job completed successfully: {}", jobId);

        } catch (Exception e) {

            log.error(
                    "Email delivery failed for job {}: {}",
                    jobId,
                    e.getMessage(),
                    e
            );

            fetchedJob.setResult(Status.FAILURE);
            fetchedJob.setErrorMessage(e.getMessage());

            if (fetchedJob.getAttemptCount() >= fetchedJob.getMaxCount()) {

                fetchedJob.setStatus(JobStatus.FAILED);

                jobService.updateJob(fetchedJob);

                log.error("Maximum attempts reached for job: {}", jobId);

            } else {

                fetchedJob.setStatus(JobStatus.RETRYING);

                jobService.updateJob(fetchedJob);

                log.warn("Scheduling Kafka retry for job: {}", jobId);

                throw new RuntimeException(
                        "Triggering Kafka retry for job: " + jobId,
                        e
                );
            }
        }
    }

    public void sendEmail(EmailJob currentJob) {

        Map<String, Object> payload = new HashMap<>();

        payload.put("sender", Map.of("name", "FlowForge", "email", senderEmail));
        payload.put("to",currentJob.getSendTo().stream().map(email -> Map.of("email", email)).toList());
        payload.put("subject", currentJob.getSubject());
        payload.put("htmlContent", emailRenderer.renderWrapper(currentJob.getSubject(), currentJob.getBody()));

        if (currentJob.getCc() != null && !currentJob.getCc().isEmpty()) {
            payload.put("cc",currentJob.getCc().stream().map(email -> Map.of("email", email)).toList());
        }

        if (currentJob.getBcc() != null && !currentJob.getBcc().isEmpty()) {
            payload.put("bcc", currentJob.getBcc().stream()
                .map(email -> Map.of("email", email))
                .toList()
            );
        }

        restClient.post()
                .uri("/smtp/email")
                .body(payload)
                .retrieve()
                .toBodilessEntity();

        log.info("Email sent successfully to job recipients");
    }
}
