package sk.emaa.security;

import java.util.Set;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Kódy rolí z tabuľky role. Jeden používateľ môže mať viac rolí. */
public final class Roles {

    /** Celá organizácia, pracuje s ktoroukoľvek školou a ako jediný mení stupne. */
    public static final String ADMIN = "ADMIN";
    /** Spravuje svoju školu. */
    public static final String INSTRUCTOR = "APP_INSTRUCTOR";

    /** Aspoň jednu z týchto rolí treba na prihlásenie; žiaci zatiaľ prístup nemajú. */
    public static final Set<String> LOGIN_ROLES = Set.of(ADMIN, INSTRUCTOR);

    private Roles() {
        // Zamedzí vytvoreniu inštancie
    }

    public static boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
            .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + ADMIN));
    }

}
