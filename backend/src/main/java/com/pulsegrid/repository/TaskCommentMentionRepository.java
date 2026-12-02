package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.TaskCommentMention;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Persistence gateway for {@link TaskCommentMention} notifications.
 */
public interface TaskCommentMentionRepository extends JpaRepository<TaskCommentMention, UUID> {

    @Query("""
            select m from TaskCommentMention m
            join fetch m.mentionedUser
            where m.task.id = :taskId
            order by m.createdAt asc
            """)
    List<TaskCommentMention> findByTaskIdWithMentionedUser(@Param("taskId") UUID taskId);

    @Query("""
            select m from TaskCommentMention m
            join fetch m.comment c
            join fetch c.actor
            join fetch m.task t
            join fetch t.project p
            where m.mentionedUser.id = :userId
              and m.dismissed = false
            order by m.createdAt desc
            """)
    List<TaskCommentMention> findUnreadByMentionedUserIdWithDetails(@Param("userId") UUID userId);

    @Modifying
    @Query("delete from TaskCommentMention m where m.task.id = :taskId")
    void deleteByTaskId(@Param("taskId") UUID taskId);

    @Modifying
    @Query("delete from TaskCommentMention m where m.mentionedUser.id = :userId")
    void deleteByMentionedUserId(@Param("userId") UUID userId);
}
