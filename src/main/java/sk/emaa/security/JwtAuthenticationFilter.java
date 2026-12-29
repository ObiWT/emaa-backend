package sk.emaa.security;

import java.io.IOException;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
	
	private static final Logger logger = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    /** Škola, v ktorej práve pracuje admin. Pri ostatných rolách sa ignoruje. */
    private static final String SCHOOL_HEADER = "X-School-Id";

    private final JwtProvider jwtProvider; // INJECTNUTÝ BEAN

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        logger.info("JWT Filter: {} {}", request.getMethod(), request.getRequestURI());

        // OPTIONS musí vždy prejsť
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        // ak už je autentifikovaný, nepokračuj znova
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        try {
            Claims claims = jwtProvider.getClaims(token);

            String username = claims.getSubject();
            // token vydaný pred zavedením rolí ich neobsahuje, používateľ sa musí prihlásiť znova
            List<?> roles = claims.get("roles", List.class);
            if (roles == null) {
                filterChain.doFilter(request, response);
                return;
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            username,
                            null,
                            roles.stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList()
                    );

            // škola používateľa, číta ju SchoolAccess
            Integer schoolId = claims.get("schoolId", Integer.class);
            if (roles.contains(Roles.ADMIN)) {
                schoolId = selectedSchool(request, schoolId);
            }
            authentication.setDetails(schoolId);

            SecurityContextHolder.getContext().setAuthentication(authentication);

        } catch (ExpiredJwtException e) {
            logger.info("JWT expired");
            SecurityContextHolder.clearContext();
        } catch (JwtException e) {
            logger.warn("Invalid JWT");
            SecurityContextHolder.clearContext();
        }
        
        filterChain.doFilter(request, response);
    }
    
    private Integer selectedSchool(HttpServletRequest request, Integer defaultSchoolId) {
        String header = request.getHeader(SCHOOL_HEADER);
        if (header == null) {
            return defaultSchoolId;
        }
        try {
            return Integer.valueOf(header);
        } catch (NumberFormatException e) {
            return null; // SchoolAccess odpovie 404
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return "/api/login".equals(request.getServletPath());
    }
	
}
