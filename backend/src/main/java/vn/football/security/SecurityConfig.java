package vn.football.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Clock;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.*;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfig {
    @Bean Clock authClock() { return Clock.systemUTC(); }
    @Bean AuthProperties authProperties(Environment env) throws Exception { return AuthProperties.load(env); }
    @Bean JwtService jwtService(AuthProperties auth, Clock clock, SessionRepository sessions, Environment env) throws Exception {
        return new JwtService(auth.keys(),auth.mode(),clock,sessions,AuthProperties.previous(env));
    }

    private static void reject(HttpServletResponse response, int status) throws IOException {
        String code = switch (status) {
            case 401 -> "SESSION_REQUIRED";
            case 409 -> "SESSION_CHANGED";
            default -> "REQUEST_REJECTED";
        };
        String message = switch (status) {
            case 401 -> "Vui lòng đăng nhập.";
            case 409 -> "Phiên đã thay đổi. Vui lòng tải lại.";
            default -> "Yêu cầu bị từ chối.";
        };
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("""
            {"error":{"code":"%s","message":"%s","retryable":false}}
            """.formatted(code,message));
    }

    private HttpSecurity base(HttpSecurity http) {
        return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(c -> c.disable())
            .exceptionHandling(e -> e.authenticationEntryPoint((q,r,x) -> reject(r,403))
                .accessDeniedHandler((q,r,x) -> reject(r,403)));
    }

    @Bean CookieCsrfTokenRepository csrfRepository(AuthProperties auth) {
        var csrf = new CookieCsrfTokenRepository();
        csrf.setCookieCustomizer(c -> c.path("/api/v1").httpOnly(true).sameSite("Lax").secure(auth.secure()));
        return csrf;
    }

    @Bean @Order(1)
    SecurityFilterChain privateRoutes(HttpSecurity http, AuthProperties auth, JwtService jwt,
                                      CookieCsrfTokenRepository csrf) throws Exception {
        return base(http).securityMatcher("/api/v1/auth/**","/api/v1/favorites","/api/v1/favorites/**",
                "/api/v1/notifications", "/api/v1/notifications/**", "/api/v1/push/**")
            .csrf(c -> c.csrfTokenRepository(csrf))
            .addFilterBefore(new OncePerRequestFilter() {
                @Override protected void doFilterInternal(HttpServletRequest q,HttpServletResponse r,FilterChain chain)
                        throws IOException, ServletException {
                    r.setHeader("Cache-Control","private, no-store");
                    if (!q.getMethod().equals("GET") && !auth.origin().equals(q.getHeader("Origin"))) {
                        reject(r,403);
                        return;
                    }
                    chain.doFilter(q,r);
                }
            }, CsrfFilter.class)
            .addFilterAfter(new OncePerRequestFilter() {
                @Override protected void doFilterInternal(HttpServletRequest q,HttpServletResponse r,FilterChain chain)
                        throws IOException, ServletException {
                    String path = q.getRequestURI();
                    boolean write = !q.getMethod().equals("GET");
                    Cookie[] cookies=Optional.ofNullable(q.getCookies()).orElse(new Cookie[0]);
                    boolean device = path.equals("/api/v1/push/device") || path.startsWith("/api/v1/push/deliveries/");
                    boolean hasAccount = q.getHeader("X-Session-View") != null || Arrays.stream(cookies)
                        .anyMatch(c -> auth.selectorName().equals(c.getName()) || auth.cookieName().equals(c.getName()));
                    if (path.startsWith("/api/v1/favorites") || path.startsWith("/api/v1/notifications")
                            || path.equals("/api/v1/push/device/bind") || (device && hasAccount)
                            || path.equals("/api/v1/auth/session")
                            || path.equals("/api/v1/auth/logout")) {
                        SessionRepository.Session session;
                        try {
                            String view=Arrays.stream(cookies).filter(c->auth.selectorName().equals(c.getName()))
                                .map(Cookie::getValue).findFirst().orElse(null);
                            // A selector is never a credential. Only pre-upgrade clients lack it.
                            String name=view==null ? auth.cookieName() : auth.cookieName()+"_"+view;
                            String token=Arrays.stream(cookies).filter(c->name.equals(c.getName()))
                                .map(Cookie::getValue).findFirst().orElseThrow(SecurityException::new);
                            session=jwt.verify(token);
                            if(view!=null && !session.viewId().toString().equals(view)) throw new SecurityException();
                        } catch (SecurityException invalid) {
                            // Logout leaves the selector behind. Guest paths still require
                            // a device cookie and cannot read a session-bound delivery.
                            if(device && q.getHeader("X-Session-View")==null){
                                chain.doFilter(q,r);
                                return;
                            }
                            reject(r,401);
                            return;
                        }
                        if (write && !session.viewId().toString().equals(q.getHeader("X-Session-View"))) {
                            reject(r,409);
                            return;
                        }
                        SecurityContextHolder.getContext().setAuthentication(
                            UsernamePasswordAuthenticationToken.authenticated(session,null,List.of()));
                    }
                    chain.doFilter(q,r);
                }
            },CsrfFilter.class)
            .authorizeHttpRequests(a -> a.requestMatchers(HttpMethod.GET,"/api/v1/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.GET,"/api/v1/auth/session","/api/v1/favorites","/api/v1/favorites/matches").authenticated()
                .requestMatchers(HttpMethod.GET,"/api/v1/favorites/search").authenticated()
                .requestMatchers(HttpMethod.GET,"/api/v1/notifications","/api/v1/notifications/preferences").authenticated()
                .requestMatchers(HttpMethod.PUT,"/api/v1/notifications/{id}/read","/api/v1/notifications/read-all",
                    "/api/v1/notifications/preferences/{kind}","/api/v1/favorites/leagues/{id}").authenticated()
                .requestMatchers(HttpMethod.DELETE,"/api/v1/favorites/leagues/{id}").authenticated()
                .requestMatchers(HttpMethod.POST,"/api/v1/push/device/bind").authenticated()
                // Device ownership is checked by the device service, including for guests.
                .requestMatchers(HttpMethod.GET,"/api/v1/push/config","/api/v1/push/device",
                    "/api/v1/push/deliveries/{id}").permitAll()
                .requestMatchers(HttpMethod.PUT,"/api/v1/push/device").permitAll()
                .requestMatchers(HttpMethod.POST,"/api/v1/push/device/confirm").permitAll()
                .requestMatchers(HttpMethod.POST,"/api/v1/auth/register","/api/v1/auth/verify",
                    "/api/v1/auth/verification/resend","/api/v1/auth/login","/api/v1/auth/forgot-password",
                    "/api/v1/auth/reset-password").permitAll()
                .requestMatchers(HttpMethod.POST,"/api/v1/auth/logout").authenticated()
                .requestMatchers(HttpMethod.PUT,"/api/v1/favorites/teams/{id}","/api/v1/favorites/matches/{id}").authenticated()
                .requestMatchers(HttpMethod.DELETE,"/api/v1/favorites/teams/{id}","/api/v1/favorites/matches/{id}").authenticated()
                .anyRequest().denyAll()).build();
    }

    @Bean
    SecurityFilterChain publicRoutes(HttpSecurity http) throws Exception {
        return base(http).authorizeHttpRequests(routes -> routes
            .requestMatchers(HttpMethod.GET,
                "/api/v1/health", "/api/v1/leagues", "/api/v1/leagues/{leagueId}/standings",
                "/api/v1/matches", "/api/v1/matches/{matchId}", "/api/v1/search",
                "/api/v1/teams/{teamId}", "/api/v1/players/{playerId}",
                "/api/v1/simulations", "/api/v1/simulations/{scenarioId}/snapshot").permitAll()
            .anyRequest().denyAll()).build();
    }
}
