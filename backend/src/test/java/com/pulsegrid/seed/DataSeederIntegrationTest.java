package com.pulsegrid.seed;

import com.pulsegrid.domain.entity.AlertDismissal;
import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.ProjectMemberId;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.repository.AlertDismissalRepository;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DataSeederIntegrationTest {

    @Autowired
    private DataSeeder dataSeeder;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ProjectRepository projectRepository;
    @Autowired
    private ProjectMemberRepository projectMemberRepository;
    @Autowired
    private TaskRepository taskRepository;
    @Autowired
    private TaskAssigneeRepository taskAssigneeRepository;
    @Autowired
    private TaskActivityLogRepository taskActivityLogRepository;
    @Autowired
    private AlertDismissalRepository alertDismissalRepository;

    @Test
    @Transactional
    void resetsObsoleteDemoRowsWithDependentTasksAndLogsWithoutForeignKeyErrors() {
        User oldManager = userRepository.save(User.builder()
                .email("old-check@temp.local")
                .passwordHash("hash")
                .fullName("Temp")
                .role(Role.MANAGER)
                .avatarColor("#111111")
                .build());
        assertThat(oldManager.getId()).isNotNull();

        // Simulate a database holding obsolete demo users with dependent project/task/log/dismissal rows
        User staleManager = userRepository.save(User.builder()
                .email("manager@pulsegrid.io")
                .passwordHash("hash")
                .fullName("Aarav Mehta")
                .role(Role.MANAGER)
                .avatarColor("#4F46E5")
                .build());
        Project staleProject = projectRepository.save(Project.builder()
                .projectKey("OLD-DEMO")
                .name("Stale Demo Project")
                .owner(staleManager)
                .build());
        projectMemberRepository.save(ProjectMember.builder()
                .id(new ProjectMemberId(staleProject.getId(), staleManager.getId()))
                .project(staleProject)
                .user(staleManager)
                .build());
        Task staleTask = taskRepository.save(Task.builder()
                .taskKey("OLD-DEMO-1")
                .project(staleProject)
                .title("Stale demo task")
                .status(TaskStatus.IN_PROGRESS)
                .priority(TaskPriority.HIGH)
                .dueDate(LocalDate.now(ZoneOffset.UTC).minusDays(2))
                .build());
        taskAssigneeRepository.save(TaskAssignee.builder()
                .id(new TaskAssigneeId(staleTask.getId(), staleManager.getId()))
                .task(staleTask)
                .user(staleManager)
                .build());
        taskActivityLogRepository.save(TaskActivityLog.builder()
                .task(staleTask)
                .actor(staleManager)
                .eventType(ActivityEventType.CREATED)
                .newValue("Stale demo task")
                .createdAt(Instant.now())
                .build());
        alertDismissalRepository.save(AlertDismissal.builder()
                .task(staleTask)
                .user(staleManager)
                .dismissedForDueDate(LocalDate.now(ZoneOffset.UTC).minusDays(2))
                .build());

        dataSeeder.run();

        assertThat(userRepository.count()).isEqualTo(6L);
        assertThat(userRepository.existsByEmailIgnoreCase("manager@pulsegrid.io")).isFalse();
        assertThat(userRepository.existsByEmailIgnoreCase("priya@pulsegrid.io")).isFalse();
        assertThat(userRepository.existsByEmailIgnoreCase("abhay@pulsegrid.io")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCase("yash@pulsegrid.io")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCase("aditi@pulsegrid.io")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCase("aaditya@pulsegrid.io")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCase("vishu@pulsegrid.io")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCase("snehil@pulsegrid.io")).isTrue();
        assertThat(projectRepository.count()).isEqualTo(4L);
        assertThat(taskRepository.count()).isEqualTo(22L);
    }
}
