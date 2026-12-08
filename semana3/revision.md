# Copilot CLI Session

> [!NOTE]
> - **Session ID:** `9b1fc9cd-608a-4bbb-9293-eaab889fc525`  
> - **Started:** 8/12/2026, 5:30:38 p.m.  
> - **Duration:** 21s  
> - **Exported:** 8/12/2026, 5:30:59 p.m.  

---

<sub>2s</sub>

### Warning

MCP servers: 1 still pending (taskflow). Open /mcp for details.

---

<sub>2s</sub>

### User

Revisa semana3/proyecto-final.diff contra la especificación specs/assignee.md.

---

<sub>3s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\semana3\\proyecto-final.diff.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\semana3\proyecto-final.diff`

<details>
<summary>245 lines</summary>

```diff
diff --git a/src/main/java/com/taskflow/controller/TaskController.java b/src/main/java/com/taskflow/controller/TaskController.java
index d7353a9..39c3389 100644
--- a/src/main/java/com/taskflow/controller/TaskController.java
+++ b/src/main/java/com/taskflow/controller/TaskController.java
@@ -2,6 +2,7 @@ package com.taskflow.controller;
 
 import com.taskflow.dto.TaskRequest;
 import com.taskflow.dto.TaskResponse;
+import com.taskflow.dto.TaskAssigneeUpdateRequest;
 import com.taskflow.dto.TaskStatusUpdateRequest;
 import com.taskflow.exception.ProjectNotFoundException;
 import com.taskflow.exception.TaskNotFoundException;
@@ -151,4 +152,15 @@ public class TaskController {
         Task actualizada = taskService.cambiarStatus(id, request.status());
         return TaskMapper.aResponse(actualizada);
     }
+
+    /** PATCH /tasks/{id}/assignee — cambia solo el responsable; 404 o 422 uniforme si corresponde. */
+    @Operation(summary = "Cambia el responsable de una tarea",
+            description = "Actualiza solo el assigneeId. 404 si la tarea no existe, 422 si está terminada y 400 si el id no es positivo.")
+    @PatchMapping("/tasks/{id}/assignee")
+    public TaskResponse patchAssignee(@PathVariable("id") Long id,
+                                      @Valid @RequestBody TaskAssigneeUpdateRequest request) {
+        Task tarea = taskService.buscarPorId(id)
+                .orElseThrow(() -> new TaskNotFoundException(id));
+        return TaskMapper.aResponse(taskService.reasignar(tarea, request.assigneeId()));
+    }
 }
diff --git a/src/main/java/com/taskflow/dto/TaskAssigneeUpdateRequest.java b/src/main/java/com/taskflow/dto/TaskAssigneeUpdateRequest.java
new file mode 100644
index 0000000..56cc1db
--- /dev/null
+++ b/src/main/java/com/taskflow/dto/TaskAssigneeUpdateRequest.java
@@ -0,0 +1,16 @@
+package com.taskflow.dto;
+
+import jakarta.validation.constraints.NotNull;
+import jakarta.validation.constraints.Positive;
+
+/**
+ * TaskAssigneeUpdateRequest — el cuerpo del PATCH /tasks/{id}/assignee.
+ * El único campo que este endpoint puede cambiar es el responsable.
+ */
+public record TaskAssigneeUpdateRequest(
+
+        @NotNull(message = "El responsable es obligatorio.")
+        @Positive(message = "El assigneeId debe ser mayor que cero.")
+        Long assigneeId
+) {
+}
diff --git a/src/main/java/com/taskflow/service/TaskService.java b/src/main/java/com/taskflow/service/TaskService.java
index b49a2d2..9222fd2 100644
--- a/src/main/java/com/taskflow/service/TaskService.java
+++ b/src/main/java/com/taskflow/service/TaskService.java
@@ -86,6 +86,17 @@ public class TaskService {
         return repository.save(task);
     }
 
