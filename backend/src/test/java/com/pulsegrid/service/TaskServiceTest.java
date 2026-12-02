package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.domain.service.TaskStateMachine;
import com.pulsegrid.dto.task.CreateTaskRequest;
import com.pulsegrid.dto.task.TaskDto;
import com.pulsegrid.dto.task.UpdateTaskRequest;
import com.pulsegrid.exception.DomainRuleException;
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
import com.pulsegrid.security.UserPrincipal;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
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
    private UserRepository userRepository;
    @Spy
    private TaskStateMachine taskStateMachine = new TaskStateMachine();
    @Mock
    private TaskActivityLogger activityLogger;
    @Mock
    private TaskDtoMapper taskDtoMapper;
    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private TaskService taskService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createTaskAllocatesSequentialKeyStartsInBacklogAndLogsCreatedAndAssigned() {
        UUID projectId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID assigneeId = UUID.randomUUID();

        Project project = Project.builder()
                .id(projectId)
                .projectKey("FIN")
                .name("FinTech")
                .taskSequence(2)
                .build();
        User actor = User.builder().id(actorId).fullName("Maya").role(Role.MANAGER).build();
        User member = User.builder().id(assigneeId).fullName("Dev").role(Role.MEMBER).build();

        when(projectRepository.findByIdForUpdate(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(actorId)).thenReturn(Optional.of(actor));
        when(userRepository.findById(assigneeId)).thenReturn(Optional.of(member));
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, assigneeId)).thenReturn(true);
        when(taskRepository.save(any(Task.class))).thenAnswer(invocation -> {
            Task t = invocation.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });
        TaskDto expectedDto = new TaskDto(
                UUID.randomUUID(), "FIN-3", projectId, "FIN", "FinTech",
                "Implement ledger", "Details", TaskStatus.BACKLOG, null, TaskPriority.HIGH,
                LocalDate.of(2026, 12, 20), false, List.of(), List.of(), List.of(TaskStatus.IN_PROGRESS),
                null, null, null
        );
        when(taskDtoMapper.toDto(any(Task.class))).thenReturn(expectedDto);

        TaskDto result = taskService.createTask(
                projectId,
                new CreateTaskRequest("Implement ledger", "Details", TaskPriority.HIGH, LocalDate.of(2026, 12, 20), List.of(assigneeId)),
                actorId
        );

        assertThat(result.taskKey()).isEqualTo("FIN-3");
        assertThat(project.getTaskSequence()).isEqualTo(3);
        verify(activityLogger).logCreated(any(Task.class), any(User.class));
        verify(activityLogger).logAssigned(any(Task.class), any(User.class), any(User.class));
        verify(taskAssigneeRepository).save(any(TaskAssignee.class));
    }

    @Test
    void createTaskRejectsNonProjectMemberAssignee() {
        UUID projectId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();

        Project project = Project.builder().id(projectId).projectKey("FIN").name("FinTech").taskSequence(0).build();
        User actor = User.builder().id(actorId).fullName("Maya").role(Role.MANAGER).build();
        User outsider = User.builder().id(outsiderId).fullName("Outsider").role(Role.MEMBER).build();

        when(projectRepository.findByIdForUpdate(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(actorId)).thenReturn(Optional.of(actor));
        when(userRepository.findById(outsiderId)).thenReturn(Optional.of(outsider));
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, outsiderId)).thenReturn(false);
        when(taskRepository.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThatThrownBy(() -> taskService.createTask(
                projectId,
                new CreateTaskRequest("Task", null, TaskPriority.MEDIUM, null, List.of(outsiderId)),
                actorId
        ))
                .isInstanceOf(DomainRuleException.class)
                .hasMessageContaining("not a member of this project");
    }

    @Test
    void updateTaskDiffsChangedFieldsTransitionsStatusAndSyncsAssignees() {
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID oldMemberId = UUID.randomUUID();
        UUID newMemberId = UUID.randomUUID();

        Project project = Project.builder().id(projectId).projectKey("OPS").name("Ops").build();
        Task task = Task.builder()
                .id(taskId)
                .taskKey("OPS-1")
                .project(project)
                .title("Old Title")
                .description("Old Desc")
                .priority(TaskPriority.LOW)
                .status(TaskStatus.BACKLOG)
                .dueDate(LocalDate.of(2026, 12, 10))
                .build();
        User actor = User.builder().id(actorId).fullName("Alex").role(Role.MANAGER).build();
        User oldMember = User.builder().id(oldMemberId).fullName("Old User").role(Role.MEMBER).build();
        User newMember = User.builder().id(newMemberId).fullName("New User").role(Role.MEMBER).build();

        TaskAssignee existingAssignment = TaskAssignee.builder()
                .id(new TaskAssigneeId(taskId, oldMemberId))
                .task(task)
                .user(oldMember)
                .build();

        when(taskRepository.findById(taskId)).thenReturn(Optional.of(task));
        when(userRepository.findById(actorId)).thenReturn(Optional.of(actor));
        when(userRepository.findById(newMemberId)).thenReturn(Optional.of(newMember));
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, newMemberId)).thenReturn(true);
        when(taskDependencyRepository.findByTaskIdWithBlockingTask(taskId)).thenReturn(List.of());
        when(taskAssigneeRepository.findByTaskIdWithUser(taskId)).thenReturn(List.of(existingAssignment));
        when(taskRepository.save(task)).thenReturn(task);

        UpdateTaskRequest request = new UpdateTaskRequest(
                "New Title",
                "New Desc",
                TaskPriority.URGENT,
                LocalDate.of(2026, 12, 15),
                TaskStatus.IN_PROGRESS,
                List.of(newMemberId)
        );
        taskService.updateTask(taskId, request, actorId);

        assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
        verify(activityLogger).logFieldChangeIfDifferent(task, actor, "title", "Old Title", "New Title");
        verify(activityLogger).logFieldChangeIfDifferent(task, actor, "description", "Old Desc", "New Desc");
        verify(activityLogger).logFieldChangeIfDifferent(task, actor, "priority", "LOW", "URGENT");
        verify(activityLogger).logFieldChangeIfDifferent(task, actor, "dueDate", "2026-12-10", "2026-12-15");
        verify(activityLogger).logStatusChange(task, actor, "BACKLOG", "IN_PROGRESS");
        verify(activityLogger).logUnassigned(task, actor, oldMember);
        verify(activityLogger).logAssigned(task, actor, newMember);
    }

    @Test
    void addCommentAppendsCommentEntry() {
        UUID taskId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Task task = Task.builder().id(taskId).taskKey("FIN-1").title("T1").build();
        User actor = User.builder().id(actorId).email("a@pg.dev").fullName("Alex").role(Role.MEMBER).avatarColor("#000").build();
        TaskActivityLog log = TaskActivityLog.builder()
                .id(UUID.randomUUID())
                .task(task)
                .actor(actor)
                .eventType(ActivityEventType.COMMENT)
                .commentText("Looks good")
                .build();

        when(taskRepository.findById(taskId)).thenReturn(Optional.of(task));
        when(userRepository.findById(actorId)).thenReturn(Optional.of(actor));
        when(activityLogger.logComment(task, actor, "Looks good")).thenReturn(log);

        var result = taskService.addComment(taskId, "  Looks good  ", actorId);
        assertThat(result.eventType()).isEqualTo(ActivityEventType.COMMENT);
        assertThat(result.commentText()).isEqualTo("Looks good");
    }

    @Test
    void updateTaskRejectsMemberModifyingDueDateOrAssignees() {
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID otherMemberId = UUID.randomUUID();

        Project project = Project.builder().id(projectId).projectKey("OPS").name("Ops").build();
        Task task = Task.builder()
                .id(taskId)
                .taskKey("OPS-2")
                .project(project)
                .title("Title")
                .priority(TaskPriority.MEDIUM)
                .status(TaskStatus.IN_PROGRESS)
                .dueDate(LocalDate.of(2026, 12, 10))
                .build();
        User member = User.builder().id(memberId).fullName("Priya").role(Role.MEMBER).build();

        when(taskRepository.findById(taskId)).thenReturn(Optional.of(task));
        when(userRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(taskAssigneeRepository.findByTaskIdWithUser(taskId)).thenReturn(List.of());

        assertThatThrownBy(() -> taskService.updateTask(
                taskId,
                new UpdateTaskRequest("Title", null, TaskPriority.MEDIUM, LocalDate.of(2026, 12, 20), TaskStatus.IN_PROGRESS, List.of()),
                memberId
        ))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Only managers can assign tasks or modify due dates");

        assertThatThrownBy(() -> taskService.updateTask(
                taskId,
                new UpdateTaskRequest("Title", null, TaskPriority.MEDIUM, LocalDate.of(2026, 12, 10), TaskStatus.IN_PROGRESS, List.of(otherMemberId)),
                memberId
        ))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Only managers can assign tasks or modify due dates");
    }

    @Test
    void updateTaskAllowsMemberStatusTransitionSetsAndClearsCompletedAt() {
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        Project project = Project.builder().id(projectId).projectKey("OPS").name("Ops").build();
        Task task = Task.builder()
                .id(taskId)
                .taskKey("OPS-3")
                .project(project)
                .title("Ship feature")
                .priority(TaskPriority.HIGH)
                .status(TaskStatus.IN_REVIEW)
                .dueDate(LocalDate.of(2026, 12, 10))
                .build();
        User member = User.builder().id(memberId).email("yash@pulsegrid.io").passwordHash("h").fullName("Yash Gupta").role(Role.MEMBER).avatarColor("#0D9488").build();
        TaskAssignee assignment = TaskAssignee.builder()
                .id(new TaskAssigneeId(taskId, memberId))
                .task(task)
                .user(member)
                .build();

        when(taskRepository.findById(taskId)).thenReturn(Optional.of(task));
        when(userRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(taskDependencyRepository.findByTaskIdWithBlockingTask(taskId)).thenReturn(List.of());
        when(taskAssigneeRepository.findByTaskIdWithUser(taskId)).thenReturn(List.of(assignment));
        when(taskRepository.save(task)).thenReturn(task);

        taskService.updateTask(
                taskId,
                new UpdateTaskRequest("Ship feature", null, TaskPriority.HIGH, LocalDate.of(2026, 12, 10), TaskStatus.DONE, List.of(memberId)),
                memberId
        );
        assertThat(task.getStatus()).isEqualTo(TaskStatus.DONE);
        assertThat(task.getCompletedAt()).isNotNull();

        taskService.updateTask(
                taskId,
                new UpdateTaskRequest("Ship feature", null, TaskPriority.HIGH, LocalDate.of(2026, 12, 10), TaskStatus.IN_PROGRESS, List.of(memberId)),
                memberId
        );
        assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(task.getCompletedAt()).isNull();
    }

    @Test
    void createTaskAttributesActorFromSecurityContextNeverAssignee() {
        UUID projectId = UUID.randomUUID();
        UUID managerId = UUID.randomUUID();
        UUID assigneeId = UUID.randomUUID();

        Project project = Project.builder().id(projectId).projectKey("FIN").name("FinTech").taskSequence(0).build();
        User manager = User.builder().id(managerId).email("abhay@pulsegrid.io").passwordHash("h").fullName("Abhay Chauhan").role(Role.MANAGER).avatarColor("#4F46E5").build();
        User yash = User.builder().id(assigneeId).email("yash@pulsegrid.io").passwordHash("h").fullName("Yash Gupta").role(Role.MEMBER).avatarColor("#0D9488").build();

        UserPrincipal principal = UserPrincipal.from(manager);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );

        when(projectRepository.findByIdForUpdate(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(managerId)).thenReturn(Optional.of(manager));
        when(userRepository.findById(assigneeId)).thenReturn(Optional.of(yash));
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, assigneeId)).thenReturn(true);
        when(taskRepository.save(any(Task.class))).thenAnswer(invocation -> {
            Task t = invocation.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });

        // Pass assigneeId as fallback actorId to verify SecurityContextHolder strictly wins
        taskService.createTask(
                projectId,
                new CreateTaskRequest("Audit task", null, TaskPriority.MEDIUM, null, List.of(assigneeId)),
                assigneeId
        );

        verify(activityLogger).logCreated(any(Task.class), org.mockito.ArgumentMatchers.eq(manager));
        verify(activityLogger).logAssigned(any(Task.class), org.mockito.ArgumentMatchers.eq(manager), org.mockito.ArgumentMatchers.eq(yash));
    }
}
