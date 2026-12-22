package com.cavescrapes.fscore.delivery.repository;

import com.cavescrapes.fscore.delivery.entity.DeliveryException;
import com.cavescrapes.fscore.delivery.entity.DeliveryException.EscalationStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryExceptionRepository extends JpaRepository<DeliveryException, UUID> {

    List<DeliveryException> findAllByEscalationStatusOrderByReportedAtAsc(EscalationStatus escalationStatus);
}