+    /**
+     * Cambia solo el responsable de una tarea ya encontrada. Una tarea DONE conserva a quien la terminó.
+     */
+    public Task reasignar(Task tarea, Long assigneeId) {
+        if (tarea.getStatus() == TaskStatus.DONE) {
+            throw new TaskStateException("No se puede reasignar una tarea terminada.");
+        }
+        tarea.setAssigneeId(assigneeId);
+        return repository.save(tarea);
+    }
+
     /**
      * Completa una tarea (la pasa a DONE). DELEGA en cambiarStatus(id, DONE): un
      * solo camino para "cambiar de estado", que además hereda la traducción a 422.
diff --git a/src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java b/src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java
new file mode 100644
index 0000000..ebf0ddf
--- /dev/null
+++ b/src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java
@@ -0,0 +1,104 @@
+package com.taskflow.slice;
+
+import com.taskflow.controller.TaskController;
+import com.taskflow.exception.TaskStateException;
+import com.taskflow.exception.TaskValidationException;
+import com.taskflow.model.Priority;
+import com.taskflow.model.Task;
+import com.taskflow.model.TaskStatus;
+import com.taskflow.security.JwtAuthenticationFilter;
+import com.taskflow.service.ProjectService;
+import com.taskflow.service.TaskService;
+import org.junit.jupiter.api.Test;
+import org.springframework.beans.factory.annotation.Autowired;
+import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
+import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
+import org.springframework.http.MediaType;
+import org.springframework.test.context.bean.override.mockito.MockitoBean;
+import org.springframework.test.web.servlet.MockMvc;
+
+import java.util.Optional;
+
+import static org.mockito.ArgumentMatchers.any;
+import static org.mockito.ArgumentMatchers.eq;
+import static org.mockito.Mockito.never;
+import static org.mockito.Mockito.verify;
+import static org.mockito.Mockito.when;
+import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
+import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
+import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
+
+/** Slice web de PATCH /tasks/{id}/assignee: contrato HTTP y validación de entrada. */
+@WebMvcTest(TaskController.class)
+@AutoConfigureMockMvc(addFilters = false)
+class ReasignarTareaControllerTest {
+
+    @Autowired
+    private MockMvc mockMvc;
+
+    @MockitoBean
+    private TaskService taskService;
+
+    @MockitoBean
+    private ProjectService projectService;
+
+    @MockitoBean
+    private JwtAuthenticationFilter jwtAuthenticationFilter;
+
+    @Test
+    void patchAssignee_valido_devuelve200ConElResponsableSolicitado() throws Exception {
+        when(taskService.buscarPorId(4L)).thenReturn(Optional.of(tarea(4L, null, TaskStatus.TODO)));
+        when(taskService.reasignar(any(Task.class), eq(2L)))
+                .thenReturn(tarea(4L, 2L, TaskStatus.TODO));
+
+        mockMvc.perform(patch("/tasks/4/assignee")
+                        .contentType(MediaType.APPLICATION_JSON)
+                        .content("{\"assigneeId\":2}"))
+                .andExpect(status().isOk())
+                .andExpect(jsonPath("$.assigneeId").value(2));
+    }
+
+    @Test
+    void patchAssignee_tareaTerminada_devuelve422() throws Exception {
+        when(taskService.buscarPorId(2L)).thenReturn(Optional.of(tarea(2L, 1L, TaskStatus.DONE)));
+        when(taskService.reasignar(any(Task.class), eq(3L)))
+                .thenThrow(new TaskStateException("No se puede reasignar una tarea terminada."));
+
+        mockMvc.perform(patch("/tasks/2/assignee")
+                        .contentType(MediaType.APPLICATION_JSON)
+                        .content("{\"assigneeId\":3}"))
+                .andExpect(status().isUnprocessableEntity())
+                .andExpect(jsonPath("$.status").value(422))
+                .andExpect(jsonPath("$.message").value("No se puede reasignar una tarea terminada."));
+    }
+
+    @Test
+    void patchAssignee_tareaInexistente_devuelve404() throws Exception {
+        when(taskService.buscarPorId(99L)).thenReturn(Optional.empty());
+
+        mockMvc.perform(patch("/tasks/99/assignee")
+                        .contentType(MediaType.APPLICATION_JSON)
+                        .content("{\"assigneeId\":2}"))
+                .andExpect(status().isNotFound())
+                .andExpect(jsonPath("$.status").value(404));
+    }
+
+    @Test
+    void patchAssignee_sinAssigneeId_devuelve400YNoReasigna() throws Exception {
+        mockMvc.perform(patch("/tasks/6/assignee")
+                        .contentType(MediaType.APPLICATION_JSON)
+                        .content("{}"))
+                .andExpect(status().isBadRequest())
+                .andExpect(jsonPath("$.errors[0]").value(org.hamcrest.Matchers.containsString("assigneeId")));
+
+        verify(taskService, never()).reasignar(any(Task.class), any(Long.class));
+    }
+
+    private Task tarea(Long id, Long assigneeId, TaskStatus status) {
+        try {
+            return new Task(id, "Tarea " + id, "desc", status, Priority.MED, 1L, assigneeId, null);
+        } catch (TaskValidationException e) {
+            throw new IllegalStateException("dato de prueba inválido", e);
+        }
+    }
+}
diff --git a/src/test/java/com/taskflow/unit/ReasignarTareaServiceTest.java b/src/test/java/com/taskflow/unit/ReasignarTareaServiceTest.java
new file mode 100644
index 0000000..2a534e0
--- /dev/null
+++ b/src/test/java/com/taskflow/unit/ReasignarTareaServiceTest.java
@@ -0,0 +1,58 @@
+package com.taskflow.unit;
+
+import com.taskflow.exception.TaskStateException;
+import com.taskflow.exception.TaskValidationException;
+import com.taskflow.model.Priority;
+import com.taskflow.model.Task;
+import com.taskflow.model.TaskStatus;
+import com.taskflow.repository.TaskRepository;
+import com.taskflow.service.TaskService;
+import org.junit.jupiter.api.Test;
+import org.junit.jupiter.api.extension.ExtendWith;
+import org.mockito.ArgumentCaptor;
+import org.mockito.InjectMocks;
+import org.mockito.Mock;
+import org.mockito.junit.jupiter.MockitoExtension;
+
+import static org.junit.jupiter.api.Assertions.assertEquals;
+import static org.junit.jupiter.api.Assertions.assertSame;
+import static org.junit.jupiter.api.Assertions.assertThrows;
+import static org.mockito.ArgumentMatchers.any;
+import static org.mockito.Mockito.never;
+import static org.mockito.Mockito.verify;
+
+/** Unit de TaskService.reasignar: comprueba la mutación y la regla de tareas terminadas. */
+@ExtendWith(MockitoExtension.class)
+class ReasignarTareaServiceTest {
+
+    @Mock
+    private TaskRepository repository;
+
+    @InjectMocks
+    private TaskService service;
+
+    @Test
+    void reasignar_tareaSinResponsable_guardaElResponsableSolicitado() throws TaskValidationException {
+        Task tarea = new Task(4L, "Revisar el informe", "desc", TaskStatus.TODO,
+                Priority.MED, 1L, null, null);
+
+        service.reasignar(tarea, 2L);
+
+        ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
+        verify(repository).save(captor.capture());
+        assertSame(tarea, captor.getValue());
+        assertEquals(2L, captor.getValue().getAssigneeId());
+    }
+
+    @Test
+    void reasignar_tareaTerminada_lanzaTaskStateExceptionYNoGuarda() throws TaskValidationException {
+        Task tarea = new Task(2L, "Tarea terminada", "desc", TaskStatus.DONE,
+                Priority.MED, 1L, 1L, null);
+
+        TaskStateException exception = assertThrows(TaskStateException.class,
+                () -> service.reasignar(tarea, 3L));
+
+        assertEquals("No se puede reasignar una tarea terminada.", exception.getMessage());
+        verify(repository, never()).save(any(Task.class));
+    }
+}


[cost: 0% used · $0.30 left]
```

</details>


---

<sub>5s</sub>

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


[cost: 0% used · $0.30 left]
````

</details>


---

<sub>5s</sub>

### `rg`

**class TaskController|reasignar\\(|buscarPorId\\(|class TaskService|setAssigneeId|TaskStateException|TaskAssigneeUpdateRequest**

`"class TaskController|reasignar\(|buscarPorId\(|class TaskService|setAssigneeId|TaskStateException|TaskAssigneeUpdateRequest" in *.java (src)`

<details>
<summary>361 matches</summary>

```
[grep content: 151 matches across 15 file(s) under C:/Users/Jony/taskflow-copilot-jonathanagraz-cloud/src; delimited groups]

main/java/com/taskflow/model/Task.java (1 match(es)):
  220-         this.priority = priority;
  221-     }
  222- 
  223:     public void setAssigneeId(Long assigneeId) {
  224-         this.assigneeId = assigneeId;
  225-     }
  226- 

