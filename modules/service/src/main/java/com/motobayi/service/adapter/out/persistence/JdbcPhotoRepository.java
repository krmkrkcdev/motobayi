package com.motobayi.service.adapter.out.persistence;

import com.motobayi.service.application.port.PhotoRepository;
import com.motobayi.service.domain.WorkOrderPhoto;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JdbcPhotoRepository implements PhotoRepository {

    private static final RowMapper<WorkOrderPhoto> ROW = (rs, n) -> new WorkOrderPhoto(
            rs.getObject("id", UUID.class), rs.getObject("work_order_id", UUID.class), rs.getString("object_key"),
            rs.getString("content_type"), rs.getLong("size_bytes"), rs.getString("caption"),
            rs.getObject("uploaded_by", UUID.class), rs.getString("uploaded_by_name"), rs.getTimestamp("uploaded_at").toInstant());

    private final JdbcClient jdbc;

    JdbcPhotoRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<WorkOrderPhoto> findByWorkOrder(UUID workOrderId) {
        return jdbc.sql("select * from work_order_photo where work_order_id = :wo order by uploaded_at")
                .param("wo", workOrderId).query(ROW).list();
    }

    @Override
    public Optional<WorkOrderPhoto> findById(UUID id) {
        return jdbc.sql("select * from work_order_photo where id = :id").param("id", id).query(ROW).optional();
    }

    @Override
    public int count(UUID workOrderId) {
        return jdbc.sql("select count(*) from work_order_photo where work_order_id = :wo").param("wo", workOrderId)
                .query(Integer.class).single();
    }

    @Override
    public void insert(WorkOrderPhoto p) {
        jdbc.sql("""
                        insert into work_order_photo (id, work_order_id, object_key, content_type, size_bytes, caption,
                                                      uploaded_by, uploaded_by_name, uploaded_at)
                        values (:id, :wo, :key, :type, :size, :caption, :by, :byName, :at)""")
                .param("id", p.id()).param("wo", p.workOrderId()).param("key", p.objectKey()).param("type", p.contentType())
                .param("size", p.sizeBytes()).param("caption", p.caption()).param("by", p.uploadedBy())
                .param("byName", p.uploadedByName()).param("at", Timestamp.from(p.uploadedAt()))
                .update();
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("delete from work_order_photo where id = :id").param("id", id).update();
    }
}
