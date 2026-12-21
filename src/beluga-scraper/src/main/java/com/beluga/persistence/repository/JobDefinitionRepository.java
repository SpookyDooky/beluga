package com.beluga.persistence.repository;

import com.beluga.model.job_definition.JobDefinition;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface JobDefinitionRepository extends CrudRepository<JobDefinition, Long> {

    @Override
    List<JobDefinition> findAll();

    boolean existsByName(String name);

    /**
     * Finds a {@link JobDefinition} and locks its row until the transaction ends.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select jobDefinition from JobDefinition jobDefinition where jobDefinition.id = :id")
    Optional<JobDefinition> findAndLockByIdForUpdate(@Param("id") Long id);

    void deleteByName(String name);

    Page<JobDefinition> findAll(Pageable pageable);
}

