package ao.ucan.energia.launcher;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/launched")
public class LauncherController {

    private final NodeLauncher launcher;

    public LauncherController(NodeLauncher launcher) {
        this.launcher = launcher;
    }

    @GetMapping
    public List<LaunchedNode> list() {
        return launcher.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LaunchedNode launch(@Valid @RequestBody LaunchRequest request) throws IOException {
        return launcher.launch(request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> stop(@PathVariable String id) throws InterruptedException {
        return launcher.stop(id) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    // ---------- erros → JSON {"message": ...} (o Angular mostra a mensagem) ----------

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(Map.of("message", msg));
    }
}
