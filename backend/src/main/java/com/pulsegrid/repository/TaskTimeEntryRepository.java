package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.TaskTimeEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Persistence gateway for {@link TaskTimeEntry} records.
 */
public interface TaskTimeEntryRepository extends JpaRepository<TaskTimeEntry, UUID> {

    @Query("""
            select te from TaskTimeEntry te
            join fetch te.user
            where te.task.id = :taskId
            order by te.loggedAt asc
            """)
    List<TaskTimeEntry> findByTaskIdWithUserOrderByLoggedAtAsc(@Param("taskId") UUID taskId);

    @Query("select coalesce(sum(te.hours), 0) from TaskTimeEntry te where te.task.id = :taskId")
    BigDecimal sumHoursByTaskId(@Param("taskId") UUID taskId);

    @Query("""
            select te.task.id, coalesce(sum(te.hours), 0)
            from TaskTimeEntry te
            where te.task.id in :taskIds
            group by te.task.id
            """)
    List<Object[]> sumHoursByTaskIds(@Param("taskIds") Collection<UUID> taskIds);

    @Modifying
    @Query("delete from TaskTimeEntry te where te.task.id = :taskId")
    void deleteByTaskId(@Param("taskId") UUID taskId);

    @Modifying
    @Query("delete from TaskTimeEntry te where te.user.id = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
