package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.Task;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.repository.TaskRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/** トップ画面用：締切が近い（7日以内・期限切れを含む）未完了のタスク */
@Service
public class DashboardService {

    private final TaskRepository taskRepository;

    public DashboardService(TaskRepository taskRepository) {
        this.taskRepository = taskRepository;
    }

    public List<Task> findUpcomingTasks(User user, LocalDate today) {
        LocalDate limit = today.plusDays(7);
        return taskRepository.findByApplicationCompanyUserIdAndDoneFalseAndDueDateLessThanEqualOrderByDueDateAscIdAsc(user.getId(), limit);
    }
}
