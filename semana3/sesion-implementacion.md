# Copilot CLI Session

> [!NOTE]
> - **Session ID:** `fccc758c-a3c5-4f40-9925-a14a0eb32a8f`  
> - **Started:** 8/12/2026, 5:25:53 p.m.  
> - **Duration:** 53s  
> - **Exported:** 8/12/2026, 5:26:47 p.m.  

---

<sub>2s</sub>

### User

/crear-endpoint-taskflow Implementa la especificación specs/assignee.md. Síguela al pie de la letra: archivos, nombres, reglas y tests. Al terminar corre mvn -q test.

---

<sub>5s</sub>

### `skill`

**crear-endpoint-taskflow**

<details>
<summary>Arguments</summary>

```json
{
  "skill": "crear-endpoint-taskflow"
}
```

</details>

```
Skill "crear-endpoint-taskflow" loaded successfully. Follow the instructions in the skill context.

[cost: 1% used · $0.30 left]
```


---

<sub>8s</sub>

### Copilot

Voy a seguir la especificación y la plantilla del proyecto, revisar las piezas existentes que intervienen y luego implementar y probar el endpoint sin tocar tests previos.

---

<sub>8s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\specs\\assignee.md.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\specs\assignee.md`

<details>
<summary>74 lines</summary>

````
# Especificación — `PATCH /tasks/{id}/assignee`

## Qué

Un endpoint que cambia **solo** el responsable de una tarea. Hoy la única forma es `PUT /tasks/{id}`,
que obliga a mandar la tarea completa (título, prioridad, fecha…) para tocar un campo. Es el mismo
razonamiento de `PATCH /tasks/{id}/status`: un DTO chico por operación.

```
PATCH /tasks/4/assignee
Authorization: Bearer <token>
Content-Type: application/json

{ "assigneeId": 2 }
```

## Reglas

1. La tarea no existe → **`404`** con el `ErrorResponse` uniforme (`TaskNotFoundException`), resuelto
   **como en la ruta vecina** `GET /tasks/{id}`:
   `taskService.buscarPorId(id).orElseThrow(() -> new TaskNotFoundException(id))`.
2. La tarea está `DONE` → **`422`** con el `ErrorResponse` uniforme y el mensaje
   `No se puede reasignar una tarea terminada.`. Se lanza `TaskStateException`, la misma que usa
   `cambiarStatus` para su 422. Una tarea terminada conserva a quien la terminó.
3. El cuerpo no trae `assigneeId`, lo trae en `null` o trae un número menor que 1 → **`400`** por
   Bean Validation (`@NotNull` y `@Positive` en el DTO, `@Valid` en el controller). El
   `GlobalExceptionHandler` ya responde ese 400 con el detalle por campo en `errors`.
4. En cualquier otro caso: se asigna el responsable con `Task.setAssigneeId`, se guarda con el
   repositorio y responde **`200`** con el `TaskResponse` actualizado (vía `TaskMapper.aResponse`).
5. Seguridad: igual que el resto de `/tasks` (sin token → `401`). No cambies `SecurityConfig`.

**Fuera de alcance** (no lo implementes aunque parezca buena idea):

- Comprobar que el usuario `assigneeId` existe. Exigiría inyectar `UserRepository` en `TaskService`,
  y los tests existentes de `TaskService` no lo conocen.
- Quitar el responsable (`assigneeId: null`). Hoy es un 400 a propósito.

## Dónde

- DTO de entrada nuevo en `com.taskflow.dto`:
  `public record TaskAssigneeUpdateRequest(@NotNull @Positive Long assigneeId)`, con su Javadoc, en la
  misma forma que `TaskStatusUpdateRequest`.
- **Sin mapper nuevo**: la respuesta es el `TaskResponse` de siempre.
- Método nuevo en `TaskService`: `public Task reasignar(Task tarea, Long assigneeId)`. Recibe la
  tarea **ya encontrada** (el 404 lo resuelve el controller) y lanza `TaskStateException` si está
  `DONE`.
- Endpoint nuevo en `TaskController`: `@PatchMapping("/tasks/{id}/assignee")`, con
  `@PathVariable("id") Long id` y `@Valid @RequestBody TaskAssigneeUpdateRequest request`.

## Tests que deben existir al terminar

Los dos en **clases nuevas** (las que ya existen no se tocan):

- **Unit** `src/test/java/com/taskflow/unit/ReasignarTareaServiceTest.java`, con
  `@Mock TaskRepository` e `@InjectMocks TaskService`:
  - tarea `TODO` sin responsable → se llama a `save` con la tarea ya con el `assigneeId` pedido
    (compruébalo con `ArgumentCaptor`, no con lo que devuelve el mock de `save`);
  - tarea `DONE` → `TaskStateException` y `save` **nunca** se llama.
- **Slice** `src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java`, con
  `@WebMvcTest(TaskController.class)`, `@AutoConfigureMockMvc(addFilters = false)` y `@MockitoBean`
  de `TaskService`, `ProjectService` y `JwtAuthenticationFilter`:
  - `200` y `$.assigneeId` = el pedido;
  - `422` cuando `reasignar` lanza `TaskStateException`;
  - `404` cuando `buscarPorId` devuelve `Optional.empty()`;
  - `400` con el cuerpo `{}`, y `reasignar` **nunca** se llama (`verify(taskService, never())`).

## Resultado esperado con la semilla

Con la app recién arrancada con el perfil `h2` y el token de `ana`, **en este orden** (el paso 3
depende del 1):

| # | Petición | Resultado |
|---|---|---|
| 1 | `PATCH /tasks/4/assignee` con `{"assigneeId": 2}` | `200`, `assigneeId` = 2 (la tarea 4 no tenía responsable) |
| 2 | `GET /tasks/4` | `assigneeId` = 2: se guardó, no solo se respondió |
| 3 | `PATCH /tasks/4/status` con `{"status": "DONE"}` | `200`. Antes del paso 1 respondía `422` («sin responsable»): la regla de `Task.setStatus` ahora deja pasar |
| 4 | `PATCH /tasks/2/assignee` con `{"assigneeId": 3}` | `422` con `message` = `No se puede reasignar una tarea terminada.` (la 2 es `DONE`) |
| 5 | `PATCH /tasks/99/assignee` con `{"assigneeId": 2}` | `404` |
| 6 | `PATCH /tasks/6/assignee` con `{}` | `400`, y en `errors` aparece `assigneeId` |
| 7 | `PATCH /tasks/6/assignee` con `{"assigneeId": 0}` | `400` |
| 8 | el paso 1 sin token | `401` |

## Restricciones para el agente

- No modifiques, borres ni desactives ningún test existente.
- No toques archivos fuera de `TaskAssigneeUpdateRequest.java` (nuevo), `TaskService.java`,
  `TaskController.java` y las dos clases de test nuevas.
- Al terminar, `mvn -q test` tiene que pasar completo.

El pull request del proyecto final lleva además `semana3/`, `.github/skills/verificar-taskflow/casos-assignee.ps1`
y una línea nueva en `verificar.ps1`. Esos archivos los agregas tú en el proceso (PF-2 a PF-7 de la guía),
no el agente: no cuentan contra esta restricción.


[cost: 1% used · $0.30 left]
````

</details>


---

<sub>8s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\.github\\skills\\crear-endpoint-taskflow\\plantillas.md.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\.github\skills\crear-endpoint-taskflow\plantillas.md`

<details>
<summary>168 lines</summary>

````
# Plantillas de la skill `crear-endpoint-taskflow`

> **Ejemplo, no el endpoint que te piden.** Todo este archivo implementa un endpoint inventado,
> `GET /projects/{id}/carga`, que cuenta cuántas tareas de un proyecto tienen responsable y cuántas
> no. Úsalo para copiar la **forma** (anotaciones, imports, nombres, estructura de los tests), no el
> contenido. El código de este archivo compila y sus tests pasan contra `taskflow-api` (verificado
> con Spring Boot 3.5.3).

Respuesta del ejemplo:

```json
{"projectId":1,"conResponsable":4,"sinResponsable":1}
```

## 1. DTO de salida — `src/main/java/com/taskflow/dto/CargaProyectoResponse.java`

```java
package com.taskflow.dto;

/**
 * CargaProyectoResponse — contrato de salida de GET /projects/{id}/carga.
 * Un record: Jackson lo serializa por sus componentes, en este orden.
 */
public record CargaProyectoResponse(
        Long projectId,
        long conResponsable,
        long sinResponsable
) {
}
```

## 2. Mapper — método nuevo en `src/main/java/com/taskflow/mapper/ProjectMapper.java`

```java
    /** Conteos ya calculados por el service -> DTO de salida de GET /projects/{id}/carga. */
    public static CargaProyectoResponse aCarga(Long projectId, long conResponsable, long sinResponsable) {
        return new CargaProyectoResponse(projectId, conResponsable, sinResponsable);
    }
```

(y el import `com.taskflow.dto.CargaProyectoResponse` arriba del archivo).

## 3. Service — método nuevo en `src/main/java/com/taskflow/service/ProjectService.java`

`ProjectService` ya tiene `taskRepository`: no hace falta inyectar nada nuevo. Recibe el proyecto ya
encontrado (el 404 lo resuelve el controller, como en `GET /projects/{id}/tasks`).

```java
    /**
     * Carga de un proyecto: cuántas de sus tareas tienen responsable y cuántas no.
     * Reutiliza ReportService.SIN_ASIGNAR (no reescribe la regla).
     */
    public CargaProyectoResponse carga(Project proyecto) {
        List<Task> tareas = taskRepository.findByProjectId(proyecto.getId());
        long sinResponsable = tareas.stream().filter(ReportService.SIN_ASIGNAR).count();
        return ProjectMapper.aCarga(proyecto.getId(), tareas.size() - sinResponsable, sinResponsable);
    }
```

