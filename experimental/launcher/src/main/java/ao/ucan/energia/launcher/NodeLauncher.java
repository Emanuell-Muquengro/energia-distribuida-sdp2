package ao.ucan.energia.launcher;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Arranca e pára processos "java -jar consumer-node.jar --energia.node-id=... --server.port=...".
 *
 * SEGURANÇA (um serviço que arranca processos é perigoso):
 *  - só escuta em 127.0.0.1 (application.yml);
 *  - o comando é uma LISTA de argumentos (ProcessBuilder), sem shell → impossível injectar comandos;
 *  - id validado por expressão regular; portas reservadas e limite máximo de nós.
 */
@Service
public class NodeLauncher implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(NodeLauncher.class);

    private record Running(String id, String name, int port, Process process, Instant startedAt) {
    }

    private final Map<String, Running> nodes = new ConcurrentHashMap<>();
    private final Path nodeJar;
    private final int maxNodes;
    private final Set<Integer> reservedPorts = new HashSet<>();

    public NodeLauncher(@Value("${launcher.node-jar}") String nodeJar,
                        @Value("${launcher.max-nodes:10}") int maxNodes,
                        @Value("${launcher.reserved-ports}") int[] reservedPorts) {
        this.nodeJar = Path.of(nodeJar);
        this.maxNodes = maxNodes;
        for (int p : reservedPorts) {
            this.reservedPorts.add(p);
        }
    }

    public synchronized LaunchedNode launch(LaunchRequest r) throws IOException {
        removeDead();
        if (nodes.containsKey(r.id())) {
            throw new IllegalStateException("Já existe um nó '" + r.id() + "' arrancado pelo Launcher");
        }
        if (nodes.size() >= maxNodes) {
            throw new IllegalStateException("Limite de " + maxNodes + " nós atingido");
        }
        if (reservedPorts.contains(r.port())) {
            throw new IllegalArgumentException("A porta " + r.port() + " está reservada para outro componente");
        }
        if (!portIsFree(r.port())) {
            throw new IllegalStateException("A porta " + r.port() + " já está em uso");
        }
        if (!Files.exists(nodeJar)) {
            throw new IllegalStateException("JAR não encontrado: " + nodeJar.toAbsolutePath()
                    + " (correu 'mvn install' e arrancou o Launcher na raiz do projecto?)");
        }

        List<String> command = new ArrayList<>(List.of(
                javaExecutable(), "-Xmx256m", "-jar", nodeJar.toString(),
                "--energia.node-id=" + r.id(),
                "--energia.node-name=" + r.name(),
                "--server.port=" + r.port()));
        if (r.seedExample()) {
            command.add("--energia.seed-example=true");
        }

        Files.createDirectories(Path.of("logs"));
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(new File("logs/" + r.id() + ".log"))
                .start();

        Running running = new Running(r.id(), r.name(), r.port(), process, Instant.now());
        nodes.put(r.id(), running);
        log.info("▶ Nó {} ('{}') arrancado na porta {} (pid {})", r.id(), r.name(), r.port(), process.pid());
        return view(running);
    }

    /** Pára o nó: primeiro com calma (SIGTERM, como um Ctrl+C); se não parar em 10 s, à força. */
    public synchronized boolean stop(String id) throws InterruptedException {
        Running running = nodes.remove(id);
        if (running == null) {
            return false;
        }
        running.process().destroy();
        if (!running.process().waitFor(10, TimeUnit.SECONDS)) {
            running.process().destroyForcibly();
        }
        log.info("■ Nó {} parado", id);
        return true;
    }

    public synchronized List<LaunchedNode> list() {
        return nodes.values().stream()
                .sorted(Comparator.comparing(Running::startedAt))
                .map(this::view)
                .toList();
    }

    /** Ao desligar o Launcher (Ctrl+C), o Spring chama destroy(): pára os nós que ele próprio arrancou. */
    @Override
    public void destroy() throws InterruptedException {
        for (String id : List.copyOf(nodes.keySet())) {
            stop(id);
        }
    }

    // ------------------------------------------------------------------

    private LaunchedNode view(Running r) {
        return new LaunchedNode(r.id(), r.name(), r.port(), r.process().pid(), r.process().isAlive(),
                r.startedAt(), "http://localhost:" + r.port());
    }

    /** Esquece os processos que já terminaram (ex.: falharam ao arrancar). */
    private void removeDead() {
        nodes.values().removeIf(r -> !r.process().isAlive());
    }

    private static boolean portIsFree(int port) {
        try (ServerSocket socket = new ServerSocket()) {
            socket.setReuseAddress(false);
            socket.bind(new InetSocketAddress(port));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** O mesmo Java que está a correr o Launcher. */
    private static String javaExecutable() {
        return ProcessHandle.current().info().command().orElse("java");
    }
}
