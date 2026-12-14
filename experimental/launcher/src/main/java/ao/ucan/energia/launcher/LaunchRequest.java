package ao.ucan.energia.launcher;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Pedido para arrancar um nó. O id é restrito (letras minúsculas, dígitos e hífen). */
public record LaunchRequest(
        @NotBlank @Pattern(regexp = "[a-z0-9-]{1,30}", message = "só letras minúsculas, dígitos e '-' (máx. 30)") String id,
        @NotBlank @Size(max = 40) String name,
        @Min(1024) @Max(65535) int port,
        boolean seedExample
) {
}