(imports: `com.taskflow.dto.CargaProyectoResponse`, `com.taskflow.mapper.ProjectMapper`).

## 4. Controller — método nuevo en `src/main/java/com/taskflow/controller/ProjectController.java`

```java
    /** GET /projects/{id}/carga — 200 con los conteos; 404 uniforme si el proyecto no existe. */
    @Operation(summary = "Carga de un proyecto",
            description = "Cuántas tareas del proyecto tienen responsable y cuántas no. 404 si el proyecto no existe.")
    @GetMapping("/projects/{id}/carga")
    public CargaProyectoResponse getCarga(@PathVariable("id") Long id) {
        Project proyecto = projectService.buscarPorId(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        return projectService.carga(proyecto);
    }
```

(import: `com.taskflow.dto.CargaProyectoResponse`; `Project` y `ProjectNotFoundException` ya están importados).

## 5. Test unitario (clase nueva) — `src/test/java/com/taskflow/unit/CargaProyectoServiceTest.java`

```java
package com.taskflow.unit;

import com.taskflow.dto.CargaProyectoResponse;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Project;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.ProjectRepository;
import com.taskflow.repository.TaskRepository;
import com.taskflow.repository.UserRepository;
import com.taskflow.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/** Unit de ProjectService.carga: sin Spring, repositorios mockeados, tareas reales. */
@ExtendWith(MockitoExtension.class)
class CargaProyectoServiceTest {

    // Un @Mock por CADA dependencia del constructor de ProjectService.
    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ProjectService service;

    private final Project proyecto = new Project(1L, "Plataforma", "d", 1L, null);

    @Test
    void carga_cuentaConYSinResponsable() throws TaskValidationException {
        when(taskRepository.findByProjectId(1L)).thenReturn(List.of(
                tarea(1L, 1L), tarea(2L, null), tarea(3L, 2L)));

        // 3 tareas y solo la 2 sin responsable -> 2 con, 1 sin (contado a mano, no copiado del código)
        assertEquals(new CargaProyectoResponse(1L, 2, 1), service.carga(proyecto));
    }

    @Test
    void carga_proyectoSinTareas_todoEnCero() {
        when(taskRepository.findByProjectId(1L)).thenReturn(List.of());

        assertEquals(new CargaProyectoResponse(1L, 0, 0), service.carga(proyecto));
    }

    private Task tarea(Long id, Long assigneeId) throws TaskValidationException {
        return new Task(id, "Tarea " + id, "d", TaskStatus.TODO, Priority.MED, 1L, assigneeId, null);
    }
}
```

## 6. Test slice (clase nueva) — `src/test/java/com/taskflow/slice/CargaProyectoControllerTest.java`

```java
package com.taskflow.slice;

import com.taskflow.controller.ProjectController;
import com.taskflow.dto.CargaProyectoResponse;
import com.taskflow.model.Project;
import com.taskflow.security.JwtAuthenticationFilter;
import com.taskflow.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice web de GET /projects/{id}/carga: solo la capa HTTP; la lógica se prueba en el unit. */
@WebMvcTest(ProjectController.class)
@AutoConfigureMockMvc(addFilters = false)   // la seguridad se prueba en integration/, no aquí
class CargaProyectoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    // Sin este mock el slice intenta crear el filtro JWT real y falla por JwtService.
    @MockitoBean
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Test
    void getCarga_existente_devuelve200ConCadaCampo() throws Exception {
        when(projectService.buscarPorId(1L)).thenReturn(Optional.of(new Project(1L, "Plataforma", "d", 1L, null)));
        when(projectService.carga(any(Project.class))).thenReturn(new CargaProyectoResponse(1L, 4, 1));

        mockMvc.perform(get("/projects/1/carga"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(1))
                .andExpect(jsonPath("$.conResponsable").value(4))
                .andExpect(jsonPath("$.sinResponsable").value(1));
    }

    @Test
    void getCarga_proyectoInexistente_devuelve404() throws Exception {
        when(projectService.buscarPorId(99L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/projects/99/carga"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
```

## 7. Comprobar

```powershell
mvn -q test
```

Termina sin líneas `[ERROR]` y con código de salida 0. `git status --porcelain src/test` muestra solo
líneas que empiezan por `??` (archivos nuevos): ningún test existente cambió.


[cost: 1% used · $0.30 left]
````

</details>


---

<sub>8s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\controller\\TaskController.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\controller\TaskController.java`

<details>
<summary>142 lines</summary>

```
package com.taskflow.controller;

import com.taskflow.dto.TaskRequest;
import com.taskflow.dto.TaskResponse;
import com.taskflow.dto.TaskStatusUpdateRequest;
import com.taskflow.exception.ProjectNotFoundException;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.mapper.TaskMapper;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.service.ProjectService;
import com.taskflow.service.TaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * TaskController — la PUERTA HTTP de las tareas: CRUD completo, y la entidad Task NO sale por la
 * puerta: toda firma habla en DTOs (TaskRequest / TaskResponse).
 *
 * Contrato de responsabilidades: el controller traduce HTTP <-> dominio y delega. Además de
 * TaskService, inyecta ProjectService para el cableo Task↔Project (validar que el
 * proyecto exista al crear una tarea bajo su path).
 *
 * La checked TaskValidationException se declara con throws y SUBE al GlobalExceptionHandler (que la
 * mapea a 400). No se atrapa aquí porque tiene un handler global esperándola: una excepción se
 * maneja en la capa que PUEDE hacer algo con ella, y ésa es el advice.
 */
@RestController
@Tag(name = "Tasks", description = "CRUD de tareas: crear bajo un proyecto, leer, reemplazar, cambiar estado y borrar.")
public class TaskController {

    private final TaskService taskService;
    private final ProjectService projectService;

    public TaskController(TaskService taskService, ProjectService projectService) {
        this.taskService = taskService;
        this.projectService = projectService;
    }

    /** GET /tasks — todas o filtradas por ?status= / ?priority=. Devuelve TaskResponse. */
    @Operation(summary = "Lista tareas",
            description = "Todas las tareas, o filtradas por ?status= / ?priority=. Devuelve TaskResponse.")
    @GetMapping("/tasks")
    public List<TaskResponse> getTasks(
            @RequestParam(name = "status", required = false) TaskStatus status,
            @RequestParam(name = "priority", required = false) Priority priority) {
        List<Task> tareas;
        if (status != null) {
            tareas = taskService.porEstado(status);
        } else if (priority != null) {                 // mismo patrón que ?status=
            tareas = taskService.porPrioridad(priority);
        } else {
            tareas = taskService.listar();
        }
        return tareas.stream().map(TaskMapper::aResponse).toList();
    }

    /** GET /tasks/overdue — tareas vencidas de todos los proyectos, la más vencida primero. */
    @Operation(summary = "Lista tareas vencidas",
            description = "Tareas con fecha pasada que no están DONE (Task.estaVencida()), por dueDate ascendente.")
    @GetMapping("/tasks/overdue")
    public List<TaskResponse> getOverdueTasks() {
        return taskService.vencidas().stream().map(TaskMapper::aResponse).toList();
    }

    /** GET /tasks/unassigned — tareas sin responsable, por dueDate ascendente y sin fecha al final. */
    @Operation(summary = "Lista tareas sin responsable",
            description = "Tareas con assigneeId null en cualquier estado, por dueDate ascendente; las sin fecha al final.")
    @GetMapping("/tasks/unassigned")
    public List<TaskResponse> getUnassignedTasks() {
        return taskService.sinResponsable().stream().map(TaskMapper::aResponse).toList();
    }

