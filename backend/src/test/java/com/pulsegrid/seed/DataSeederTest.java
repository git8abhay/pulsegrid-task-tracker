package com.pulsegrid.seed;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.repository.AlertDismissalRepository;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskCommentMentionRepository;
import com.pulsegrid.repository.TaskDependencyRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.TaskTimeEntryRepository;
import com.pulsegrid.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataSeederTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskAssigneeRepository taskAssigneeRepository;
    @Mock
    private TaskDependencyRepository taskDependencyRepository;
    @Mock
    private TaskActivityLogRepository taskActivityLogRepository;
    @Mock
    private TaskCommentMentionRepository taskCommentMentionRepository;
    @Mock
    private TaskTimeEntryRepository taskTimeEntryRepository;
    @Mock
    private AlertDismissalRepository alertDismissalRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private DataSeeder dataSeeder;

    @Test
    void skipsSeedingWhenCurrentUsersAlreadyExist() {
        when(userRepository.count()).thenReturn(6L);
        when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);

        dataSeeder.run();

        verifyNoInteractions(projectRepository, taskRepository, passwordEncoder, alertDismissalRepository);
    }

    @Test
    void seedsUsersProjectsAndTasksWhenDatabaseIsEmpty() {
        when(userRepository.count()).thenReturn(0L);
        stubSeedPersistence();

        dataSeeder.run();

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository, times(6)).save(userCaptor.capture());
        List<String> seededEmails = userCaptor.getAllValues().stream().map(User::getEmail).toList();
        assertThat(seededEmails).containsExactly(
                "abhay@pulsegrid.io",
                "yash@pulsegrid.io",
                "aditi@pulsegrid.io",
                "aaditya@pulsegrid.io",
                "vishu@pulsegrid.io",
                "snehil@pulsegrid.io"
        );
        verify(projectRepository, times(4)).save(any(Project.class));
        verify(taskRepository, times(22)).save(any(Task.class));
    }

    @Test
    void resetsStaleDemoDatasetAndReseedsWhenObsoleteDemoEmailsExist() {
        when(userRepository.count()).thenReturn(5L);
        when(userRepository.existsByEmailIgnoreCase("manager@pulsegrid.io")).thenReturn(true);
        Query deleteLogsQuery = mock(Query.class);
        when(entityManager.createQuery("delete from TaskActivityLog")).thenReturn(deleteLogsQuery);
        stubSeedPersistence();

        dataSeeder.run();

        verify(alertDismissalRepository).deleteAllInBatch();
        verify(taskCommentMentionRepository).deleteAllInBatch();
        verify(taskTimeEntryRepository).deleteAllInBatch();
        verify(deleteLogsQuery).executeUpdate();
        verify(taskDependencyRepository).deleteAllInBatch();
        verify(taskAssigneeRepository).deleteAllInBatch();
        verify(taskRepository).deleteAllInBatch();
        verify(projectMemberRepository).deleteAllInBatch();
        verify(projectRepository).deleteAllInBatch();
        verify(userRepository).deleteAllInBatch();
        verify(entityManager).flush();
        verify(entityManager).clear();
        verify(userRepository, times(6)).save(any(User.class));
        verify(projectRepository, times(4)).save(any(Project.class));
        verify(taskRepository, times(22)).save(any(Task.class));
    }

    private void stubSeedPersistence() {
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
            Task t = inv.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });
    }
}
