package com.raptor.regulatory.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI raptorOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("RAPTOR — Regulatory And Payment Transaction Operations Router")
                .version("1.0.0")
                .description("""
                    RAPTOR is a multi-country regulatory gateway between GCC and regulatory bodies.
                    
                    **Dual role:**
                    - **GCC → Regulatory**: Receives payment messages from GCC on per-country Kafka
                      queues (RBI/IN, NPP/AU, FEDWIRE/US, BACS/GB), processes through country adapters,
                      and publishes ACKs back to GCC.
                    - **External Bank → GCC**: Receives inbound payments from external banks,
                      normalises them, forwards to GCC, and relays the GCC ACK back to the bank.
                    
                    **Architecture**: Single app, multiple country queues, adapter-per-country pattern.
                    """)
                .contact(new Contact()
                    .name("RAPTOR Platform Team")
                    .email("raptor@regulatory.internal")))
            .servers(List.of(
                new Server().url("http://localhost:8090").description("Local"),
                new Server().url("https://raptor-staging.internal").description("Staging"),
                new Server().url("https://raptor.internal").description("Production")
            ));
    }
}
