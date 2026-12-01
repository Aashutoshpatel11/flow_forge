package com.flowForge.service;

import com.flowForge.entity.model.EmailJob;
import com.flowForge.entity.model.Job;
import com.flowForge.enums.JobStatus;
import com.flowForge.enums.Status;
import com.flowForge.utils.EmailRenderer;
import com.resend.Resend;
import com.resend.core.exception.ResendException;
import com.resend.services.emails.model.CreateEmailOptions;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmailProcessingService {

    private static final Logger log = LoggerFactory.getLogger(EmailProcessingService.class);
    @Value("${spring.mail.username}")
    private String fromEmail;
    private final JavaMailSender mailSender;
    private final JobService jobService;
    private final EmailRenderer emailRenderer;

    @RetryableTopic(
            attempts = "3",
            backOff = @BackOff(
                    delay = 5000,
                    multiplier = 3.0,
                    maxDelay = 45000
            ),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = "process-email-job", groupId = "process-email-job-group")
    public void consume(String uuid) throws InterruptedException {
        log.info("Received email job: {}", uuid);

        EmailJob fetchedJob = jobService.getEmailJobById(UUID.fromString(uuid));

        if (fetchedJob.getId() == null) {
            return;
        }

        if (EnumSet.of(JobStatus.FAILED, JobStatus.CANCELLED, JobStatus.SUCCEEDED).contains(fetchedJob.getStatus())) {
            return;
        }

        fetchedJob.setStartedAt(LocalDateTime.now());
        fetchedJob.setStatus(JobStatus.PROCESSING);
        fetchedJob.setAttemptCount(fetchedJob.getAttemptCount()+1);
        fetchedJob = ( EmailJob ) jobService.updateJob(fetchedJob);
        log.info("Updated Job {}", fetchedJob.toString());
        try{
            sendMail(fetchedJob);
            fetchedJob.setCompletedAt(LocalDateTime.now());
            fetchedJob.setResult(Status.SUCCESS);
            fetchedJob.setStatus(JobStatus.SUCCEEDED);
            fetchedJob = (EmailJob) jobService.updateJob(fetchedJob);

            log.info("Email job completed successfully: {}", fetchedJob.getId());
        } catch (MessagingException | MailAuthenticationException | MailSendException e ) {
            log.error("Email delivery failed for job {}: {}", fetchedJob.getId(), e.getMessage());
            fetchedJob.setResult(Status.FAILURE);

            if (fetchedJob.getAttemptCount() >= fetchedJob.getMaxCount()) {
                log.error("Max attempt reached {}: {}", fetchedJob.getId(), e.getMessage());
                fetchedJob.setStatus(JobStatus.FAILED);
                fetchedJob.setErrorMessage("Max attempts reached: " + e.getMessage());
                jobService.updateJob(fetchedJob);
            } else {
                log.error("job sent for Retrying  {}: {}", fetchedJob.getId(), e.getMessage());
                fetchedJob.setStatus(JobStatus.RETRYING);
                fetchedJob.setErrorMessage(e.getMessage());
                jobService.updateJob(fetchedJob);
                throw new RuntimeException("Triggering Kafka retry", e);
            }
        }   catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public void sendMail( EmailJob currentJob ) throws MessagingException, MailAuthenticationException, MailSendException {

        log.info("Mail sending started...");

        MimeMessage message = mailSender.createMimeMessage();

        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setFrom(fromEmail);
        helper.setTo(currentJob.getSendTo().toArray(new String[0]));

        if (currentJob.getCc() != null && !currentJob.getCc().isEmpty()) {
            helper.setCc(currentJob.getCc().toArray(new String[0]));
        }
        if (currentJob.getBcc() != null && !currentJob.getBcc().isEmpty()) {
            helper.setBcc(currentJob.getBcc().toArray(new String[0]));
        }

        helper.setSubject(currentJob.getSubject());
        helper.setText(emailRenderer.renderWrapper(currentJob.getSubject(), currentJob.getBody()), true);

        mailSender.send(message);
        log.info("Mail sending End...");
    }
}