package com.motobayi.catalog.application.port;

import com.motobayi.catalog.domain.Part;
import com.motobayi.catalog.domain.PartGroup;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface PartRepository {

    PageResult<Part> search(PartSearch criteria, PageQuery page);

    Optional<Part> findById(UUID id);

    List<Part> findAllById(Collection<UUID> ids);

    boolean codeExists(UUID distributorId, String code);

    void save(Part part);

    List<PartGroup> findGroups(Set<UUID> distributorIdsOrNull);

    List<PartGroup> findGroupsById(Collection<UUID> ids);

    Optional<PartGroup> findGroup(UUID id);

    boolean groupCodeExists(UUID distributorId, String code);

    void save(PartGroup group);

    /**
     * Parça arama ölçütleri; boş alanlar filtre uygulamaz.
     *
     * @param distributorIdsOrNull kiracı kapsamı (null = platform, kısıtsız)
     * @param modelId              bu modele uyan parçalar (evrensel parçalar dahil)
     */
    record PartSearch(Set<UUID> distributorIdsOrNull, String text, UUID groupId, UUID modelId, Boolean active) {
    }
}
