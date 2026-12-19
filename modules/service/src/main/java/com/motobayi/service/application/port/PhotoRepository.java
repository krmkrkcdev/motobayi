package com.motobayi.service.application.port;

import com.motobayi.service.domain.WorkOrderPhoto;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PhotoRepository {

    List<WorkOrderPhoto> findByWorkOrder(UUID workOrderId);

    Optional<WorkOrderPhoto> findById(UUID id);

    int count(UUID workOrderId);

    void insert(WorkOrderPhoto photo);

    void delete(UUID id);
}
