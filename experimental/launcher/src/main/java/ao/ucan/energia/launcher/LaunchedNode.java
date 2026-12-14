package ao.ucan.energia.launcher;

import java.time.Instant;

/** Vista de um nó arrancado pelo Launcher. */
public record LaunchedNode(String id, String name, int port, long pid, boolean alive, Instant startedAt, String url) {
}
