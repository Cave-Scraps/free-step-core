package com.cavescraps.fscore.luggage.repository;

import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.Stage;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerAcknowledgmentRepository extends JpaRepository<CustomerAcknowledgment, UUID> {

    Optional<CustomerAcknowledgment> findByAssignment_IdAndStageAndQuoteVersion(
            UUID assignmentId,
            Stage stage,
            long quoteVersion
    );

    Optional<CustomerAcknowledgment> findFirstByAssignment_IdAndStageOrderByQuoteVersionDesc(
            UUID assignmentId,
            Stage stage
    );
}
