package br.edu.ifsp.mef.configuration;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfiguration implements WebSocketMessageBrokerConfigurer {

	//Método para configuração de destinatário e de quem enviou
	@Override
	public void configureMessageBroker(MessageBrokerRegistry config) {
		config.enableSimpleBroker("/topic", "/queue");
		config.setApplicationDestinationPrefixes("/app");
		config.setUserDestinationPrefix("/user");
	}

    @Override
    public void configureClientInboundChannel(org.springframework.messaging.simp.config.ChannelRegistration registration) {
        registration.interceptors(new org.springframework.messaging.support.ChannelInterceptor() {
            @Override
            public org.springframework.messaging.Message<?> preSend(org.springframework.messaging.Message<?> message, org.springframework.messaging.MessageChannel channel) {
                var accessor = org.springframework.messaging.support.MessageHeaderAccessor.getAccessor(message, org.springframework.messaging.simp.stomp.StompHeaderAccessor.class);
                if (accessor == null) return message;
                var command = accessor.getCommand();
                if (command == org.springframework.messaging.simp.stomp.StompCommand.SUBSCRIBE || command == org.springframework.messaging.simp.stomp.StompCommand.SEND) {
                    if (!(accessor.getUser() instanceof org.springframework.security.core.Authentication auth) || !(auth.getPrincipal() instanceof br.edu.ifsp.mef.model.UsuarioDetails usuario)) return null;
                    String allowed = command == org.springframework.messaging.simp.stomp.StompCommand.SUBSCRIBE ? "/queue/messages/" + usuario.getId() : "/app/chat.privateMessage";
                    if (!allowed.equals(accessor.getDestination())) return null;
                }
                return message;
            }
        });
    }

	//Método para receber as mensagens em tempo real
	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		registry.addEndpoint("/ws").withSockJS();
	}
}
