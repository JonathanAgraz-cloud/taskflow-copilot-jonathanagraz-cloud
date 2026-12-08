package com.taskflow.unit;

import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.TaskRepository;
import com.taskflow.service.TaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Unit de TaskService.reasignar: comprueba la mutación y la regla de tareas terminadas. */
@ExtendWith(MockitoExtension.class)
class ReasignarTareaServiceTest {

    @Mock
    private TaskRepository repository;

    @InjectMocks
    private TaskService service;

    @Test
    void reasignar_tareaSinResponsable_guardaElResponsableSolicitado() throws TaskValidationException {
        Task tarea = new Task(4L, "Revisar el informe", "desc", TaskStatus.TODO,
                Priority.MED, 1L, null, null);

        service.reasignar(tarea, 2L);

        ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
        verify(repository).save(captor.capture());
        assertSame(tarea, captor.getValue());
        assertEquals(2L, captor.getValue().getAssigneeId());
    }

    @Test
    void reasignar_tareaTerminada_lanzaTaskStateExceptionYNoGuarda() throws TaskValidationException {
        Task tarea = new Task(2L, "Tarea terminada", "desc", TaskStatus.DONE,
                Priority.MED, 1L, 1L, null);

        TaskStateException exception = assertThrows(TaskStateException.class,
                () -> service.reasignar(tarea, 3L));

        assertEquals("No se puede reasignar una tarea terminada.", exception.getMessage());
        verify(repository, never()).save(any(Task.class));
    }
}
