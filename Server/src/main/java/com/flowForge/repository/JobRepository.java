package com.flowForge.repository;

import com.flowForge.entity.model.EmailJob;
import com.flowForge.entity.model.Job;
import org.hibernate.internal.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;


@Repository
public interface JobRepository extends JpaRepository<Job, UUID> {

    @EntityGraph(attributePaths = {"user"})
    public List<Job> findAll();

    @EntityGraph(attributePaths = {"user"})
    public Job getJobById(UUID id);

    @EntityGraph(attributePaths = {
            "user",
            "sendTo",
            "cc",
            "bcc"
    })
    public EmailJob findEmailJobById(UUID id);

    @EntityGraph(attributePaths = {"user"})
    public List<Job> findByUserId(UUID userId);

    @Override
    @EntityGraph(attributePaths = {"user"})
    public Job save(Job job);
}
