package com.werewolf.common.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/** Bảo mật stateless: Bearer JWT HS256 do chính BE phát (docs/adr/0005). */
@Configuration
@EnableConfigurationProperties(AppProperties.class)
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		AuthenticationEntryPoint unauthenticated = (req, res, ex) -> {
			res.setStatus(401);
			res.setContentType("application/problem+json");
			res.getWriter().write("""
					{"type":"about:blank","title":"Unauthorized","status":401,\
					"detail":"Missing or invalid access token","code":"UNAUTHENTICATED"}""");
		};
		return http
				.csrf(csrf -> csrf.disable())
				.cors(Customizer.withDefaults())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/actuator/health/**", "/actuator/info", "/error").permitAll()
						.requestMatchers("/api/v1/auth/**").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/v1/rooms/lookup", "/api/v1/rooms/*").permitAll()
						.requestMatchers("/ws/**").permitAll() // xác thực ở frame STOMP CONNECT
						.anyRequest().authenticated())
				.oauth2ResourceServer(rs -> rs.jwt(Customizer.withDefaults()).authenticationEntryPoint(unauthenticated))
				.exceptionHandling(e -> e.authenticationEntryPoint(unauthenticated))
				.build();
	}

	@Bean
	JwtDecoder jwtDecoder(AppProperties props) {
		return NimbusJwtDecoder.withSecretKey(jwtKey(props)).build();
	}

	@Bean
	JwtEncoder jwtEncoder(AppProperties props) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey(props)));
	}

	private static SecretKey jwtKey(AppProperties props) {
		return new SecretKeySpec(props.jwt().secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(AppProperties props) {
		var cors = new CorsConfiguration();
		cors.setAllowedOrigins(props.corsOrigins() == null ? List.of() : props.corsOrigins());
		cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
		var source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", cors);
		return source;
	}
}