main/java/com/taskflow/dto/TaskAssigneeUpdateRequest.java (2 match(es)):
  4- import jakarta.validation.constraints.Positive;
  5- 
  6- /**
  7:  * TaskAssigneeUpdateRequest — el cuerpo del PATCH /tasks/{id}/assignee.
  8-  * El único campo que este endpoint puede cambiar es el responsable.
  9-  */
  10: public record TaskAssigneeUpdateRequest(
  11- 
  12-         @NotNull(message = "El responsable es obligatorio.")
  13-         @Positive(message = "El assigneeId debe ser mayor que cero.")

main/java/com/taskflow/advice/GlobalExceptionHandler.java (4 match(es)):
  3- import com.taskflow.dto.ErrorResponse;
  4- import com.taskflow.exception.ProjectNotFoundException;
  5- import com.taskflow.exception.TaskNotFoundException;
  6: import com.taskflow.exception.TaskStateException;
  7- import com.taskflow.exception.TaskValidationException;
  8- import com.taskflow.exception.UsernameAlreadyExistsException;
  9- import org.springframework.http.HttpStatus;
  83-     /**
  84-      * 422 — el request es sintácticamente impecable, pero el ESTADO del dominio no permite la
  85-      * operación ("no DONE sin assignee"). TaskService.cambiarStatus tradujo la TaskValidationException
  86:      * de setStatus a esta TaskStateException. Es la distinción de diseño frente al 400.
  87-      */
  88:     @ExceptionHandler(TaskStateException.class)
  89:     public ResponseEntity<ErrorResponse> handleState(TaskStateException ex) {
  90-         return construir(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), List.of());
  91-     }
  92- 

