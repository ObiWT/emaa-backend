package sk.emaa.service;

import java.util.Collections;
import java.util.List;

import org.jooq.DSLContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import sk.emaa.model.entity.tables.Role;
import sk.emaa.model.entity.tables.School;
import sk.emaa.model.entity.tables.UserAccount;
import sk.emaa.model.entity.tables.UserRole;
import sk.emaa.security.JwtProvider;
import sk.emaa.security.Roles;

@Service
@RequiredArgsConstructor
public class LoginService {

    private final DSLContext dsl;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    
    public String login(String username, String password) {
    	var record = dsl.select(
                UserAccount.USER_ACCOUNT.ID,
                UserAccount.USER_ACCOUNT.USERNAME,
                UserAccount.USER_ACCOUNT.PASSWORD,
                UserAccount.USER_ACCOUNT.SCHOOL_ID,
                School.SCHOOL.NAME.as("school_name")
            )
            .from(UserAccount.USER_ACCOUNT)
            .leftJoin(School.SCHOOL) // admin nemusí mať školu
                .on(UserAccount.USER_ACCOUNT.SCHOOL_ID.eq(School.SCHOOL.ID))
            .where(UserAccount.USER_ACCOUNT.USERNAME.eq(username))
            .and(UserAccount.USER_ACCOUNT.ACTIVE.isTrue())
            .fetchOne();


        if (record == null) {
            throw new RuntimeException("User not found");
        }

        // heslo overíš priamo z výsledku
        String encodedPassword = record.get(UserAccount.USER_ACCOUNT.PASSWORD);
        if (!passwordEncoder.matches(password, encodedPassword)) {
            throw new RuntimeException("Invalid password");
        }
        
        List<String> roles = dsl.select(Role.ROLE.CODE)
            .from(UserRole.USER_ROLE)
            .join(Role.ROLE).on(Role.ROLE.ID.eq(UserRole.USER_ROLE.ROLE_ID))
            .where(UserRole.USER_ROLE.USER_ID.eq(record.get(UserAccount.USER_ACCOUNT.ID)))
            .fetch(Role.ROLE.CODE);
        if (Collections.disjoint(roles, Roles.LOGIN_ROLES)) {
            throw new RuntimeException("Account has no role with access");
        }

        // extrahuj dáta pre token
        String usernameDb = record.get(UserAccount.USER_ACCOUNT.USERNAME);
        Integer schoolId = record.get(UserAccount.USER_ACCOUNT.SCHOOL_ID);
        String schoolName = record.get("school_name", String.class);

        return jwtProvider.createToken(usernameDb, roles, schoolId, schoolName);
    }
}
