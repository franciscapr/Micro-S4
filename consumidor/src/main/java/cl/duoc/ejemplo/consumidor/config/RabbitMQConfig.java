
package cl.duoc.ejemplo.consumidor.config;

import java.util.Map;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;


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

    @Value("${spring.rabbitmq.host}")
    private String host;

    @Value("${spring.rabbitmq.port}")
    private int port;

    @Value("${spring.rabbitmq.username}")
    private String username;

    @Value("${spring.rabbitmq.password}")
    private String password;



    @Bean
    public CachingConnectionFactory connectionFactory() {

        CachingConnectionFactory factory =
                new CachingConnectionFactory();

        factory.setHost(host);
        factory.setPort(port);
        factory.setUsername(username);
        factory.setPassword(password);

        return factory;
    }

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

    @Bean
    public Queue dlxQueue() {

        return new Queue(DLX_QUEUE, true);
    }

    @Bean
    public DirectExchange myExchange() {

        return new DirectExchange(MAIN_EXCHANGE);
    }

    @Bean
    public DirectExchange dlxExchange() {

        return new DirectExchange(DLX_EXCHANGE);
    }

    @Bean
    public Binding binding() {

        return BindingBuilder.bind(myQueue())
                .to(myExchange())
                .with("");
    }

    @Bean
    public Binding dlxBinding() {

        return BindingBuilder.bind(dlxQueue())
                .to(dlxExchange())
                .with(DLX_ROUTING_KEY);
    }
}