test/java/com/taskflow/slice/ProjectControllerTest.java (2 match(es)):
  74- 
  75-     @Test
  76-     void getProject_inexistente_retorna404() throws Exception {
  77:         when(projectService.buscarPorId(999L)).thenReturn(Optional.empty());
  78- 
  79-         mockMvc.perform(get("/projects/999"))
  80-                 .andExpect(status().isNotFound())
  83- 
  84-     @Test
  85-     void getTareasDeProyecto_conTareas_retorna200() throws Exception {
  86:         when(projectService.buscarPorId(1L)).thenReturn(Optional.of(new Project(1L, "P", "d", 1L, null)));
  87-         when(projectService.tareasDe(1L)).thenReturn(List.of(
  88-                 tarea(1L, "T-1"), tarea(2L, "T-2")));
  89- 

test/java/com/taskflow/slice/ProjectSummaryControllerTest.java (2 match(es)):
  37- 
  38-     @Test
  39-     void getSummary_existente_devuelve200ConCadaCampo() throws Exception {
  40:         when(projectService.buscarPorId(2L))
  41-                 .thenReturn(Optional.of(new Project(2L, "App Móvil", "d", 1L, null)));
  42-         when(projectService.resumen(any(Project.class))).thenReturn(new ProjectSummaryResponse(
  43-                 2L, "App Móvil", 4,
  56- 
  57-     @Test
  58-     void getSummary_proyectoInexistente_devuelve404() throws Exception {
  59:         when(projectService.buscarPorId(99L)).thenReturn(Optional.empty());
  60- 
  61-         mockMvc.perform(get("/projects/99/summary"))
  62-                 .andExpect(status().isNotFound())

test/java/com/taskflow/unit/TaskServiceTest.java (27 match(es)):
  2- 
  3- import com.taskflow.dto.TaskRequest;
  4- import com.taskflow.exception.TaskNotFoundException;
  5: import com.taskflow.exception.TaskStateException;
  6- import com.taskflow.exception.TaskValidationException;
  7- import com.taskflow.model.Priority;
  8- import com.taskflow.model.Task;
  46-  *     (UnnecessaryStubbingException) -> aquí cada stub tiene propósito.
  47-  */
  48- @ExtendWith(MockitoExtension.class)
  49: class TaskServiceTest {
  50- 
  51-     @Mock
  52-     private TaskRepository repository;
  119-         }
  120- 
  121-         @Test
  122:         void cambiarStatus_sinAssignee_lanzaTaskStateExceptionYNoGuarda() {
  123:             // Sin assignee, setStatus(DONE) lanza la checked; cambiarStatus la TRADUCE a TaskStateException.
  124-             // La traducción, probada EN AISLAMIENTO (sin HTTP, sin BD).
  125-             Task sinAssignee = tarea(2L, "Sin responsable", null);
  126-             when(repository.findById(2L)).thenReturn(Optional.of(sinAssignee));
  127- 
  128:             assertThrows(TaskStateException.class,
  129-                     () -> service.cambiarStatus(2L, TaskStatus.DONE));
  130-             // El never() es el assert más valioso del bloque: la regla PROHIBIÓ persistir.
  131-             verify(repository, never()).save(any(Task.class));

main/java/com/taskflow/controller/ProjectController.java (21 match(es)):
  62-             description = "200 con el ProjectResponse; 404 uniforme si el id no existe.")
  63-     @GetMapping("/projects/{id}")
  64-     public ProjectResponse getProject(@PathVariable("id") Long id) {
  65:         Project proyecto = projectService.buscarPorId(id)
  66-                 .orElseThrow(() -> new ProjectNotFoundException(id));
  67-         return ProjectMapper.aResponse(proyecto);
  68-     }
  78-     public List<TaskResponse> getTareasDeProyecto(
  79-             @PathVariable("id") Long id,
  80-             @RequestParam(name = "status", required = false) TaskStatus status) {   // status: opcional
  81:         projectService.buscarPorId(id)
  82-                 .orElseThrow(() -> new ProjectNotFoundException(id));
  83-         List<Task> tareas = projectService.tareasDe(id);
  84-         if (status != null) {                          // filtro opcional por estado
  92-             description = "Devuelve el total, el conteo por estado y las tareas vencidas; 404 si el proyecto no existe.")
  93-     @GetMapping("/projects/{id}/summary")
  94-     public ProjectSummaryResponse getSummary(@PathVariable("id") Long id) {
  95:         Project proyecto = projectService.buscarPorId(id)
  96-                 .orElseThrow(() -> new ProjectNotFoundException(id));
  97-         return projectService.resumen(proyecto);
  98-     }

test/java/com/taskflow/slice/TaskControllerTest.java (7 match(es)):
  2- 
  3- import com.taskflow.controller.TaskController;
  4- import com.taskflow.exception.TaskNotFoundException;
  5: import com.taskflow.exception.TaskStateException;
  6- import com.taskflow.exception.TaskValidationException;
  7- import com.taskflow.model.Priority;
  8- import com.taskflow.model.Project;
  61-  */
  62- @WebMvcTest(TaskController.class)
  63- @AutoConfigureMockMvc(addFilters = false)
  64: class TaskControllerTest {
  65- 
  66-     @Autowired
  67-     private MockMvc mockMvc;
  120- 
  121-     @Test
  122-     void getTaskPorId_existente_retorna200ConElTitulo() throws Exception {
  123:         when(taskService.buscarPorId(1L)).thenReturn(Optional.of(tarea(1L, "Diseñar esquema de BD", TaskStatus.TODO)));
  124- 
  125-         mockMvc.perform(get("/tasks/1"))
  126-                 .andExpect(status().isOk())
  131-     @Test
  132-     void getTaskPorId_inexistente_retorna404() throws Exception {
  133-         // El service dice "no está" (Optional vacío); el controller lanza -> el advice (SÍ vive en el slice) responde 404.
  134:         when(taskService.buscarPorId(999L)).thenReturn(Optional.empty());
  135- 
  136-         mockMvc.perform(get("/tasks/999"))
  137-                 .andExpect(status().isNotFound())
  142- 
  143-     @Test
  144-     void postTask_valida_devuelve201ConLocation() throws Exception {
  145:         when(projectService.buscarPorId(1L)).thenReturn(Optional.of(new Project(1L, "P", "d", 1L, null)));
  146-         when(taskService.crear(any(), eq(1L)))
  147-                 .thenReturn(tareaCon(10L, "Redactar el informe trimestral", TaskStatus.TODO, 1L));
  148- 
  186- 
  187-     @Test
  188-     void patchStatus_sinAssignee_devuelve422() throws Exception {
  189:         // El service (mockeado) traduce la regla a TaskStateException; el advice la mapea a 422.
  190-         when(taskService.cambiarStatus(6L, TaskStatus.DONE))
  191:                 .thenThrow(new TaskStateException("No se puede marcar DONE sin responsable."));
  192- 
  193-         mockMvc.perform(patch("/tasks/6/status")
  194-                         .contentType(MediaType.APPLICATION_JSON)

main/java/com/taskflow/controller/TaskController.java (8 match(es)):
  2- 
  3- import com.taskflow.dto.TaskRequest;
  4- import com.taskflow.dto.TaskResponse;
  5: import com.taskflow.dto.TaskAssigneeUpdateRequest;
  6- import com.taskflow.dto.TaskStatusUpdateRequest;
  7- import com.taskflow.exception.ProjectNotFoundException;
  8- import com.taskflow.exception.TaskNotFoundException;
  45-  */
  46- @RestController
  47- @Tag(name = "Tasks", description = "CRUD de tareas: crear bajo un proyecto, leer, reemplazar, cambiar estado y borrar.")
  48: public class TaskController {
  49- 
  50-     private final TaskService taskService;
  51-     private final ProjectService projectService;
  94-             description = "200 con el TaskResponse; 404 uniforme si el id no existe.")
  95-     @GetMapping("/tasks/{id}")
  96-     public TaskResponse getTaskPorId(@PathVariable("id") Long id) {
  97:         Task task = taskService.buscarPorId(id)
  98-                 .orElseThrow(() -> new TaskNotFoundException(id));
  99-         return TaskMapper.aResponse(task);
  100-     }
  110-     public ResponseEntity<TaskResponse> createTask(@PathVariable("projectId") Long projectId,
  111-                                                    @Valid @RequestBody TaskRequest request)
  112-             throws TaskValidationException {
  113:         projectService.buscarPorId(projectId)
  114-                 .orElseThrow(() -> new ProjectNotFoundException(projectId));
  115-         Task creada = taskService.crear(request, projectId);
  116-         URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
  142- 
  143-     /**
  144-      * PATCH /tasks/{id}/status — cambia SOLO el estado. 200 con TaskResponse; 404 si no existe; y
  145:      * 422 si la regla de estado lo prohíbe (DONE sin assignee), vía TaskStateException.
  146-      */
  147-     @Operation(summary = "Cambia el estado de una tarea",
  148-             description = "TODO/IN_PROGRESS/DONE. Pasar a DONE sin responsable responde 422.")
  158-             description = "Actualiza solo el assigneeId. 404 si la tarea no existe, 422 si está terminada y 400 si el id no es positivo.")
  159-     @PatchMapping("/tasks/{id}/assignee")
  160-     public TaskResponse patchAssignee(@PathVariable("id") Long id,
  161:                                       @Valid @RequestBody TaskAssigneeUpdateRequest request) {
  162:         Task tarea = taskService.buscarPorId(id)
  163-                 .orElseThrow(() -> new TaskNotFoundException(id));
  164:         return TaskMapper.aResponse(taskService.reasignar(tarea, request.assigneeId()));
  165-     }
  166- }

test/java/com/taskflow/unit/ReasignarTareaServiceTest.java (5 match(es)):
  1- package com.taskflow.unit;
  2- 
  3: import com.taskflow.exception.TaskStateException;
  4- import com.taskflow.exception.TaskValidationException;
  5- import com.taskflow.model.Priority;
  6- import com.taskflow.model.Task;
  36-         Task tarea = new Task(4L, "Revisar el informe", "desc", TaskStatus.TODO,
  37-                 Priority.MED, 1L, null, null);
  38- 
  39:         service.reasignar(tarea, 2L);
  40- 
  41-         ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
  42-         verify(repository).save(captor.capture());
  45-     }
  46- 
  47-     @Test
  48:     void reasignar_tareaTerminada_lanzaTaskStateExceptionYNoGuarda() throws TaskValidationException {
  49-         Task tarea = new Task(2L, "Tarea terminada", "desc", TaskStatus.DONE,
  50-                 Priority.MED, 1L, 1L, null);
  51- 
  52:         TaskStateException exception = assertThrows(TaskStateException.class,
  53:                 () -> service.reasignar(tarea, 3L));
  54- 
  55-         assertEquals("No se puede reasignar una tarea terminada.", exception.getMessage());
  56-         verify(repository, never()).save(any(Task.class));

test/java/com/taskflow/slice/ReasignarTareaControllerTest.java (8 match(es)):
  1- package com.taskflow.slice;
  2- 
  3- import com.taskflow.controller.TaskController;
  4: import com.taskflow.exception.TaskStateException;
  5- import com.taskflow.exception.TaskValidationException;
  6- import com.taskflow.model.Priority;
  7- import com.taskflow.model.Task;
  47- 
  48-     @Test
  49-     void patchAssignee_valido_devuelve200ConElResponsableSolicitado() throws Exception {
  50:         when(taskService.buscarPorId(4L)).thenReturn(Optional.of(tarea(4L, null, TaskStatus.TODO)));
  51:         when(taskService.reasignar(any(Task.class), eq(2L)))
  52-                 .thenReturn(tarea(4L, 2L, TaskStatus.TODO));
  53- 
  54-         mockMvc.perform(patch("/tasks/4/assignee")
  60- 
  61-     @Test
  62-     void patchAssignee_tareaTerminada_devuelve422() throws Exception {
  63:         when(taskService.buscarPorId(2L)).thenReturn(Optional.of(tarea(2L, 1L, TaskStatus.DONE)));
  64:         when(taskService.reasignar(any(Task.class), eq(3L)))
  65:                 .thenThrow(new TaskStateException("No se puede reasignar una tarea terminada."));
  66- 
  67-         mockMvc.perform(patch("/tasks/2/assignee")
  68-                         .contentType(MediaType.APPLICATION_JSON)
  74- 
  75-     @Test
  76-     void patchAssignee_tareaInexistente_devuelve404() throws Exception {
  77:         when(taskService.buscarPorId(99L)).thenReturn(Optional.empty());
  78- 
  79-         mockMvc.perform(patch("/tasks/99/assignee")
  80-                         .contentType(MediaType.APPLICATION_JSON)
  91-                 .andExpect(status().isBadRequest())
  92-                 .andExpect(jsonPath("$.errors[0]").value(org.hamcrest.Matchers.containsString("assigneeId")));
  93- 
  94:         verify(taskService, never()).reasignar(any(Task.class), any(Long.class));
  95-     }
  96- 
  97-     private Task tarea(Long id, Long assigneeId, TaskStatus status) {

main/java/com/taskflow/service/ProjectService.java (7 match(es)):
  50-     }
  51- 
  52-     /** Un proyecto por id (el Optional sube tal cual: el controller decide 404 vs 200). */
  53:     public Optional<Project> buscarPorId(Long id) {
  54-         return projectRepository.findById(id);
  55-     }
  56- 

main/java/com/taskflow/service/TaskService.java (53 match(es)):
  2- 
  3- import com.taskflow.dto.TaskRequest;
  4- import com.taskflow.exception.TaskNotFoundException;
  5: import com.taskflow.exception.TaskStateException;
  6- import com.taskflow.exception.TaskValidationException;
  7- import com.taskflow.mapper.TaskMapper;
  8- import com.taskflow.model.Priority;
  24-  *   - reemplazar (PUT), eliminar (DELETE) y cambiarStatus (PATCH); completar(...) DELEGA en
  25-  *     cambiarStatus.
  26-  *   - cambiarStatus TRADUCE la checked TaskValidationException que lanza setStatus a la unchecked
  27:  *     TaskStateException -> el advice la mapea a 422. Sin tocar el dominio.
  28-  *
  29-  * La existencia del proyecto al crear (404) se valida en el controller (contra ProjectService): este
  30-  * service no depende del repositorio de proyectos, y así el filtrado por proyecto vive solo en
  31-  * ProjectService.tareasDe.
  32-  */
  33- @Service
  34: public class TaskService {
  35- 
  36-     private final TaskRepository repository;
  37- 
  73-     /**
  74-      * Cambia el estado (PATCH): busca la tarea (404 si no existe) y aplica setStatus, que puede lanzar
  75-      * la CHECKED TaskValidationException por la regla "no DONE sin assignee". La CAPTURA y la TRADUCE
  76:      * a la unchecked TaskStateException -> el advice la mapea a 422. El dominio (setStatus) no se toca.
  77-      */
  78-     public Task cambiarStatus(Long id, TaskStatus nuevoStatus) {
  79-         Task task = repository.findById(id)
  81-         try {
  82-             task.setStatus(nuevoStatus);
  83-         } catch (TaskValidationException e) {
  84:             throw new TaskStateException(e.getMessage());
  85-         }
  86-         return repository.save(task);
  87-     }
  89-     /**
  90-      * Cambia solo el responsable de una tarea ya encontrada. Una tarea DONE conserva a quien la terminó.
  91-      */
  92:     public Task reasignar(Task tarea, Long assigneeId) {
  93-         if (tarea.getStatus() == TaskStatus.DONE) {
  94:             throw new TaskStateException("No se puede reasignar una tarea terminada.");
  95-         }
  96:         tarea.setAssigneeId(assigneeId);
  97-         return repository.save(tarea);
  98-     }
  99- 
  146-     }
  147- 
  148-     /** Busca una tarea por id: delega en el repositorio y deja subir el Optional TAL CUAL. */
  149:     public Optional<Task> buscarPorId(Long id) {
  150-         return repository.findById(id);
  151-     }
  152- 

main/java/com/taskflow/exception/TaskStateException.java (3 match(es)):
  1- package com.taskflow.exception;
  2- 
  3- /**
  4:  * TaskStateException — el request está BIEN FORMADO, pero el ESTADO del dominio no permite la
  5-  * operación. El GlobalExceptionHandler la mapea a 422 Unprocessable Entity.
  6-  *
  7-  * Por qué existe (decisión de diseño, 422 vs 400): "pasar a DONE una tarea sin
  14-  * TaskService.cambiarStatus la CAPTURA y la TRADUCE a esta excepción. Así TaskValidationException
  15-  * conserva su significado (400 en creación/edición) y el 422 queda reservado a la regla de estado.
  16-  */
  17: public class TaskStateException extends RuntimeException {
  18- 
  19:     public TaskStateException(String mensaje) {
  20-         super(mensaje);
  21-     }
  22- }

main/java/com/taskflow/exception/TaskValidationException.java (1 match(es)):
  7-  * Al ser checked, el compilador OBLIGA a quien la recibe a decidir qué hacer en vez de
  8-  * dejar que el programa reviente: declararla con throws y dejarla subir (el
  9-  * GlobalExceptionHandler la responde como 400) o capturarla y traducirla (TaskService.
  10:  * cambiarStatus la convierte en TaskStateException -> 422).
  11-  */
  12- public class TaskValidationException extends Exception {
  13- 

[cost: 0% used · $0.30 left]
```

</details>


---

<sub>5s</sub>

### `glob`

**C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud**

`"src/main/java/com/taskflow/{controller/TaskController.java,service/TaskService.java,model/Task.java,exception/GlobalExceptionHandler.java,dto/TaskResponse.java,mapper/TaskMapper.java}"`

<details>
<summary>6 matches</summary>

```
C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\service\TaskService.java
C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\model\Task.java
C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\mapper\TaskMapper.java
C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\controller\TaskController.java
C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\dto\TaskResponse.java

[cost: 0% used · $0.30 left]
```

</details>


---

<sub>6s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\controller\\TaskController.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\controller\TaskController.java`

<details>
<summary>153 lines</summary>

```
package com.taskflow.controller;

import com.taskflow.dto.TaskRequest;
import com.taskflow.dto.TaskResponse;
import com.taskflow.dto.TaskAssigneeUpdateRequest;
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

    /** PATCH /tasks/{id}/assignee — cambia solo el responsable; 404 o 422 uniforme si corresponde. */
    @Operation(summary = "Cambia el responsable de una tarea",
            description = "Actualiza solo el assigneeId. 404 si la tarea no existe, 422 si está terminada y 400 si el id no es positivo.")
    @PatchMapping("/tasks/{id}/assignee")
    public TaskResponse patchAssignee(@PathVariable("id") Long id,
                                      @Valid @RequestBody TaskAssigneeUpdateRequest request) {
        Task tarea = taskService.buscarPorId(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        return TaskMapper.aResponse(taskService.reasignar(tarea, request.assigneeId()));
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>6s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\service\\TaskService.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\service\TaskService.java`

<details>
<summary>143 lines</summary>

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
     * Cambia solo el responsable de una tarea ya encontrada. Una tarea DONE conserva a quien la terminó.
     */
    public Task reasignar(Task tarea, Long assigneeId) {
        if (tarea.getStatus() == TaskStatus.DONE) {
            throw new TaskStateException("No se puede reasignar una tarea terminada.");
        }
        tarea.setAssigneeId(assigneeId);
        return repository.save(tarea);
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

<sub>6s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\model\\Task.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\model\Task.java (lines 1-230)`

<details>
<summary>196 lines</summary>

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

[cost: 1% used · $0.30 left]
```

</details>


---

<sub>6s</sub>

### `view` — Failed

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\security\\SecurityConfig.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\security\SecurityConfig.java`

```
Path does not exist
```


---

<sub>6s</sub>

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

<sub>6s</sub>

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

<sub>12s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\dto\\TaskAssigneeUpdateRequest.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\dto\TaskAssigneeUpdateRequest.java`

<details>
<summary>14 lines</summary>

```
package com.taskflow.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * TaskAssigneeUpdateRequest — el cuerpo del PATCH /tasks/{id}/assignee.
 * El único campo que este endpoint puede cambiar es el responsable.
 */
public record TaskAssigneeUpdateRequest(

        @NotNull(message = "El responsable es obligatorio.")
        @Positive(message = "El assigneeId debe ser mayor que cero.")
        Long assigneeId
) {
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>12s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\test\\java\\com\\taskflow\\slice\\ReasignarTareaControllerTest.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java`

<details>
<summary>88 lines</summary>

```
package com.taskflow.slice;

import com.taskflow.controller.TaskController;
import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.security.JwtAuthenticationFilter;
import com.taskflow.service.ProjectService;
import com.taskflow.service.TaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice web de PATCH /tasks/{id}/assignee: contrato HTTP y validación de entrada. */
@WebMvcTest(TaskController.class)
@AutoConfigureMockMvc(addFilters = false)
class ReasignarTareaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TaskService taskService;

    @MockitoBean
    private ProjectService projectService;

    @MockitoBean
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Test
    void patchAssignee_valido_devuelve200ConElResponsableSolicitado() throws Exception {
        when(taskService.buscarPorId(4L)).thenReturn(Optional.of(tarea(4L, null, TaskStatus.TODO)));
        when(taskService.reasignar(any(Task.class), eq(2L)))
                .thenReturn(tarea(4L, 2L, TaskStatus.TODO));

        mockMvc.perform(patch("/tasks/4/assignee")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeId\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigneeId").value(2));
    }

    @Test
    void patchAssignee_tareaTerminada_devuelve422() throws Exception {
        when(taskService.buscarPorId(2L)).thenReturn(Optional.of(tarea(2L, 1L, TaskStatus.DONE)));
        when(taskService.reasignar(any(Task.class), eq(3L)))
                .thenThrow(new TaskStateException("No se puede reasignar una tarea terminada."));

        mockMvc.perform(patch("/tasks/2/assignee")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeId\":3}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.message").value("No se puede reasignar una tarea terminada."));
    }

    @Test
    void patchAssignee_tareaInexistente_devuelve404() throws Exception {
        when(taskService.buscarPorId(99L)).thenReturn(Optional.empty());

        mockMvc.perform(patch("/tasks/99/assignee")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeId\":2}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void patchAssignee_sinAssigneeId_devuelve400YNoReasigna() throws Exception {
        mockMvc.perform(patch("/tasks/6/assignee")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value(org.hamcrest.Matchers.containsString("assigneeId")));

        verify(taskService, never()).reasignar(any(Task.class), any(Long.class));
    }

    private Task tarea(Long id, Long assigneeId, TaskStatus status) {
        try {
            return new Task(id, "Tarea " + id, "desc", status, Priority.MED, 1L, assigneeId, null);
        } catch (TaskValidationException e) {
            throw new IllegalStateException("dato de prueba inválido", e);
        }
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>12s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\test\\java\\com\\taskflow\\unit\\ReasignarTareaServiceTest.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\test\java\com\taskflow\unit\ReasignarTareaServiceTest.java`

<details>
<summary>48 lines</summary>

```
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


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>12s</sub>

### `rg`

**SecurityFilterChain|requestMatchers|/tasks**

`"SecurityFilterChain|requestMatchers|/tasks" in *.java (src\main\java\com\taskflow)`

<details>
<summary>181 matches</summary>

```
[grep content: 83 matches across 10 file(s) under C:/Users/Jony/taskflow-copilot-jonathanagraz-cloud/src/main/java/com/taskflow; delimited groups]

advice/GlobalExceptionHandler.java (1 match(es)):
  112- 
  113-     /**
  114:      * 400 para un path variable de tipo ilegible: GET /tasks/abc (id no numérico) sin este handler da
  115-      * un 400 default sin cuerpo uniforme; aquí lo unificamos al ErrorResponse.
  116-      */

config/SecurityConfig.java (35 match(es)):
  22- import org.springframework.security.web.AuthenticationEntryPoint;
  23- import org.springframework.security.web.access.AccessDeniedHandler;
  24: import org.springframework.security.web.SecurityFilterChain;
  25- import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
  26- 
  28-  * SecurityConfig — la configuración de seguridad de la API. Reemplaza CADA default de
  29-  * spring-boot-starter-security:
  30:  *   - la SecurityFilterChain por defecto -> nuestra chain con lambda DSL (moderna: el
  31-  *     WebSecurityConfigurerAdapter MURIÓ en Spring Security 6, los tutoriales viejos no compilan);
  32-  *   - el usuario en memoria -> la tabla users (vía JpaUserDetailsService);
  48- 
  49-     /**
  50:      * La SecurityFilterChain. ORDEN de los matchers: de lo específico a lo general, y
  51-      * anyRequest().authenticated() SIEMPRE al final (declararlo antes de un permitAll ->
  52-      * IllegalStateException y la app NI ARRANCA).
  53-      */
  54-     @Bean
  55:     public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
  56-         http
  57-                 // CSRF deshabilitado: protege apps con SESIÓN/cookies (un atacante forja requests que
  82-                         // Solo GET, y solo la raíz o rutas con extensión — el API no usa
  83-                         // extensiones, así que no hay forma de que choquen.
  84:                         .requestMatchers(HttpMethod.GET,
  85-                                 "/", "/*.html", "/css/**", "/js/**", "/favicon.ico").permitAll()
  86-                         // Público: login/registro y las herramientas de doc/consola.
  87:                         .requestMatchers("/auth/**").permitAll()
  88-                         // /info: metadatos del servicio (nombre + versión) — PÚBLICO para el smoke
  89-                         // test de un despliegue (curl http://<host>:8080/info). Sin esta línea
  90-                         // heredaría anyRequest().authenticated() -> 401 sin token, y el smoke test
  91-                         // no podría distinguir "no desplegado" de "desplegado y pidiendo login".
  92:                         .requestMatchers("/info").permitAll()
  93:                         .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
  94:                         .requestMatchers("/h2-console/**").permitAll()
  95-                         // Todo lo demás exige autenticación (sin token -> 401).
  96-                         .anyRequest().authenticated())

controller/TaskController.java (20 match(es)):
  56-     }
  57- 
  58:     /** GET /tasks — todas o filtradas por ?status= / ?priority=. Devuelve TaskResponse. */
  59-     @Operation(summary = "Lista tareas",
  60-             description = "Todas las tareas, o filtradas por ?status= / ?priority=. Devuelve TaskResponse.")
  61:     @GetMapping("/tasks")
  62-     public List<TaskResponse> getTasks(
  63-             @RequestParam(name = "status", required = false) TaskStatus status,
  74-     }
  75- 
  76:     /** GET /tasks/overdue — tareas vencidas de todos los proyectos, la más vencida primero. */
  77-     @Operation(summary = "Lista tareas vencidas",
  78-             description = "Tareas con fecha pasada que no están DONE (Task.estaVencida()), por dueDate ascendente.")
  79:     @GetMapping("/tasks/overdue")
  80-     public List<TaskResponse> getOverdueTasks() {
  81-         return taskService.vencidas().stream().map(TaskMapper::aResponse).toList();
  82-     }
  83- 
  84:     /** GET /tasks/unassigned — tareas sin responsable, por dueDate ascendente y sin fecha al final. */
  85-     @Operation(summary = "Lista tareas sin responsable",
  86-             description = "Tareas con assigneeId null en cualquier estado, por dueDate ascendente; las sin fecha al final.")
  87:     @GetMapping("/tasks/unassigned")
  88-     public List<TaskResponse> getUnassignedTasks() {
  89-         return taskService.sinResponsable().stream().map(TaskMapper::aResponse).toList();
  90-     }
  91- 
  92:     /** GET /tasks/{id} — 200 con TaskResponse, o 404 uniforme (orElseThrow -> advice). */
  93-     @Operation(summary = "Obtiene una tarea por id",
  94-             description = "200 con el TaskResponse; 404 uniforme si el id no existe.")
  95:     @GetMapping("/tasks/{id}")
  96-     public TaskResponse getTaskPorId(@PathVariable("id") Long id) {
  97-         Task task = taskService.buscarPorId(id)
  101- 
  102-     /**
  103:      * POST /projects/{projectId}/tasks — crea una tarea bajo un proyecto. 201 + header Location
  104:      * apuntando a donde el recurso SE LEE (/tasks/{id}), no a la URL de creación. @Valid dispara Bean
  105-      * Validation (400 si falla). Cableo: si el proyecto no existe -> 404 (ProjectNotFoundException).
  106-      */
  107-     @Operation(summary = "Crea una tarea dentro de un proyecto",
  108-             description = "El proyecto debe existir (404 si no). La tarea nace en estado TODO.")
  109:     @PostMapping("/projects/{projectId}/tasks")
  110-     public ResponseEntity<TaskResponse> createTask(@PathVariable("projectId") Long projectId,
  111-                                                    @Valid @RequestBody TaskRequest request)
  115-         Task creada = taskService.crear(request, projectId);
  116-         URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
  117:                 .path("/tasks/{id}")
  118-                 .buildAndExpand(creada.getId())
  119-                 .toUri();
  121-     }
  122- 
  123:     /** PUT /tasks/{id} — reemplazo COMPLETO. 200 con TaskResponse; 404 si no existe. */
  124-     @Operation(summary = "Reemplaza una tarea por completo",
  125-             description = "Semántica PUT: conserva id, status y projectId; el resto viene del cuerpo.")
  126:     @PutMapping("/tasks/{id}")
  127-     public TaskResponse updateTask(@PathVariable("id") Long id,
  128-                                    @Valid @RequestBody TaskRequest request)
  132-     }
  133- 
  134:     /** DELETE /tasks/{id} — 204 No Content; 404 uniforme si no existe (advice). */
  135-     @Operation(summary = "Borra una tarea",
  136-             description = "204 No Content; 404 uniforme si la tarea no existe.")
  137:     @DeleteMapping("/tasks/{id}")
  138-     public ResponseEntity<Void> deleteTask(@PathVariable("id") Long id) {
  139-         taskService.eliminar(id);
  142- 
  143-     /**
  144:      * PATCH /tasks/{id}/status — cambia SOLO el estado. 200 con TaskResponse; 404 si no existe; y
  145-      * 422 si la regla de estado lo prohíbe (DONE sin assignee), vía TaskStateException.
  146-      */
  147-     @Operation(summary = "Cambia el estado de una tarea",
  148-             description = "TODO/IN_PROGRESS/DONE. Pasar a DONE sin responsable responde 422.")
  149:     @PatchMapping("/tasks/{id}/status")
  150-     public TaskResponse patchStatus(@PathVariable("id") Long id,
  151-                                     @Valid @RequestBody TaskStatusUpdateRequest request) {
  154-     }
  155- 
  156:     /** PATCH /tasks/{id}/assignee — cambia solo el responsable; 404 o 422 uniforme si corresponde. */
  157-     @Operation(summary = "Cambia el responsable de una tarea",
  158-             description = "Actualiza solo el assigneeId. 404 si la tarea no existe, 422 si está terminada y 400 si el id no es positivo.")
  159:     @PatchMapping("/tasks/{id}/assignee")
  160-     public TaskResponse patchAssignee(@PathVariable("id") Long id,
  161-                                       @Valid @RequestBody TaskAssigneeUpdateRequest request) {

config/DataSeeder.java (5 match(es)):
  103-     private void sembrarTareas() throws TaskValidationException {
  104-         // --- Proyecto 1: Plataforma TaskFlow (tareas 1..5) ---
  105:         taskRepository.save(new Task(null, "Diseñar esquema de BD", "Tablas projects/tasks/users",
  106-                 TaskStatus.TODO, Priority.HIGH, 1L, 1L, LocalDate.now().plusDays(5)));           // id 1
  107-         taskRepository.save(new Task(null, "Configurar Spring Boot", "Initializr + starter-web",

controller/ProjectController.java (3 match(es)):
  69- 
  70-     /**
  71:      * GET /projects/{id}/tasks — las tareas de un proyecto como TaskResponse. Distinción clave:
  72-      * proyecto inexistente -> 404 (orElseThrow); proyecto sin tareas -> 200 con []. El filtro
  73:      * ?status= es opcional (mismo enum que /tasks). Delega en ProjectService.tareasDe.
  74-      */
  75-     @Operation(summary = "Lista las tareas de un proyecto",
  76-             description = "Tareas del proyecto como TaskResponse; 404 si el proyecto no existe, 200 con [] si no tiene tareas. Filtro opcional ?status=.")
  77:     @GetMapping("/projects/{id}/tasks")
  78-     public List<TaskResponse> getTareasDeProyecto(
  79-             @PathVariable("id") Long id,

exception/ProjectNotFoundException.java (1 match(es)):
  8-  * Gemela de TaskNotFoundException: UNCHECKED (extiende RuntimeException), guarda el id que no
  9-  * se encontró y sube sola hasta el advice. La usan ProjectService (GET/PUT/DELETE de un proyecto
  10:  * inexistente) y el cableo Task↔Project (POST /projects/{id}/tasks contra un proyecto que no existe).
  11-  */
  12- public class ProjectNotFoundException extends RuntimeException {

dto/TaskStatusUpdateRequest.java (5 match(es)):
  5- 
  6- /**
  7:  * TaskStatusUpdateRequest — el cuerpo del PATCH /tasks/{id}/status. Un DTO por OPERACIÓN: el
  8-  * único campo que este endpoint puede tocar es el estado. Es la respuesta al riesgo del PUT: en vez
  9-  * de reemplazar TODA la tarea para cambiar un campo, un DTO chico y preciso.

service/TaskService.java (10 match(es)):
  124- 
  125-     /**
  126:      * Tareas vencidas de todos los proyectos (GET /tasks/overdue). La regla es la del
  127-      * dominio, Task.estaVencida(); el orden, TaskOrders.POR_FECHA: la más vencida primero.
  128-      */
  135- 
  136-     /**
  137:      * Tareas sin responsable de todos los proyectos, en cualquier estado (GET /tasks/unassigned).
  138-      * La regla es ReportService.SIN_ASIGNAR; el orden, TaskOrders.POR_FECHA: por fecha ascendente y las
  139-      * que no tienen fecha al final.

dto/TaskRequest.java (2 match(es)):
  15-  * Qué NO viaja aquí y por qué (decisiones de diseño de la API):
  16-  *   - 'id':        lo asigna el repositorio; el cliente no lo elige (si no, mass assignment).
  17:  *   - 'status':    una tarea NACE en TODO; solo cambia por PATCH /tasks/{id}/status.
  18:  *   - 'projectId': viene del PATH al crear (POST /projects/{projectId}/tasks); una tarea no se muda
  19-  *                  de proyecto por PUT.
  20-  * El DTO define EXACTAMENTE lo que el cliente puede tocar. La entidad Task nunca cruza el controller.

dto/TaskAssigneeUpdateRequest.java (1 match(es)):
  5- 
  6- /**
  7:  * TaskAssigneeUpdateRequest — el cuerpo del PATCH /tasks/{id}/assignee.
  8-  * El único campo que este endpoint puede cambiar es el responsable.
  9-  */

[cost: 1% used · $0.30 left]
```

</details>


---

<sub>12s</sub>

### `view`

**view the file at C:\\Users\\Jony\\taskflow-copilot-jonathanagraz-cloud\\src\\main\\java\\com\\taskflow\\dto\\TaskResponse.java.**

`C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud\src\main\java\com\taskflow\dto\TaskResponse.java`

<details>
<summary>25 lines</summary>

```
package com.taskflow.dto;

import com.taskflow.model.Priority;
import com.taskflow.model.TaskStatus;

import java.time.LocalDate;

/**
 * TaskResponse — el CONTRATO de SALIDA de una tarea (lo que la API devuelve). Es un record: Jackson
 * lo serializa a JSON por sus componentes.
 *
 * "¿Si trae los mismos 8 campos que la entidad, para qué el DTO?" — son casi iguales; el valor
 * es el DESACOPLE. La entidad Task lleva anotaciones JPA (@Entity/@Id...) que NO tienen por qué
 * asomar en el JSON, y hay entidades con campos que JAMÁS deben salir (el passwordHash de User). El
 * contrato de salida se mantiene estable aunque la entidad cambie por dentro.
 */
public record TaskResponse(
        Long id,
        String title,
        String description,
        TaskStatus status,
        Priority priority,
        Long projectId,
        Long assigneeId,
        LocalDate dueDate
) {
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>21s</sub>

### Copilot

| # | Gravedad | Archivo:línea | Punto de la checklist | Qué pasa | Qué harías |
|---|---|---|---|---|---|
| 1 | Corregir | `ReasignarTareaControllerTest.java:94` | Tests que prueban algo | `any(Long.class)` no coincide con `null`. Si se quitara `@Valid`, el test de `{}` podría no detectar que `reasignar` fue llamado con `null`. | Usar un matcher que incluya `null`, como `nullable(Long.class)`, en la verificación. |
| 2 | Corregir | `ReasignarTareaControllerTest.java` (sin caso) | Tests que prueban algo | La especificación también espera `400` para `{"assigneeId":0}`, pero no hay un test que compruebe `@Positive`. | Añadir un caso slice para cero. |
| 3 | Sugerencia | `ReasignarTareaControllerTest.java` (sin caso) | Tests que prueban algo | El resultado esperado incluye `401` sin token; el slice desactiva los filtros y no cubre ese caso. `SecurityConfig` sí exige autenticación para el resto de rutas. | Cubrir el acceso sin token en un test que use los filtros de seguridad. |

**Casos sin test:** `assigneeId: 0` devuelve 400; petición sin token devuelve 401. El resto de los casos requeridos tiene cobertura. El diff no modifica tests existentes ni archivos fuera del alcance indicado.

Veredicto: CAMBIOS PEDIDOS

---

<sub>Generated by [GitHub Copilot CLI](https://github.com/features/copilot/cli)</sub>
