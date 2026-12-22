package com.cavescrapes.fscore.store.repository;

import com.cavescrapes.fscore.store.entity.RegisteredStore;
import com.cavescrapes.fscore.store.entity.RegisteredStore.ApprovalStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegisteredStoreRepository extends JpaRepository<RegisteredStore, UUID> {

    List<RegisteredStore> findAllBySubmittedByUserIdOrderBySubmittedAtDesc(UUID submittedByUserId);

    List<RegisteredStore> findAllByApprovalStatusOrderByStoreNameAsc(ApprovalStatus approvalStatus);
}
