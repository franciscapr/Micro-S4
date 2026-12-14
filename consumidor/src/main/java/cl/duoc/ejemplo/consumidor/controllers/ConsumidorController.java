
package cl.duoc.ejemplo.consumidor.controllers;

import java.util.Map;

import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/consumidor")
public class ConsumidorController {

    private final RabbitListenerEndpointRegistry registry;

    public ConsumidorController(
            RabbitListenerEndpointRegistry registry) {

        this.registry = registry;
    }

    @PostMapping("/procesar")
    public synchronized ResponseEntity<Map<String, Object>> procesar() {

        var listener = registry.getListenerContainer(
                "listener-myQueue"
        );

        if (listener == null) {

            return ResponseEntity.internalServerError()
                    .body(Map.of(
                            "mensaje",
                            "Listener no encontrado"
                    ));
        }

        if (!listener.isRunning()) {
            listener.start();
        }

        return ResponseEntity.accepted()
                .body(Map.of(
                        "mensaje", "Procesamiento activado",
                        "cola", "myQueue",
                        "activo", listener.isRunning()
                ));
    }

    @GetMapping("/estado")
    public ResponseEntity<Map<String, Object>> estado() {

        var listener = registry.getListenerContainer(
                "listener-myQueue"
        );

        return ResponseEntity.ok(
                Map.of(
                        "servicio", "consumidor",
                        "cola", "myQueue",
                        "activo",
                        listener != null && listener.isRunning()
                )
        );
    }
}
