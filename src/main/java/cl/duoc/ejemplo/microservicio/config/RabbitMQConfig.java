
package cl.duoc.ejemplo.microservicio.config;

import java.util.Map;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String MAIN_QUEUE = "myQueue";
    public static final String DLX_QUEUE = "errorQueue";

    public static final String MAIN_EXCHANGE = "myExchange";
    public static final String DLX_EXCHANGE = "errorExchange";

    public static final String DLX_ROUTING_KEY = "errorRouting-key";

    // Datos de conexión

    @Value("${spring.rabbitmq.host}")
    private String host;

    @Value("${spring.rabbitmq.port}")
    private int port;

    @Value("${spring.rabbitmq.username}")
    private String username;

    @Value("${spring.rabbitmq.password}")
    private String password;

    // Conversión de objetos Java a JSON

    @Bean
    public Jackson2JsonMessageConverter messageConverter() {

        return new Jackson2JsonMessageConverter();
    }

    // Conexión con RabbitMQ

@Bean
public CachingConnectionFactory connectionFactory() {

    CachingConnectionFactory factory =
            new CachingConnectionFactory();

    factory.setHost(host);
    factory.setPort(port);
    factory.setUsername(username);
    factory.setPassword(password);

    factory.setPublisherConfirmType(
        CachingConnectionFactory.ConfirmType.CORRELATED
    );

    factory.setPublisherReturns(true);

    return factory;
}

    // Cola principal

    @Bean
    public Queue myQueue() {

        return new Queue(
                MAIN_QUEUE,
                true,
                false,
                false,
                Map.of(
                    "x-dead-letter-exchange", DLX_EXCHANGE,
                    "x-dead-letter-routing-key", DLX_ROUTING_KEY
                )
        );
    }

    // Cola de errores DLQ

    @Bean
    public Queue dlxQueue() {

        return new Queue(DLX_QUEUE, true);
    }

    // Exchange principal

    @Bean
    public DirectExchange myExchange() {

        return new DirectExchange(MAIN_EXCHANGE);
    }

    // Exchange de errores

    @Bean
    public DirectExchange dlxExchange() {

        return new DirectExchange(DLX_EXCHANGE);
    }

    // Binding principal

    @Bean
    public Binding binding() {

        return BindingBuilder.bind(myQueue())
                .to(myExchange())
                .with("");
    }

    // Binding de errores

    @Bean
    public Binding dlxBinding() {

        return BindingBuilder.bind(dlxQueue())
                .to(dlxExchange())
                .with(DLX_ROUTING_KEY);
    }
}
