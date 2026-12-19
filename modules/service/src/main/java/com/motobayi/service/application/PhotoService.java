package com.motobayi.service.application;

import com.motobayi.service.application.port.PhotoRepository;
import com.motobayi.service.application.port.PhotoStorage;
import com.motobayi.service.application.port.WorkOrderRepository;
import com.motobayi.service.domain.ImageFormat;
import com.motobayi.service.domain.ServiceScope;
import com.motobayi.service.domain.WorkOrder;
import com.motobayi.service.domain.WorkOrderPhoto;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * İş emri fotoğrafları. Dosya nesne deposunda (MinIO / S3), bilgisi veritabanında.
 * İki ayrı sistem tek transaction'a giremez; sıralama tutarsızlığı en zararsız yöne çeker:
 * <ul>
 *   <li>Eklerken önce dosya yazılır, sonra kayıt. Kayıt başarısız olursa dosya silinir; o da başarısız olursa
 *       geride sahipsiz bir dosya kalır (zararsız, temizlenebilir). Tersi, kaydı olup dosyası olmayan kırık fotoğraf olurdu.</li>
 *   <li>Silerken önce kayıt silinir; dosya ancak transaction başarıyla bittikten sonra silinir.</li>
 * </ul>
 */
@Service
public class PhotoService {

    static final Duration URL_VALIDITY = Duration.ofMinutes(10);

    private final PhotoRepository photos;
    private final PhotoStorage storage;
    private final WorkOrderRepository workOrders;
    private final Clock clock;

    public PhotoService(PhotoRepository photos, PhotoStorage storage, WorkOrderRepository workOrders, Clock clock) {
        this.photos = photos;
        this.storage = storage;
        this.workOrders = workOrders;
        this.clock = clock;
    }

    public record PhotoView(WorkOrderPhoto photo, URI url) {
    }

    /** Fotoğrafları görebilen herkes (distribütör dahil: garanti kanıtıdır) kısa süreli adresle görür. */
    @Transactional(readOnly = true)
    public List<PhotoView> list(ServiceScope scope, UUID workOrderId) {
        WorkOrder wo = load(workOrderId);
        scope.requireCanView(wo);
        return photos.findByWorkOrder(workOrderId).stream()
                .map(p -> new PhotoView(p, storage.temporaryUrl(p.objectKey(), URL_VALIDITY))).toList();
    }

    @Transactional
    public PhotoView add(ServiceScope scope, UUID userId, String userName, UUID workOrderId, byte[] content, String caption) {
        WorkOrder wo = load(workOrderId);
        scope.requireCanView(wo);
        scope.requireDealerOwner(wo.dealerId());
        wo.requirePhotoAddable();
        if (photos.count(workOrderId) >= ImageFormat.MAX_PER_WORK_ORDER) {
            throw new DomainException("photo.limit", "Bir iş emrine en fazla %d fotoğraf eklenebilir".formatted(ImageFormat.MAX_PER_WORK_ORDER));
        }
        ImageFormat format = ImageFormat.detect(content);
        UUID id = UUID.randomUUID();
        String key = "work-orders/%s/%s.%s".formatted(workOrderId, id, format.extension());
        WorkOrderPhoto photo = new WorkOrderPhoto(id, workOrderId, key, format.contentType(), content.length,
                caption == null || caption.isBlank() ? null : caption.trim(), userId, userName, clock.instant());

        storage.put(key, content, format.contentType());
        try {
            photos.insert(photo);
        } catch (RuntimeException e) {
            deleteQuietly(key);
            throw e;
        }
        return new PhotoView(photo, storage.temporaryUrl(key, URL_VALIDITY));
    }

    @Transactional
    public void remove(ServiceScope scope, UUID workOrderId, UUID photoId) {
        WorkOrder wo = load(workOrderId);
        scope.requireCanView(wo);
        scope.requireDealerOwner(wo.dealerId());
        wo.requirePhotoRemovable();
        WorkOrderPhoto photo = photos.findById(photoId).filter(p -> p.workOrderId().equals(workOrderId))
                .orElseThrow(() -> new NotFoundException("photo", photoId));
        photos.delete(photoId);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteQuietly(photo.objectKey());
            }
        });
    }

    private void deleteQuietly(String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException ignored) {
            // Sahipsiz dosya kalır; kullanıcı işlemi bundan etkilenmemeli.
        }
    }

    private WorkOrder load(UUID id) {
        return workOrders.findById(id).orElseThrow(() -> new NotFoundException("work-order", id));
    }
}