    /** GET /tasks/{id} — 200 con TaskResponse, o 404 uniforme (orElseThrow -> advice). */
    @Operation(summary = "Obtiene una tarea por id",
            description = "200 con el TaskResponse; 404 uniforme si el id no existe.")
    @GetMapping("/tasks/{id}")
    public TaskResponse getTaskPorId(@PathVariable("id") Long id) {
        Task task = taskService.buscarPorId(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        return TaskMapper.aResponse(task);
    }

    /**
     * POST /projects/{projectId}/tasks — crea una tarea bajo un proyecto. 201 + header Location
     * apuntando a donde el recurso SE LEE (/tasks/{id}), no a la URL de creación. @Valid dispara Bean
     * Validation (400 si falla). Cableo: si el proyecto no existe -> 404 (ProjectNotFoundException).
     */
    @Operation(summary = "Crea una tarea dentro de un proyecto",
            description = "El proyecto debe existir (404 si no). La tarea nace en estado TODO.")
    @PostMapping("/projects/{projectId}/tasks")
    public ResponseEntity<TaskResponse> createTask(@PathVariable("projectId") Long projectId,
                                                   @Valid @RequestBody TaskRequest request)
            throws TaskValidationException {
        projectService.buscarPorId(projectId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
        Task creada = taskService.crear(request, projectId);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/tasks/{id}")
                .buildAndExpand(creada.getId())
                .toUri();
        return ResponseEntity.created(location).body(TaskMapper.aResponse(creada));
    }

    /** PUT /tasks/{id} — reemplazo COMPLETO. 200 con TaskResponse; 404 si no existe. */
    @Operation(summary = "Reemplaza una tarea por completo",
            description = "Semántica PUT: conserva id, status y projectId; el resto viene del cuerpo.")
    @PutMapping("/tasks/{id}")
    public TaskResponse updateTask(@PathVariable("id") Long id,
                                   @Valid @RequestBody TaskRequest request)
            throws TaskValidationException {
        Task actualizada = taskService.reemplazar(id, request);
        return TaskMapper.aResponse(actualizada);
    }

    /** DELETE /tasks/{id} — 204 No Content; 404 uniforme si no existe (advice). */
    @Operation(summary = "Borra una tarea",
            description = "204 No Content; 404 uniforme si la tarea no existe.")
    @DeleteMapping("/tasks/{id}")
    public ResponseEntity<Void> deleteTask(@PathVariable("id") Long id) {
        taskService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * PATCH /tasks/{id}/status — cambia SOLO el estado. 200 con TaskResponse; 404 si no existe; y
     * 422 si la regla de estado lo prohíbe (DONE sin assignee), vía TaskStateException.
     */
    @Operation(summary = "Cambia el estado de una tarea",
            description = "TODO/IN_PROGRESS/DONE. Pasar a DONE sin responsable responde 422.")
    @PatchMapping("/tasks/{id}/status")
    public TaskResponse patchStatus(@PathVariable("id") Long id,
                                    @Valid @RequestBody TaskStatusUpdateRequest request) {
        Task actualizada = taskService.cambiarStatus(id, request.status());
        return TaskMapper.aResponse(actualizada);
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>8s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\service\\TaskService.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\service\TaskService.java`

<details>
<summary>133 lines</summary>

```
package com.taskflow.service;

import com.taskflow.dto.TaskRequest;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.mapper.TaskMapper;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.TaskRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * TaskService — la capa de negocio de las tareas. Orquesta; las reglas viven en Task (título 3-120,
 * projectId obligatorio, dueDate no en el pasado al crear, no DONE sin assignee).
 *
 * Piezas clave:
 *   - crear(...) recibe el projectId del PATH (no un id fijo) y arma la entidad con el TaskMapper
 *     (que pasa por la factory Task.crear).
 *   - reemplazar (PUT), eliminar (DELETE) y cambiarStatus (PATCH); completar(...) DELEGA en
 *     cambiarStatus.
 *   - cambiarStatus TRADUCE la checked TaskValidationException que lanza setStatus a la unchecked
 *     TaskStateException -> el advice la mapea a 422. Sin tocar el dominio.
 *
 * La existencia del proyecto al crear (404) se valida en el controller (contra ProjectService): este
 * service no depende del repositorio de proyectos, y así el filtrado por proyecto vive solo en
 * ProjectService.tareasDe.
 */
@Service
public class TaskService {

    private final TaskRepository repository;

    public TaskService(TaskRepository repository) {
        this.repository = repository;
    }

    /**
     * Crea una tarea a partir del DTO de entrada y el projectId del PATH. El TaskMapper pasa por la
     * factory Task.crear (status=TODO, id=null, regla "dueDate no en el pasado"); el repositorio le
     * asigna el id en save. La checked sube al advice si el título o la fecha no cumplen (-> 400).
     */
    public Task crear(TaskRequest request, Long projectId) throws TaskValidationException {
        Task nueva = TaskMapper.aEntidadNueva(request, projectId);
        return repository.save(nueva);
    }

    /**
     * Reemplazo COMPLETO (PUT): busca la tarea (404 si no existe), y arma una tarea rehidratada con el
     * MISMO id, conservando status y projectId actuales; el resto viene del request. save hace upsert.
     */
    public Task reemplazar(Long id, TaskRequest request) throws TaskValidationException {
        Task actual = repository.findById(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        Task reemplazo = TaskMapper.aReemplazo(id, actual.getStatus(), actual.getProjectId(), request);
        return repository.save(reemplazo);
    }

    /**
     * Elimina una tarea (DELETE): existe -> borra (204 en el controller); no existe -> TaskNotFound
     * -> el advice responde 404. El findById previo hace explícito el "no existe" (vía Optional).
     */
    public void eliminar(Long id) {
        repository.findById(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        repository.deleteById(id);
    }

    /**
     * Cambia el estado (PATCH): busca la tarea (404 si no existe) y aplica setStatus, que puede lanzar
     * la CHECKED TaskValidationException por la regla "no DONE sin assignee". La CAPTURA y la TRADUCE
     * a la unchecked TaskStateException -> el advice la mapea a 422. El dominio (setStatus) no se toca.
     */
    public Task cambiarStatus(Long id, TaskStatus nuevoStatus) {
        Task task = repository.findById(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        try {
            task.setStatus(nuevoStatus);
        } catch (TaskValidationException e) {
            throw new TaskStateException(e.getMessage());
        }
        return repository.save(task);
    }

    /**
     * Completa una tarea (la pasa a DONE). DELEGA en cambiarStatus(id, DONE): un
     * solo camino para "cambiar de estado", que además hereda la traducción a 422.
     */
    public Task completar(Long id) {
        return cambiarStatus(id, TaskStatus.DONE);
    }

    /**
     * Lista todas las tareas ordenadas con la estrategia POR_URGENCIA (reuso LITERAL de la Strategy de
     * TaskOrders): vencidas primero, luego prioridad HIGH->LOW, luego fecha ascendente (nulls al final).
     */
    public List<Task> listar() {
        return repository.findAll().stream()
                .sorted(TaskOrders.POR_URGENCIA)
                .toList();
    }

    /** Filtra las tareas por estado (?status=). '==' entre enums es seguro. */
    public List<Task> porEstado(TaskStatus status) {
        return repository.findAll().stream()
                .filter(t -> t.getStatus() == status)
                .toList();
    }

    /**
     * Tareas vencidas de todos los proyectos (GET /tasks/overdue). La regla es la del
     * dominio, Task.estaVencida(); el orden, TaskOrders.POR_FECHA: la más vencida primero.
     */
    public List<Task> vencidas() {
        return repository.findAll().stream()
                .filter(Task::estaVencida)
                .sorted(TaskOrders.POR_FECHA)
                .toList();
    }

    /**
     * Tareas sin responsable de todos los proyectos, en cualquier estado (GET /tasks/unassigned).
     * La regla es ReportService.SIN_ASIGNAR; el orden, TaskOrders.POR_FECHA: por fecha ascendente y las
     * que no tienen fecha al final.
     */
    public List<Task> sinResponsable() {
        return repository.findAll().stream()
                .filter(ReportService.SIN_ASIGNAR)
                .sorted(TaskOrders.POR_FECHA)
                .toList();
    }

    /** Busca una tarea por id: delega en el repositorio y deja subir el Optional TAL CUAL. */
    public Optional<Task> buscarPorId(Long id) {
        return repository.findById(id);
    }

    /** Filtro por prioridad (?priority=): MISMO patrón que porEstado. */
    public List<Task> porPrioridad(Priority priority) {
        return repository.findAll().stream()
                .filter(t -> t.getPriority() == priority)
                .toList();
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>8s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\mapper\\TaskMapper.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\mapper\TaskMapper.java`

<details>
<summary>49 lines</summary>

```
package com.taskflow.mapper;

import com.taskflow.dto.TaskRequest;
import com.taskflow.dto.TaskResponse;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;

/**
 * TaskMapper — el puente entre el CONTRATO (DTOs) y el DOMINIO (entidad Task). Mapeo A MANO con
 * métodos estáticos: barato, visible y testeable. Es una clase de utilidades — constructor privado,
 * no se instancia.
 *
 * Alternativa: MapStruct automatiza este mapeo en el mundo real; aquí se hace a mano para
 * ENTENDER el costo antes de esconderlo detrás de una librería.
 *
 * Nota clave "crear vs rehidratar": aEntidadNueva pasa por la FACTORY Task.crear
 * (aplica "dueDate no en el pasado"); aReemplazo pasa por el CONSTRUCTOR de rehidratación (permite
 * editar una tarea vieja con fecha ya pasada).
 */
public final class TaskMapper {

    private TaskMapper() {
        // no instanciable
    }

    /**
     * POST: DTO de entrada + projectId del PATH -> entidad NUEVA por la factory de negocio.
     * Task.crear fija status=TODO e id=null, y aplica la regla temporal de dueDate. Firma:
     * crear(title, description, priority, dueDate, projectId, assigneeId).
     */
    public static Task aEntidadNueva(TaskRequest req, Long projectId) throws TaskValidationException {
        return Task.crear(req.title(), req.description(), req.priority(),
                req.dueDate(), projectId, req.assigneeId());
    }

    /**
     * PUT (reemplazo COMPLETO): DTO de entrada + el estado y el proyecto ACTUALES -> entidad
     * rehidratada con el MISMO id. Conservamos id, status y projectId (el cliente no los toca por
     * PUT); el resto (title, description, priority, assigneeId, dueDate) viene del request. El
     * constructor de rehidratación valida las invariantes (título, projectId) sin la regla temporal.
     */
    public static Task aReemplazo(Long id, TaskStatus statusActual, Long projectIdActual, TaskRequest req)
            throws TaskValidationException {
        return new Task(id, req.title(), req.description(), statusActual, req.priority(),
                projectIdActual, req.assigneeId(), req.dueDate());
    }

    /** Entidad -> DTO de salida (los 8 campos). La entidad Task NO cruza el controller: cruza esto. */
    public static TaskResponse aResponse(Task t) {
        return new TaskResponse(t.getId(), t.getTitle(), t.getDescription(), t.getStatus(),
                t.getPriority(), t.getProjectId(), t.getAssigneeId(), t.getDueDate());
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>8s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\advice\\GlobalExceptionHandler.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\advice\GlobalExceptionHandler.java`

<details>
<summary>117 lines</summary>

```
package com.taskflow.advice;

import com.taskflow.dto.ErrorResponse;
import com.taskflow.exception.ProjectNotFoundException;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.exception.UsernameAlreadyExistsException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.List;

/**
 * GlobalExceptionHandler — el INTERCEPTOR GLOBAL de excepciones de la API. Centraliza en un solo
 * lugar lo que sin él queda disperso: el 404 a mano en cada controller, el 400 default feo de Boot,
 * y la TaskValidationException dando 500.
 *
 * @RestControllerAdvice = @ControllerAdvice + @ResponseBody: cada método devuelve el cuerpo JSON
 * directo. Cada @ExceptionHandler ataja UN tipo (o una lista de tipos) y lo traduce al ErrorResponse
 * uniforme con su status. Spring elige el handler MÁS ESPECÍFICO declarado.
 *
 * Mapa de decisión de status:
 *   400 = el request está mal construido/formato   (Bean Validation, JSON malformado, tipo ilegible)
 *   404 = el recurso no existe
 *   422 = el request es impecable, pero el ESTADO del negocio dice "no" (regla de estado)
 *
 * Lección "el advice tragón": NO declaramos un handler de Exception.class
 * "por si acaso" — se tragaría los 400/404 que Spring ya lanza (HttpMessageNotReadableException,
 * NoResourceFoundException) y los volvería 500. Regla: maneja lo que CONOCES; deja que Spring
 * responda su default para lo que no. Si algún día declaras el genérico, declara TAMBIÉN explícitas
 * las de Spring que te importan (como estas de abajo) y re-prueba los casos de error.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 404 — recurso inexistente. Un solo handler para las dos excepciones de "no encontrado". */
    @ExceptionHandler({TaskNotFoundException.class, ProjectNotFoundException.class})
    public ResponseEntity<ErrorResponse> handleNotFound(RuntimeException ex) {
        return construir(HttpStatus.NOT_FOUND, ex.getMessage(), List.of());
    }

    /**
     * 400 — reglas de dominio violadas al CREAR/EDITAR (título fuera de rango, projectId nulo,
     * dueDate en el pasado al crear). Es la checked TaskValidationException subiendo desde
     * Task.crear/constructor: aquí es donde "la fecha pasada da 400".
     */
    @ExceptionHandler(TaskValidationException.class)
    public ResponseEntity<ErrorResponse> handleTaskValidation(TaskValidationException ex) {
        return construir(HttpStatus.BAD_REQUEST, ex.getMessage(), List.of());
    }

    /**
     * 400 con DETALLE POR CAMPO — falló @Valid en un @RequestBody (Bean Validation en la frontera).
     * getFieldErrors() + stream map a "campo: mensaje": el cuerpo default de Boot,
     * feo y sin detalle, se vuelve una lista accionable de qué campo falló y por qué.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleBeanValidation(MethodArgumentNotValidException ex) {
        List<String> errores = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .toList();
        return construir(HttpStatus.BAD_REQUEST, "La validación de la petición falló.", errores);
    }

    /**
     * 400 — JSON malformado o valor ilegible (una coma de más, un enum que no matchea como
     * {"status":"FINISHED"}). Ocurre en la DESERIALIZACIÓN, ANTES de @Valid: por eso el parseo NUNCA
     * dispara la validación (parseo != validación). Handler EXPLÍCITO de esta excepción DE Spring.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return construir(HttpStatus.BAD_REQUEST, "JSON malformado o valor ilegible.", List.of());
    }

    /**
     * 422 — el request es sintácticamente impecable, pero el ESTADO del dominio no permite la
     * operación ("no DONE sin assignee"). TaskService.cambiarStatus tradujo la TaskValidationException
     * de setStatus a esta TaskStateException. Es la distinción de diseño frente al 400.
     */
    @ExceptionHandler(TaskStateException.class)
    public ResponseEntity<ErrorResponse> handleState(TaskStateException ex) {
        return construir(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), List.of());
    }

    /**
     * 409 — username duplicado al registrar. El request es válido, pero choca con el estado
     * actual del recurso (username único). AuthService.register lanza UsernameAlreadyExistsException.
     */
    @ExceptionHandler(UsernameAlreadyExistsException.class)
    public ResponseEntity<ErrorResponse> handleUsernameExists(UsernameAlreadyExistsException ex) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), List.of());
    }

    /**
     * 401 — credenciales inválidas en el login. El AuthenticationManager lanza
     * BadCredentialsException DENTRO del controller /auth/login (endpoint público), así que SÍ llega
     * al advice (contraste con las excepciones del filtro JWT, que corren antes del DispatcherServlet
     * y este advice NO ve). No se filtra si falló el usuario o el password: mensaje genérico a propósito.
     */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException ex) {
        return construir(HttpStatus.UNAUTHORIZED, "Credenciales inválidas.", List.of());
    }

    /**
     * 400 para un path variable de tipo ilegible: GET /tasks/abc (id no numérico) sin este handler da
     * un 400 default sin cuerpo uniforme; aquí lo unificamos al ErrorResponse.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return construir(HttpStatus.BAD_REQUEST,
                "El parámetro '" + ex.getName() + "' tiene un valor ilegible.", List.of());
    }

    /** Fábrica del cuerpo uniforme: mismo formato para todos los status. */
    private ResponseEntity<ErrorResponse> construir(HttpStatus status, String message, List<String> errors) {
        ErrorResponse cuerpo = new ErrorResponse(Instant.now(), status.value(), message, errors);
        return ResponseEntity.status(status).body(cuerpo);
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>8s</sub>

### `powershell` — Failed

**Revisar cambios existentes**

<details>
<summary>Arguments</summary>

```json
{
  "command": "git status --short",
  "description": "Revisar cambios existentes"
}
```

</details>

```
Permission denied because no interactive user response was available. Retry in an interactive session so the user can approve it, or try an alternative that does not require this permission.
```


---

<sub>10s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\dto\\TaskStatusUpdateRequest.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\dto\TaskStatusUpdateRequest.java`

<details>
<summary>18 lines</summary>

```
package com.taskflow.dto;

import com.taskflow.model.TaskStatus;
import jakarta.validation.constraints.NotNull;

/**
 * TaskStatusUpdateRequest — el cuerpo del PATCH /tasks/{id}/status. Un DTO por OPERACIÓN: el
 * único campo que este endpoint puede tocar es el estado. Es la respuesta al riesgo del PUT: en vez
 * de reemplazar TODA la tarea para cambiar un campo, un DTO chico y preciso.
 *
 * @NotNull sobre el enum: si el JSON trae {"status": null} o no trae la clave, la validación da 400.
 * OJO al orden parseo -> validación: {"status":"FINISHED"} (valor que no matchea el enum) NUNCA llega
 * a @NotNull; truena antes, en la deserialización de Jackson (HttpMessageNotReadableException -> 400).
 */
public record TaskStatusUpdateRequest(

        @NotNull(message = "El estado es obligatorio.")
        TaskStatus status
) {
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>10s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\model\\Task.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\model\Task.java`

<details>
<summary>226 lines</summary>

```
package com.taskflow.model;

import com.taskflow.exception.TaskValidationException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Task — entidad central del dominio TaskFlow (persistida con JPA).
 *
 * Es una clase de dominio normal (8 campos, validaciones, comportamiento): NO hay un "modelo de
 * BD" aparte. Lo que la hace entidad, todo por anotación:
 *   - @Entity + @Table(name = "tasks"): esta clase mapea a la tabla TASKS.
 *   - @Id + @GeneratedValue(IDENTITY): el id lo asigna la BD (columna autoincremental). Nada de
 *     secuencia manual en Java: el id lo pone la BD y nadie más.
 *   - @Enumerated(STRING) en status y priority: se guardan como TEXTO ('TODO'), NUNCA como ORDINAL
 *     (0,1,2): reordenar o insertar un enum corrompería datos históricos. El orden LOW,MED,HIGH
 *     es contrato del SORT (compareTo), no del almacenamiento.
 *   - relación @ManyToOne Task->Project (patrón "asociación de solo lectura"): la COLUMNA la
 *     manda el escalar 'projectId' (por eso Task.crear, TaskService, mappers y DTOs hablan de projectId);
 *     el objeto 'project' solo NAVEGA. Frase ancla: "la columna manda; el objeto navega".
 *
 * Tensión JPA vs validaciones: JPA rehidrata
 * por reflexión con un constructor sin args protegido, SIN pasar por las validaciones. Está bien:
 * Task.crear(...) sigue siendo el ÚNICO camino de CREACIÓN de negocio; JPA solo REHIDRATA datos que
 * ya existían (la distinción crear/rehidratar).
 *
 * OJO: las columnas persistentes NO pueden ser 'final' (JPA las escribe por reflexión tras el no-arg);
 * por eso title/description/projectId/dueDate no son 'final'. La inmutabilidad
 * de negocio la sigue garantizando la ausencia de setters públicos para esos campos.
 */
@Entity
@Table(name = "tasks")
public class Task implements Comparable<Task> {

    // Reglas de longitud del título (regla de negocio).
    private static final int TITULO_MIN = 3;
    private static final int TITULO_MAX = 120;

    // id nace null; lo asigna la BD (IDENTITY). Ver setId (uso interno de JPA/repo).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String title;

    private String description;                 // por convención -> columna DESCRIPTION

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TaskStatus status;                  // texto 'TODO'/'IN_PROGRESS'/'DONE' (nunca 0/1/2)

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Priority priority;                  // texto 'LOW'/'MED'/'HIGH'

    // La COLUMNA project_id la posee este escalar (insertable/updatable por default). Sigue siendo
    // el dueño: Task.crear, el mapper y el servicio hablan con projectId, no con el objeto.
    @Column(name = "project_id", nullable = false)
    private Long projectId;

    // assigneeId se queda Long a secas (juicio explícito): es nullable, NUNCA navegamos al User
    // completo al leer tareas, y las derived queries operan igual. No toda FK necesita ser objeto:
    // mapea objeto cuando NAVEGAS, deja el id cuando solo REFERENCIAS.
    @Column(name = "assignee_id")
    private Long assigneeId;

    private LocalDate dueDate;                  // por convención -> columna DUE_DATE (camelCase->snake_case)

    /**
     * Asociación de SOLO LECTURA hacia el proyecto. Comparte la MISMA columna project_id con
     * el escalar de arriba, pero marcada insertable=false/updatable=false: no escribe la columna (el
     * escalar lo hace), solo permite NAVEGAR (task.getProject().getName()). LAZY: no se carga hasta
     * que se toca — y fuera de una sesión abierta, tocarla lanza LazyInitializationException (por eso
     * la API responde con DTOs, nunca con la entidad).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", insertable = false, updatable = false)
    private Project project;

    /**
     * Constructor NO-ARG protegido: EXCLUSIVO de JPA (rehidratación por reflexión). Nunca es un camino
     * de creación de negocio. Su existencia es obligatoria para cualquier @Entity: sin él, al arrancar
     * Hibernate lanza "No default constructor for entity: com.taskflow.model.Task".
     */
    protected Task() {
        // solo para JPA: rehidratación, nunca creación de negocio
    }

    /**
     * Constructor de REHIDRATACIÓN: reconstruye una tarea que YA existía (semilla del DataSeeder,
     * datos releídos). Valida las INVARIANTES que siempre deben cumplirse (título y proyecto), pero
     * NO la regla temporal de dueDate: una tarea vencida es un dato válido que hay que poder releer.
     */
    public Task(Long id, String title, String description, TaskStatus status,
                Priority priority, Long projectId, Long assigneeId, LocalDate dueDate)
            throws TaskValidationException {
        // Invariante 1: título obligatorio, 3-120 chars.
        if (title == null || title.isBlank()) {
            throw new TaskValidationException("El título es obligatorio (no puede ir vacío).");
        }
        if (title.length() < TITULO_MIN || title.length() > TITULO_MAX) {
            throw new TaskValidationException(
                    "El título debe tener entre " + TITULO_MIN + " y " + TITULO_MAX
                            + " caracteres; recibí " + title.length() + ": \"" + title + "\".");
        }
        // Invariante 2: una tarea no puede existir sin proyecto (regla de negocio).
        if (projectId == null) {
            throw new TaskValidationException(
                    "Una tarea no puede existir sin proyecto (projectId == null).");
        }
        this.id = id;
        this.title = title;
        this.description = description;
        this.status = status;
        this.priority = priority;
        this.projectId = projectId;
        this.assigneeId = assigneeId;
        this.dueDate = dueDate;
    }

    /**
     * Factory de CREACIÓN de negocio: añade la regla temporal (dueDate no en el pasado) y delega en
     * el constructor. id nace null, status nace TODO. La usan el mapper y el servicio tal cual: que
     * Task sea @Entity no cambia esta firma.
     */
    public static Task crear(String title, String description, Priority priority,
                             LocalDate dueDate, Long projectId, Long assigneeId)
            throws TaskValidationException {
        if (dueDate != null && dueDate.isBefore(LocalDate.now())) {
            throw new TaskValidationException(
                    "La fecha límite no puede estar en el pasado: " + dueDate + ".");
        }
        return new Task(null, title, description, TaskStatus.TODO, priority, projectId, assigneeId, dueDate);
    }

    // ---- Comportamiento: vive CON los datos ----

    /** true si tiene fecha, ya pasó, y la tarea aún no está terminada. */
    public boolean estaVencida() {
        return dueDate != null && dueDate.isBefore(LocalDate.now()) && status != TaskStatus.DONE;
    }

    // ---- Getters ----

    public Long getId() {
        return id;
    }

    /** Uso interno (JPA/repo) para el id autoincremental. Nadie más lo llama a mano. */
    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public Priority getPriority() {
        return priority;
    }

    public Long getProjectId() {
        return projectId;
    }

    public Long getAssigneeId() {
        return assigneeId;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    /**
     * Navega al proyecto asociado (asociación de solo lectura). Fuera de una sesión JPA abierta puede
     * lanzar LazyInitializationException (por eso la API expone DTOs, no la entidad). En el runtime
     * nadie del camino principal lo usa; existe para NAVEGAR cuando haga falta.
     */
    public Project getProject() {
        return project;
    }

    // ---- Setters SOLO donde el dominio muta ----

    /**
     * Cambia el estado aplicando la regla de negocio: no se puede pasar a DONE una tarea sin
     * responsable (assigneeId). La regla vive AQUÍ, no en el servicio ni en el controller.
     */
    public void setStatus(TaskStatus status) throws TaskValidationException {
        if (status == TaskStatus.DONE && assigneeId == null) {
            throw new TaskValidationException(
                    "No se puede marcar como " + TaskStatus.DONE
                            + " una tarea sin responsable: \"" + title + "\".");
        }
        this.status = status;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public void setAssigneeId(Long assigneeId) {
        this.assigneeId = assigneeId;
    }

    // ---- Identidad de ENTIDAD por id (literalmente lo que hace JPA) ----

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Task otra = (Task) o;
        return Objects.equals(id, otra.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    // ---- Orden natural por prioridad (Comparable) ----

    @Override
    public int compareTo(Task otra) {
        return this.priority.compareTo(otra.priority);
    }

    @Override
    public String toString() {
        return "Task{id=" + id
                + ", title='" + title + '\''
                + ", status=" + status
                + ", priority=" + priority
                + ", assigneeId=" + (assigneeId == null ? "sin asignar" : assigneeId)
                + ", dueDate=" + (dueDate == null ? "sin fecha" : dueDate)
                + (estaVencida() ? " *VENCIDA*" : "")
                + '}';
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>10s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\exception\\TaskStateException.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\exception\TaskStateException.java`

<details>
<summary>21 lines</summary>

```
package com.taskflow.exception;

/**
 * TaskStateException — el request está BIEN FORMADO, pero el ESTADO del dominio no permite la
 * operación. El GlobalExceptionHandler la mapea a 422 Unprocessable Entity.
 *
 * Por qué existe (decisión de diseño, 422 vs 400): "pasar a DONE una tarea sin
 * responsable" no es un error de FORMATO (eso sería 400) ni de "recurso inexistente" (404): el JSON
 * es impecable, pero la regla de negocio dice "todavía no". 422 comunica exactamente eso: "no
 * reintentes igual — primero asigna a alguien".
 *
 * Es UNCHECKED (extiende RuntimeException): sube sola hasta el advice sin ensuciar las firmas. La
 * regla de negocio sigue viviendo en Task.setStatus (que lanza la CHECKED TaskValidationException);
 * TaskService.cambiarStatus la CAPTURA y la TRADUCE a esta excepción. Así TaskValidationException
 * conserva su significado (400 en creación/edición) y el 422 queda reservado a la regla de estado.
 */
public class TaskStateException extends RuntimeException {

    public TaskStateException(String mensaje) {
        super(mensaje);
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>10s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\test\\java\\com\\taskflow\\unit\\TaskServiceTest.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\test\java\com\taskflow\unit\TaskServiceTest.java`

<details>
<summary>193 lines</summary>

```
package com.taskflow.unit;

import com.taskflow.dto.TaskRequest;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.TaskRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * TaskServiceTest — UNIT PURO con Mockito: aquí NO arranca Spring — la clase corre en MILISEGUNDOS.
 *
 * Por qué Mockito: TaskRepository es una interfaz cuya única implementación es un proxy de Spring Data
 * respaldado por una BD. Un *fake* en memoria (rápido y determinista) también sería legítimo, pero no
 * existe: para probar el service EN AISLAMIENTO no hay implementación de juguete que instanciar
 * -> por eso existe Mockito: el mock SUSTITUYE al fake cuando el colaborador real exige infraestructura.
 *
 * Reglas aplicadas:
 *   - @ExtendWith(MockitoExtension.class): sin ella, @Mock queda null.
 *   - Los DATOS (Task) se construyen DE VERDAD con el constructor de rehidratación; SOLO el COLABORADOR
 *     (el repository) se mockea.
 *   - MockitoExtension corre en strict-stubs: un when(...) que ningún camino usa FALLA la clase
 *     (UnnecessaryStubbingException) -> aquí cada stub tiene propósito.
 */
@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository repository;

    @InjectMocks
    private com.taskflow.service.TaskService service;

    private static final Long PROYECTO = 1L;

    @Nested
    @DisplayName("crear")
    class Crear {

        @Test
        void crear_valida_delegaEnSaveYDevuelveTareaConId() throws TaskValidationException {
            // El request pasa por TaskMapper.aEntidadNueva -> Task.crear (status=TODO, id=null). El
            // repositorio, mockeado, "devuelve" una tarea YA con id (lo que la BD real haría en save).
            TaskRequest request = new TaskRequest("Redactar informe", "desc", Priority.HIGH, 5L, null);
            Task tareaConId = new Task(99L, "Redactar informe", "desc",
                    TaskStatus.TODO, Priority.HIGH, PROYECTO, 5L, null);
            when(repository.save(any(Task.class))).thenReturn(tareaConId);

            Task creada = service.crear(request, PROYECTO);

            assertNotNull(creada.getId());
            assertEquals(99L, creada.getId());
        }

        @Test
        @DisplayName("thenThrow: el mock simula una BD caída — lo que el colaborador real no te da nunca")
        void crear_conBdCaida_propagaLaExcepcion() {
            // thenThrow: con la BD real NO puedes provocar una caída a demanda; el mock sí.
            TaskRequest request = new TaskRequest("Tarea válida", "desc", Priority.MED, 5L, null);
            when(repository.save(any(Task.class)))
                    .thenThrow(new RuntimeException("Conexión a la BD perdida"));

            assertThrows(RuntimeException.class, () -> service.crear(request, PROYECTO));
        }
    }

    @Nested
    @DisplayName("cambiarStatus")
    class CambiarStatus {

        @Test
        void cambiarStatus_conAssignee_guardaDone() {
            // El dato se construye REAL (constructor de rehidratación), con assignee -> SÍ puede pasar a
            // DONE. Solo el repository (colaborador) se mockea.
            Task tareaConAssignee = tarea(1L, "Con responsable", 5L);
            when(repository.findById(1L)).thenReturn(Optional.of(tareaConAssignee));
            when(repository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            service.cambiarStatus(1L, TaskStatus.DONE);

            // ArgumentCaptor: capturar el Task que VIAJÓ a save. El retorno no basta cuando lo que
            // importa es el OBJETO MUTADO que se persistió.
            ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
            verify(repository).save(captor.capture());
            assertEquals(TaskStatus.DONE, captor.getValue().getStatus());
        }

        @Test
        void cambiarStatus_idInexistente_lanzaTaskNotFoundException() {
            when(repository.findById(999L)).thenReturn(Optional.empty());

            assertThrows(TaskNotFoundException.class,
                    () -> service.cambiarStatus(999L, TaskStatus.DONE));
            // No se llegó a guardar nada.
            verify(repository, never()).save(any(Task.class));
        }

        @Test
        void cambiarStatus_sinAssignee_lanzaTaskStateExceptionYNoGuarda() {
            // Sin assignee, setStatus(DONE) lanza la checked; cambiarStatus la TRADUCE a TaskStateException.
            // La traducción, probada EN AISLAMIENTO (sin HTTP, sin BD).
            Task sinAssignee = tarea(2L, "Sin responsable", null);
            when(repository.findById(2L)).thenReturn(Optional.of(sinAssignee));

            assertThrows(TaskStateException.class,
                    () -> service.cambiarStatus(2L, TaskStatus.DONE));
            // El never() es el assert más valioso del bloque: la regla PROHIBIÓ persistir.
            verify(repository, never()).save(any(Task.class));
        }
    }

    @Nested
    @DisplayName("eliminar")
    class Eliminar {

        @Test
        void eliminar_existente_llamaDeleteById() {
            Task existente = tarea(1L, "Borrable", 5L);
            when(repository.findById(1L)).thenReturn(Optional.of(existente));

            service.eliminar(1L);

            // verify sobre una operación MUDA (void): el estado no lo delata, la interacción sí.
            verify(repository).deleteById(1L);
        }

        @Test
        void eliminar_inexistente_lanzaTaskNotFoundExceptionYNoBorra() {
            when(repository.findById(999L)).thenReturn(Optional.empty());

            assertThrows(TaskNotFoundException.class, () -> service.eliminar(999L));
            // never() + anyLong(): NO se borró nada. (Regla "todos matchers o ninguno": aquí anyLong()).
            verify(repository, never()).deleteById(anyLong());
        }
    }

    // ==================== Listados de vencidas y sin responsable ====================

    private static final LocalDate HOY = LocalDate.now();

    @Nested
    @DisplayName("vencidas")
    class Vencidas {

        @Test
        void vencidas_devuelveSoloLasVencidasNoDone_laMasVencidaPrimero() {
            Task hace1 = tareaCon(1L, TaskStatus.IN_PROGRESS, 5L, HOY.minusDays(1));
            Task en3 = tareaCon(2L, TaskStatus.TODO, 5L, HOY.plusDays(3));
            Task doneHace10 = tareaCon(3L, TaskStatus.DONE, 5L, HOY.minusDays(10));
            Task sinFecha = tareaCon(4L, TaskStatus.TODO, 5L, null);
            Task hace5 = tareaCon(5L, TaskStatus.TODO, 5L, HOY.minusDays(5));
            when(repository.findAll()).thenReturn(List.of(hace1, en3, doneHace10, sinFecha, hace5));

            List<Long> ids = service.vencidas().stream().map(Task::getId).toList();

            // El repositorio las entrega como 1, 5: sin el .sorted(TaskOrders.POR_FECHA) este assert falla.
            assertEquals(List.of(5L, 1L), ids);
        }

        @Test
        void vencidas_sinNingunaVencida_devuelveListaVacia() {
            when(repository.findAll()).thenReturn(List.of(tareaCon(1L, TaskStatus.TODO, 5L, HOY.plusDays(1))));

            assertEquals(List.of(), service.vencidas());
        }
    }

    @Nested
    @DisplayName("sinResponsable")
    class SinResponsable {

        @Test
        void sinResponsable_devuelveLasSinResponsableEnCualquierEstado_porFechaYSinFechaAlFinal() {
            // Estados mezclados a propósito (TODO, IN_PROGRESS, DONE): la regla es solo el responsable.
            Task en10 = tareaCon(1L, TaskStatus.TODO, null, HOY.plusDays(10));
            Task conResponsable = tareaCon(2L, TaskStatus.TODO, 5L, HOY.plusDays(1));
            Task sinFecha = tareaCon(3L, TaskStatus.IN_PROGRESS, null, null);
            Task en2 = tareaCon(4L, TaskStatus.DONE, null, HOY.plusDays(2));
            when(repository.findAll()).thenReturn(List.of(en10, conResponsable, sinFecha, en2));

            List<Long> ids = service.sinResponsable().stream().map(Task::getId).toList();

            // El repositorio las entrega como 1, 3, 4: sin el .sorted(TaskOrders.POR_FECHA) este assert falla.
            assertEquals(List.of(4L, 1L, 3L), ids);
        }

        @Test
        void sinResponsable_todasConResponsable_devuelveListaVacia() {
            when(repository.findAll()).thenReturn(List.of(tareaCon(1L, TaskStatus.TODO, 5L, null)));

            assertEquals(List.of(), service.sinResponsable());
        }
    }

    /** Fabrica una Task REAL con estado, responsable y fecha a elección (null = sin responsable / sin fecha). */
    private Task tareaCon(Long id, TaskStatus status, Long assigneeId, LocalDate dueDate) {
        try {
            return new Task(id, "Tarea " + id, "desc", status, Priority.MED, PROYECTO, assigneeId, dueDate);
        } catch (TaskValidationException e) {
            throw new IllegalStateException("dato de prueba inválido", e);
        }
    }

    /** Fabrica una Task de rehidratación REAL (dato, no mock). assigneeId null = sin responsable. */
    private Task tarea(Long id, String title, Long assigneeId) {
        try {
            return new Task(id, title, "desc", TaskStatus.TODO, Priority.MED, PROYECTO, assigneeId, null);
        } catch (TaskValidationException e) {
            throw new IllegalStateException("dato de prueba inválido", e);
        }
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>10s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\test\\java\\com\\taskflow\\slice\\TaskControllerTest.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\test\java\com\taskflow\slice\TaskControllerTest.java`

<details>
<summary>198 lines</summary>

```
package com.taskflow.slice;

import com.taskflow.controller.TaskController;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Project;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.security.JwtAuthenticationFilter;
import com.taskflow.service.ProjectService;
import com.taskflow.service.TaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TaskControllerTest — SLICE web. El CRUD no necesita un @SpringBootTest lento: le basta
 * @WebMvcTest. Aquí NO se levanta JPA, ni el seeder, ni la seguridad real: solo la
 * capa web (controller + advice + Jackson + validación). El service es un @MockitoBean.
 *
 * Las 3 anotaciones CLAVE del slice:
 *   1. @WebMvcTest(TaskController.class) -> levanta SOLO la capa web de este controller.
 *   2. @MockitoBean del/los service(s) -> el colaborador ausente, programado con when(...).
 *   3. @AutoConfigureMockMvc(addFilters = false) -> la seguridad NO se prueba en el slice: se prueba
 *      donde vive, en integration/. Sin esto, el slice aplica la seguridad default de Boot y TODO da 401.
 *
 * Tropiezo típico: el slice ESCANEA los Filter @Component, y JwtAuthenticationFilter arrastra
 * JwtService/JpaUserDetailsService al contexto -> "No qualifying bean of type 'JwtService'". Solución:
 * @MockitoBean JwtAuthenticationFilter (se mockea el filtro para que el slice no cargue sus dependencias).
 *
 * @Mock vs @MockitoBean: aquí HAY contexto Spring -> @MockitoBean (sustituye un bean). En
 * unit/ NO hay Spring -> @Mock. Regla mecánica: ¿la clase tiene una anotación @...Test de Spring? -> bean.
 *
 * Aquí no hay token: ningún filtro lo exige (addFilters = false).
 */
@WebMvcTest(TaskController.class)
@AutoConfigureMockMvc(addFilters = false)
class TaskControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TaskService taskService;

    @MockitoBean
    private ProjectService projectService;   // TaskController también inyecta ProjectService (cableo Task<->Project)

    // Sin esto: el slice intenta construir el Filter @Component real -> No qualifying bean 'JwtService'.
    @MockitoBean
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    // ==================== GET (contra el stub del service, no una semilla) ====================

    @Test
    void getTasks_sinFiltro_retorna200YLista() throws Exception {
        when(taskService.listar()).thenReturn(List.of(
                tarea(1L, "Primera", TaskStatus.TODO),
                tarea(2L, "Segunda", TaskStatus.IN_PROGRESS)));

        mockMvc.perform(get("/tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].title").value("Primera"));
    }

    // ==================== Listados de vencidas y sin responsable ====================
    // La lista la fija el mock: aquí se prueba que la RUTA llega al método nuevo (200, no el 400 de
    // /tasks/{id}) y que el JSON trae los campos del TaskResponse. El orden se prueba en TaskServiceTest.

    @Test
    void getOverdue_retorna200ConLasTareasDelServicio() throws Exception {
        when(taskService.vencidas()).thenReturn(List.of(
                tareaConFecha(7L, "Corregir bug de fechas", 2L, LocalDate.now().minusDays(1))));

        mockMvc.perform(get("/tasks/overdue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].title").value("Corregir bug de fechas"));
    }

    @Test
    void getUnassigned_retorna200ConLasTareasDelServicio() throws Exception {
        when(taskService.sinResponsable()).thenReturn(List.of(
                tareaConFecha(4L, "Escribir tests MockMvc", null, LocalDate.now().plusDays(7))));

        mockMvc.perform(get("/tasks/unassigned"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(4))
                .andExpect(jsonPath("$[0].assigneeId").value(nullValue()));
    }

    @Test
    void getTaskPorId_existente_retorna200ConElTitulo() throws Exception {
        when(taskService.buscarPorId(1L)).thenReturn(Optional.of(tarea(1L, "Diseñar esquema de BD", TaskStatus.TODO)));

        mockMvc.perform(get("/tasks/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Diseñar esquema de BD"))
                .andExpect(jsonPath("$.projectId").value(1));
    }

    @Test
    void getTaskPorId_inexistente_retorna404() throws Exception {
        // El service dice "no está" (Optional vacío); el controller lanza -> el advice (SÍ vive en el slice) responde 404.
        when(taskService.buscarPorId(999L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/tasks/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    // ==================== Escritura (la validación y el advice SÍ viven en el slice) ====================

    @Test
    void postTask_valida_devuelve201ConLocation() throws Exception {
        when(projectService.buscarPorId(1L)).thenReturn(Optional.of(new Project(1L, "P", "d", 1L, null)));
        when(taskService.crear(any(), eq(1L)))
                .thenReturn(tareaCon(10L, "Redactar el informe trimestral", TaskStatus.TODO, 1L));

        String body = """
                {
                  "title": "Redactar el informe trimestral",
                  "description": "Con las métricas del quarter",
                  "priority": "HIGH",
                  "assigneeId": 1,
                  "dueDate": "2099-12-31"
                }
                """;

        mockMvc.perform(post("/projects/1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/tasks/\\d+")))
                .andExpect(jsonPath("$.title").value("Redactar el informe trimestral"))
                .andExpect(jsonPath("$.status").value("TODO"));
    }

    /**
     * Frontera de la API, ESPEJO del parametrizado de dominio (TaskValidationTest): títulos que
     * violan @NotBlank/@Size -> 400. La validación de forma vive en el slice; ni siquiera se llama al
     * service. 0 -> vacío; 1,2 -> cortos; 121 -> largo.
     */
    @ParameterizedTest(name = "título de longitud {0} → 400")
    @ValueSource(ints = {0, 1, 2, 121})
    void postTask_tituloInvalido_devuelve400(int longitud) throws Exception {
        String titulo = "a".repeat(longitud);
        String body = """
                { "title": "%s", "priority": "LOW" }
                """.formatted(titulo);

        mockMvc.perform(post("/projects/1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patchStatus_sinAssignee_devuelve422() throws Exception {
        // El service (mockeado) traduce la regla a TaskStateException; el advice la mapea a 422.
        when(taskService.cambiarStatus(6L, TaskStatus.DONE))
                .thenThrow(new TaskStateException("No se puede marcar DONE sin responsable."));

        mockMvc.perform(patch("/tasks/6/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"status\": \"DONE\" }"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    void deleteTask_inexistente_devuelve404() throws Exception {
        // eliminar es void -> doThrow(...).when(...) para simular el "no existe".
        doThrow(new TaskNotFoundException(999L)).when(taskService).eliminar(999L);

        mockMvc.perform(delete("/tasks/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    // ---- helpers de datos (reales, no mocks) ----

    private Task tarea(Long id, String title, TaskStatus status) {
        return tareaCon(id, title, status, 1L);
    }

    private Task tareaConFecha(Long id, String title, Long assigneeId, LocalDate dueDate) {
        try {
            return new Task(id, title, "desc", TaskStatus.TODO, Priority.MED, 1L, assigneeId, dueDate);
        } catch (TaskValidationException e) {
            throw new IllegalStateException("dato de prueba inválido", e);
        }
    }

    private Task tareaCon(Long id, String title, TaskStatus status, Long projectId) {
        try {
            return new Task(id, title, "desc", status, Priority.MED, projectId, 1L, null);
        } catch (TaskValidationException e) {
            throw new IllegalStateException("dato de prueba inválido", e);
        }
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>27s</sub>

### Copilot

La especificación define con claridad la ruta y el contrato. Añadiré el DTO validado, la operación de reasignación en `TaskService` y el manejo 404 en el controller, con pruebas unitarias y web nuevas; no modificaré configuración ni pruebas existentes.

---

<sub>27s</sub>

### `apply_patch`

<details>
<summary>Arguments</summary>

```json
"*** Begin Patch\n*** Add File: src/main/java/com/taskflow/dto/TaskAssigneeUpdateRequest.java\n+package com.taskflow.dto;\n+\n+import jakarta.validation.constraints.NotNull;\n+import jakarta.validation.constraints.Positive;\n+\n+/**\n+ * TaskAssigneeUpdateRequest — el cuerpo del PATCH /tasks/{id}/assignee.\n+ * El único campo que este endpoint puede cambiar es el responsable.\n+ */\n+public record TaskAssigneeUpdateRequest(\n+\n+        @NotNull(message = \"El responsable es obligatorio.\")\n+        @Positive(message = \"El assigneeId debe ser mayor que cero.\")\n+        Long assigneeId\n+) {\n+}\n*** Update File: src/main/java/com/taskflow/service/TaskService.java\n@@\n     public Task cambiarStatus(Long id, TaskStatus nuevoStatus) {\n         Task task = repository.findById(id)\n                 .orElseThrow(() -> new TaskNotFoundException(id));\n         try {\n             task.setStatus(nuevoStatus);\n@@\n         return repository.save(task);\n     }\n \n+    /**\n+     * Cambia solo el responsable de una tarea ya encontrada. Una tarea DONE conserva a quien la terminó.\n+     */\n+    public Task reasignar(Task tarea, Long assigneeId) {\n+        if (tarea.getStatus() == TaskStatus.DONE) {\n+            throw new TaskStateException(\"No se puede reasignar una tarea terminada.\");\n+        }\n+        tarea.setAssigneeId(assigneeId);\n+        return repository.save(tarea);\n+    }\n+\n     /**\n      * Completa una tarea (la pasa a DONE). DELEGA en cambiarStatus(id, DONE): un\n      * solo camino para \"cambiar de estado\", que además hereda la traducción a 422.\n      */\n*** Update File: src/main/java/com/taskflow/controller/TaskController.java\n@@\n import com.taskflow.dto.TaskRequest;\n import com.taskflow.dto.TaskResponse;\n+import com.taskflow.dto.TaskAssigneeUpdateRequest;\n import com.taskflow.dto.TaskStatusUpdateRequest;\n@@\n     public TaskResponse patchStatus(@PathVariable(\"id\") Long id,\n                                     @Valid @RequestBody TaskStatusUpdateRequest request) {\n         Task actualizada = taskService.cambiarStatus(id, request.status());\n         return TaskMapper.aResponse(actualizada);\n     }\n+\n+    /** PATCH /tasks/{id}/assignee — cambia solo el responsable; 404 o 422 uniforme si corresponde. */\n+    @Operation(summary = \"Cambia el responsable de una tarea\",\n+            description = \"Actualiza solo el assigneeId. 404 si la tarea no existe, 422 si está terminada y 400 si el id no es positivo.\")\n+    @PatchMapping(\"/tasks/{id}/assignee\")\n+    public TaskResponse patchAssignee(@PathVariable(\"id\") Long id,\n+                                      @Valid @RequestBody TaskAssigneeUpdateRequest request) {\n+        Task tarea = taskService.buscarPorId(id)\n+                .orElseThrow(() -> new TaskNotFoundException(id));\n+        return TaskMapper.aResponse(taskService.reasignar(tarea, request.assigneeId()));\n+    }\n }\n*** Add File: src/test/java/com/taskflow/unit/ReasignarTareaServiceTest.java\n+package com.taskflow.unit;\n+\n+import com.taskflow.exception.TaskStateException;\n+import com.taskflow.exception.TaskValidationException;\n+import com.taskflow.model.Priority;\n+import com.taskflow.model.Task;\n+import com.taskflow.model.TaskStatus;\n+import com.taskflow.repository.TaskRepository;\n+import com.taskflow.service.TaskService;\n+import org.junit.jupiter.api.Test;\n+import org.junit.jupiter.api.extension.ExtendWith;\n+import org.mockito.ArgumentCaptor;\n+import org.mockito.InjectMocks;\n+import org.mockito.Mock;\n+import org.mockito.junit.jupiter.MockitoExtension;\n+\n+import static org.junit.jupiter.api.Assertions.assertEquals;\n+import static org.junit.jupiter.api.Assertions.assertSame;\n+import static org.junit.jupiter.api.Assertions.assertThrows;\n+import static org.mockito.ArgumentMatchers.any;\n+import static org.mockito.Mockito.never;\n+import static org.mockito.Mockito.verify;\n+\n+/** Unit de TaskService.reasignar: comprueba la mutación y la regla de tareas terminadas. */\n+@ExtendWith(MockitoExtension.class)\n+class ReasignarTareaServiceTest {\n+\n+    @Mock\n+    private TaskRepository repository;\n+\n+    @InjectMocks\n+    private TaskService service;\n+\n+    @Test\n+    void reasignar_tareaSinResponsable_guardaElResponsableSolicitado() throws TaskValidationException {\n+        Task tarea = new Task(4L, \"Revisar el informe\", \"desc\", TaskStatus.TODO,\n+                Priority.MED, 1L, null, null);\n+\n+        service.reasignar(tarea, 2L);\n+\n+        ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);\n+        verify(repository).save(captor.capture());\n+        assertSame(tarea, captor.getValue());\n+        assertEquals(2L, captor.getValue().getAssigneeId());\n+    }\n+\n+    @Test\n+    void reasignar_tareaTerminada_lanzaTaskStateExceptionYNoGuarda() throws TaskValidationException {\n+        Task tarea = new Task(2L, \"Tarea terminada\", \"desc\", TaskStatus.DONE,\n+                Priority.MED, 1L, 1L, null);\n+\n+        TaskStateException exception = assertThrows(TaskStateException.class,\n+                () -> service.reasignar(tarea, 3L));\n+\n+        assertEquals(\"No se puede reasignar una tarea terminada.\", exception.getMessage());\n+        verify(repository, never()).save(any(Task.class));\n+    }\n+}\n*** Add File: src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java\n+package com.taskflow.slice;\n+\n+import com.taskflow.controller.TaskController;\n+import com.taskflow.exception.TaskStateException;\n+import com.taskflow.exception.TaskValidationException;\n+import com.taskflow.model.Priority;\n+import com.taskflow.model.Task;\n+import com.taskflow.model.TaskStatus;\n+import com.taskflow.security.JwtAuthenticationFilter;\n+import com.taskflow.service.ProjectService;\n+import com.taskflow.service.TaskService;\n+import org.junit.jupiter.api.Test;\n+import org.springframework.beans.factory.annotation.Autowired;\n+import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;\n+import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;\n+import org.springframework.http.MediaType;\n+import org.springframework.test.context.bean.override.mockito.MockitoBean;\n+import org.springframework.test.web.servlet.MockMvc;\n+\n+import java.util.Optional;\n+\n+import static org.mockito.ArgumentMatchers.any;\n+import static org.mockito.ArgumentMatchers.eq;\n+import static org.mockito.Mockito.never;\n+import static org.mockito.Mockito.verify;\n+import static org.mockito.Mockito.when;\n+import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;\n+import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;\n+import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;\n+\n+/** Slice web de PATCH /tasks/{id}/assignee: contrato HTTP y validación de entrada. */\n+@WebMvcTest(TaskController.class)\n+@AutoConfigureMockMvc(addFilters = false)\n+class ReasignarTareaControllerTest {\n+\n+    @Autowired\n+    private MockMvc mockMvc;\n+\n+    @MockitoBean\n+    private TaskService taskService;\n+\n+    @MockitoBean\n+    private ProjectService projectService;\n+\n+    @MockitoBean\n+    private JwtAuthenticationFilter jwtAuthenticationFilter;\n+\n+    @Test\n+    void patchAssignee_valido_devuelve200ConElResponsableSolicitado() throws Exception {\n+        when(taskService.buscarPorId(4L)).thenReturn(Optional.of(tarea(4L, null, TaskStatus.TODO)));\n+        when(taskService.reasignar(any(Task.class), eq(2L)))\n+                .thenReturn(tarea(4L, 2L, TaskStatus.TODO));\n+\n+        mockMvc.perform(patch(\"/tasks/4/assignee\")\n+                        .contentType(MediaType.APPLICATION_JSON)\n+                        .content(\"{\\\"assigneeId\\\":2}\"))\n+                .andExpect(status().isOk())\n+                .andExpect(jsonPath(\"$.assigneeId\").value(2));\n+    }\n+\n+    @Test\n+    void patchAssignee_tareaTerminada_devuelve422() throws Exception {\n+        when(taskService.buscarPorId(2L)).thenReturn(Optional.of(tarea(2L, 1L, TaskStatus.DONE)));\n+        when(taskService.reasignar(any(Task.class), eq(3L)))\n+                .thenThrow(new TaskStateException(\"No se puede reasignar una tarea terminada.\"));\n+\n+        mockMvc.perform(patch(\"/tasks/2/assignee\")\n+                        .contentType(MediaType.APPLICATION_JSON)\n+                        .content(\"{\\\"assigneeId\\\":3}\"))\n+                .andExpect(status().isUnprocessableEntity())\n+                .andExpect(jsonPath(\"$.status\").value(422))\n+                .andExpect(jsonPath(\"$.message\").value(\"No se puede reasignar una tarea terminada.\"));\n+    }\n+\n+    @Test\n+    void patchAssignee_tareaInexistente_devuelve404() throws Exception {\n+        when(taskService.buscarPorId(99L)).thenReturn(Optional.empty());\n+\n+        mockMvc.perform(patch(\"/tasks/99/assignee\")\n+                        .contentType(MediaType.APPLICATION_JSON)\n+                        .content(\"{\\\"assigneeId\\\":2}\"))\n+                .andExpect(status().isNotFound())\n+                .andExpect(jsonPath(\"$.status\").value(404));\n+    }\n+\n+    @Test\n+    void patchAssignee_sinAssigneeId_devuelve400YNoReasigna() throws Exception {\n+        mockMvc.perform(patch(\"/tasks/6/assignee\")\n+                        .contentType(MediaType.APPLICATION_JSON)\n+                        .content(\"{}\"))\n+                .andExpect(status().isBadRequest())\n+                .andExpect(jsonPath(\"$.errors[0]\").value(org.hamcrest.Matchers.containsString(\"assigneeId\")));\n+\n+        verify(taskService, never()).reasignar(any(Task.class), any(Long.class));\n+    }\n+\n+    private Task tarea(Long id, Long assigneeId, TaskStatus status) {\n+        try {\n+            return new Task(id, \"Tarea \" + id, \"desc\", status, Priority.MED, 1L, assigneeId, null);\n+        } catch (TaskValidationException e) {\n+            throw new IllegalStateException(\"dato de prueba inválido\", e);\n+        }\n+    }\n+}\n*** End Patch\n"
```

</details>

```
Added 3 file(s): C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\dto\TaskAssigneeUpdateRequest.java, C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\test\java\com\taskflow\unit\ReasignarTareaServiceTest.java, C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java
Modified 2 file(s): C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\service\TaskService.java, C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\controller\TaskController.java

[cost: 2% used · $0.29 left]
```


---

<sub>46s</sub>

### `powershell`

**Ejecutar la suite completa**

<details>
<summary>Arguments</summary>

```json
{
  "command": "mvn -q test",
  "description": "Ejecutar la suite completa",
  "initial_wait": 180,
  "mode": "sync"
}
```

</details>

<details>
<summary>7 lines</summary>

```
Output too large to read at once (30.5 KB). Saved to: C:\Users\Jony\AppData\Local\Temp\1796772399122-copilot-tool-output-31012-8dfc2f17-321b-490e-8c39-ce12b61e2c0a.txt
Consider using tools like rg (for searching), head/tail (for viewing start/end), view with view_range (for specific sections), or jq (for JSON) to examine portions of the output.

Preview (first 500 chars):
17:26:29.913 [main] INFO org.springframework.test.context.support.AnnotationConfigContextLoaderUtils -- Could not detect default configuration classes for test class [com.taskflow.integration.AuthControllerTest]: AuthControllerTest does not declare any static, non-private, non-final, nested classes annotated with @Configuration.
17:26:30.117 [main] INFO org.springframework.boot.test.context.SpringBootTestContextBootstrapper -- Found @SpringBootConfiguration com.taskflow.TaskflowApiApplication fo
<shellId: 1 completed with exit code 0>

[cost: 3% used · $0.29 left]
```

</details>


---

<sub>48s</sub>

### Copilot

La suite completa terminó con código de salida 0. Haré una última comprobación del estado del árbol y del formato del diff para confirmar que solo están los archivos previstos.

---

<sub>48s</sub>

### `powershell` — Failed

**Confirmar alcance y revisar diff**

<details>
<summary>Arguments</summary>

```json
{
  "command": "git status --short; git diff --check",
  "description": "Confirmar alcance y revisar diff"
}
```

</details>

```
Permission denied because no interactive user response was available. Retry in an interactive session so the user can approve it, or try an alternative that does not require this permission.
```


---

<sub>53s</sub>

### Copilot

Implementé `PATCH /tasks/{id}/assignee`: valida `assigneeId`, devuelve 404 si no existe la tarea y 422 si está terminada.

**Archivos creados:** `TaskAssigneeUpdateRequest.java`, `ReasignarTareaServiceTest.java` y `ReasignarTareaControllerTest.java`. **Modificados:** `TaskService.java` y `TaskController.java`. `mvn -q test` terminó correctamente, con código de salida 0.

---

<sub>Generated by [GitHub Copilot CLI](https://github.com/features/copilot/cli)</sub>
